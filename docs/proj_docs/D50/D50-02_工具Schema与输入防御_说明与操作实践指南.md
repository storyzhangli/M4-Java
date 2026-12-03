# D50-02 工具 Schema 与输入防御 说明与操作实践指南（H15–H22）

基线 HEAD：`6bca206`（开工）→ `e8f87e3`（用户 12-03 17:09 提交「D50 项目迭代」98 files/22901 ins 后为其后继）
本文是 D50 R01 的**操作实践指南**（件 2/2）：H15–H22 的用法、命令、排坑与调参。全量信息与执行台账见件 1 `D50-01_工具Schema统一与输入防御_全量信息与操作.md`。§1–§11 为首轮所写（原以 D50-01 命名），§12 起为缺陷扫描与整改轮追加。

## 1 概述

本轮解决工具执行面的两个真实缺口，二者都必须**实测取证**后才允许定性为缺陷：

| 缺口 | 现象 | 取证方式 | 结论 |
|---|---|---|---|
| **H17** 无在飞上界 | 执行器为 `newVirtualThreadPerTaskExecutor()`，虚拟线程本身不设上限 | 32 路并发提交，`AtomicInteger` 峰值计数（两轮） | 峰值 32 == 提交 32 → **完全无界，D17 成立** |
| **H18** 无链级墙钟 | 只有逐工具 `deadlineMs`，一轮 4 次调用可各自耗满而不受总量约束 | 预算可达性复算 | 可达最坏 59,000ms，旧口径 64,000ms 不可达 |

**关键澄清（勿再翻烧饼）**：H17 不是"换线程池"。虚拟线程承载的是 `Future.get(timeout)` 的取消语义，换成平台线程池会改中断/取消行为，破坏 TIMEOUT 既有终态——而 TIMEOUT 正是 H21 等价基线的锁定对象。因此做法是**保留虚拟线程执行器，在其外加许可闸**。

## 2 架构

```mermaid
graph TD
    A["RemoteAiChatService 工具循环"] -->|"每调用前下传剩余墙钟"| B["ToolExecutionService.execute"]
    B --> C{"统一超限裁决面"}
    C -->|"priorCalls >= MAX"| D["BACKEND_FAIL / 5002"]
    C -->|"gate.hasCapacity false"| E["DENIED / denyCode"]
    C -->|"chainRemaining <= 0"| F["TIMEOUT / 5002"]
    C -->|"通过"| G["deadlineOf 取 min(perTool, chain)"]
    G --> H["ToolConcurrencyGate.submit"]
    H -->|"tryAcquire 失败"| I["ToolRejectedException"]
    H -->|"超 deadline"| J["cancel(true) + TimeoutException"]
    H -->|"正常"| K["业务结果"]
    L["ToolGuardConfigurer"] -->|"applyGuardConfig"| B
```

三个组件职责分离：裁决在 `execute()`、限流在 `ToolConcurrencyGate`、配置注入在 `ToolGuardConfigurer`。

## 3 原理

### 3.1 为什么"配了许可数"不等于"限住了并发"

`Semaphore(4)` 只声明上界，不证明上界被真实触及。若并发压力不足，峰值可能永远是 1，闸看似生效实则未被检验。所以测试必须同时断言两件事：

1. `peakInFlight() <= maxInFlight`——闸没漏；
2. `peakInFlight() == maxInFlight`——闸被打满，即拒绝路径确实发生过。

缺第 2 条就是假绿。本轮 G-A5 用 12 路打 max=3，实测 `peak=3`、`ok+rejected=12`、`rejected>0`、批次结束许可全额归还。

### 3.2 为什么拒绝策略选"不等侯"而非"排队"

链级墙钟（H18）的价值在于**总耗时可算**。若许可不足时排队等待，等待时间本身消耗墙钟，且不可预先求得上界——一个在闸口排了 25 秒的调用，其剩余预算早已归零，执行它毫无意义。故取 `tryAcquire()`（零等待）立即拒绝，把裁决交上层落 `DENIED`。

### 3.3 停机与许可泄漏（自审发现）

原写法：

```java
if (!permits.tryAcquire()) { throw new ToolRejectedException(...); }
Future<T> future = executor.submit(call);   // 若此处抛异常
pending.add(future);
try { ... } finally { permits.release(); }  // finally 尚未接管
```

`executor.submit()` 在执行器已关闭时抛 `RejectedExecutionException`，此刻许可已获取但 `finally` 未生效 → **许可永久泄漏**，闸单向收紧，累计后全拒。修正为提交失败即归还：

```java
Future<T> future;
try {
    future = executor.submit(call);
} catch (RuntimeException | Error e) {
    permits.release();   // inFlight 此时尚未自增，无需回退计数
    throw e;
}
```

并刻意**不**把该异常伪装成 `ToolRejectedException`：「并发超限」与「服务已停机」是两种事实，合并会使误诊成为必然。B-6 在服务级复证该性质。

### 3.4 链级剩余量的计算位置

链级剩余量由**调用方**（工具循环）计算并下传，执行侧只读不再二次扣减：

```java
merged.put(TOOL_CTX_CHAIN_DEADLINE_MS, Math.max(chainWall - consumedMs, 0L));
```

曾考虑在执行侧再减一次"本次调用已耗时"，但执行侧入口 `start` 与循环侧下传时刻几乎同刻，二次扣减是语义噪声而非精度提升，故删。执行侧 `chainRemainingMs()` 只取值、不加工。

## 4 核心代码

单一解析点，替代此前散落 5 处的内联三元式：

```java
private static long deadlineOf(Long deadline, ToolRiskMetadata meta) {
    return deadline != null ? deadline : meta.deadlineMs();
}
```

统一裁决面的三类超限（注意次数超限的终态是**回正后**的形态）：

```java
if (priorCalls >= MAX_TOOL_CALLS_PER_TURN) {
    // 终态 BACKEND_FAIL/5002 被 T3BoundaryTest:98 与 X5ExecutionFailureTest:169 双测试锁定
    r = new ToolInvocationResult(ToolOutcome.BACKEND_FAIL, "5002",
            "{\"error\":\"RESOURCE_GUARD\",\"outcome\":\"BACKEND_FAIL\"}", 1, List.of());
}
if (!concurrencyGate.hasCapacity()) {
    r = new ToolInvocationResult(ToolOutcome.DENIED, guardCode,
            "{\"error\":\"CONCURRENCY_GUARD\",\"outcome\":\"DENIED\"}", 1, List.of());
}
if (chainRemaining != null && chainRemaining <= 0L) {
    r = new ToolInvocationResult(ToolOutcome.TIMEOUT, "5002",
            "{\"error\":\"CHAIN_BUDGET\",\"code\":\"5002\"}", 1, List.of());
}
```

## 5 执行流程

1. 循环侧记 `chainStart`，每轮调用前求 `chainWall - 已耗`，在上下文**副本**上写入剩余量（入参 Map 是 `Map.copyOf` 产物，禁原地改写）。
2. `execute()` 查注册表 → 未注册名走 `BACKEND_FAIL/5000`（H7 名字忠实）。
3. 进统一裁决面按 次数 → 并发 → 链级 顺序判定，任一命中即落对应终态并 `audit()`，**不进执行体**。
4. 通过则 `deadlineOf()` 解析，再与链级剩余取 `min` 钳制。
5. 交 `ToolConcurrencyGate.submit()`，超时 `cancel(true)`，许可在三条出口（成功/超时/异常）均归还。

## 6 配置

```yaml
app:
  tool:
    concurrency:
      max-inflight: ${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}
    chain:
      max-wall-ms: ${TOOL_CHAIN_MAX_WALL_MS:29000}
```

键名不带代际号（H12 命名令）。`29000` 的来由见 §7。配置注入走 `ToolGuardConfigurer` 构造注入，而非给 `ToolExecutionService` 追加构造参数——后者有 4/5/6/8 参构造器族被多代测试夹具使用，改动即破坏 H21。

**缺省值不生效的陷阱已规避**：两键若无人读取即为死配置。本轮由 `ToolGuardConfigurer` 实读并调 `applyGuardConfig()`，故键确实作用于闸。

## 7 预算推导（KP15）

```
perTurn = 4；R2 族（T2/T3/T4）同轮合计 <= 3；T1=5000ms，R2 族各 8000ms
模型轮 = 30000ms；回合总预算 = 60000ms

可达最坏工具墙钟 = 3 x 8000 + 1 x 5000 = 29000ms
可达最坏回合总耗 = 30000 + 29000 = 59000ms <= 60000ms  （余量 1000ms）
链级工具墙钟上限 = 60000 - 30000 = 30000ms，取可达最坏 29000ms
```

旧口径 `Σ全工具 = 5000+8000+8000+8000+5000 = 34000`，若按 4 次各自最大误算得 64000 > 60000，被用来否决新工具——**该式隐含"工具数≤perTurn 且各取最大"，而 R2 族同轮≤3 使该组合不可达**，故 64000 不是可达值，旧口径作废。

## 8 验证

命令（PowerShell 7）：

```powershell
& $mvn -o -B -f "$R\D50\pom.xml" -pl D50_TSAID test
```

| 阶段 | Tests | 通过 | 失败 | 说明 |
|---|---|---|---|---|
| 改造前基线 B | 265 | 262 | 3 | D49 51 件定向迁移后实跑 |
| 改造后定档 | 280 | 277 | 3 | 新增 15 件全绿；失败集合与 B 同 |
| H15/H16 落地后 | 306 | 303 | 3 | 新增 26 件守卫；失败集合仍为 P-1/P-2/P-3，未因新增而洗白 |
| 缺陷扫描整改 + 30 件同源守卫后（**终版**） | 310 | 310 | 0 | BUILD SUCCESS，`logs/D50/mvn-test-R01-final-close.log`，Total time 29.100 s |

新增 `D50ConcurrencyAndChainGuardTest` 15 件，其中 G-A5/A6/A7/A9 为闸本体、B-1..B-6 为服务级真实接线（非 mock 掉闸）。按 §8.5 纪律，并发用 JDK `CountDownLatch` + 平台线程 + 峰值计数器，未引入 awaitility。

## 9 注意事项与风险

1. **任务书 §8.3 存在缺陷**（D29）：其表定「调用次数超限→`DENIED`」，但该终态被两条 D46 起的锁定断言拒绝。本轮按 H21 优先回正为 `BACKEND_FAIL/5002`，并建议修订 §8.3。
2. **收敛不等于改语义**。本轮把 5 处 deadline 解析、3 类超限判定收为单一入口，终态一律维持前代锁定值——结构收敛与行为变更必须分开授权。
3. **`ToolOutcome` 恒 7 值禁扩**，`ResultCode` 6 值；并发超限复用 `denyCode`（`AccessProperties:40 = 4030`），未造新码、未进权限矩阵。
4. **链级键是新增契约**：绕过 `RemoteAiChatService` 直接调 `execute()` 的入口不受链级保护。
5. **未实施**：H15（`ToolInputValidator` 分派收敛）、H16（`ToolDescriptor` 三处同源）、KP14（数据路实证，NOT RUN）。

## 10 记忆简语

**无界要实测，峰值要打满；拒绝不等侯，提交失败要还号；停机不当超限，收敛不改终码；链级算可达组合，别把不可达当预算。**

## 11 缺陷扫描追加：预算与错误码的同源收敛（DEF-A/B/C）

§7 的预算推导落盘后，扫描发现"三处已对齐"只是**取值对齐**，源码里仍有四处独立副本。本节记录收敛过程。

### 11.1 副本清点（收敛前）

| 数字 | 出现位置 | 形态 |
|---|---|---|
| 29000 | `ToolExecutionService.DEFAULT_CHAIN_MAX_WALL_MS` 的 `3L*8000L+5000L` | 算术式伪装成推导 |
| 29000 | `ToolGuardConfigurer` 注解 `:29000` | 藏在注解字符串里 |
| 29000 | `application.yml` `chain.max-wall-ms: ${TOOL_CHAIN_MAX_WALL_MS:29000}` | 配置默认值 |
| 4 | `ToolExecutionService.MAX_TOOL_CALLS_PER_TURN`（D45 冻结） | 真值源 |
| 4 | `ToolGuardConfigurer` 注解 `:4` | 藏在注解字符串里 |
| 5000 | `ToolExecutionService` 内 `code = "5000";` ×5 | 错误码字面量 |
| 系统繁忙文案 | 同文件 ×5，且与 `common.ResultCode#SYSTEM_ERROR.msg` 逐字重复而本类零 import | 跨包重复 |

结论：§7 说的"三处对齐"中，只有 yml 注释那处写了推导，另外两处是**手抄**。catalog deadline（`ToolRiskMetadata` 的 T1=5000/T2=5000/T3=8000/T4=8000/T5=8000）是第四处上游真值源，`3L*8000L+5000L` 只是恰好等于 `T2+T3+T4+T5`。

### 11.2 收敛后

```java
// ToolExecutionService：预算由 catalog deadline 求和推导，不再是常量表达式
private static final long DEFAULT_CHAIN_MAX_WALL_MS =
        ToolRiskMetadata.T2_FAULT_MANUAL.deadlineMs()
      + ToolRiskMetadata.T3_MAINTENANCE_TICKET.deadlineMs()
      + ToolRiskMetadata.T4_SPARE_PART.deadlineMs()
      + ToolRiskMetadata.T5_SPARE_STOCK.deadlineMs();   // = 5000+8000+8000+8000 = 29000

private static final String BACKEND_FAIL_CODE = "5000";
private static final String BACKEND_FAIL_MESSAGE = "系统繁忙，请稍后重试";
private static final String BACKEND_FAIL_PAYLOAD = "{\"code\":\"5000\",\"message\":\"系统繁忙，请稍后重试\"}";
```

```java
// ToolGuardConfigurer：int 常量可拼注解；long 派生值不能，故去默认值由 yml 单一供给
@Value("${app.tool.concurrency.max-inflight:" + ToolExecutionService.MAX_TOOL_CALLS_PER_TURN + "}")
private Integer maxInflightCfg;

@Value("${app.tool.chain.max-wall-ms}")        // 缺键即启动失败，优于静默取可能脱节的数字
private Long maxWallMsCfg;
```

一个必须写清的 Java 约束：`@Value` 的注解值必须是**编译期常量表达式**，`record` 访问器调用（`d.enabledKey()`）与 `long` 求和都不是，所以描述符侧另立 `public static final String T3_ENABLED_KEY` 一类字符串常量供注解拼接。这条约束直接决定了 H16 的最终形状。

### 11.3 收敛的代价与验收口径

- 取值不变（29000 / 4），H21 的三上限断言不破，`D50ConcurrencyAndChainGuardTest` 15 件全绿。
- `DEFAULT_CHAIN_MAX_WALL_MS` 由编译期常量降级为运行期求和，故不能用于注解；已用 fail-fast 语义替代。
- 错误码一致性不靠跨包引用保证（pom 与包边界约束），改由 `D50SchemaDescriptorGuardTest` 的 D-13 在测试侧反射读 `ResultCode.SYSTEM_ERROR.getMsg()` 与本类常量逐字比对。注意访问器是 `getMsg()`，不是 `getMessage()`。
- 收敛自证：残留 `"5000"` 字面量计数 = 0。守卫曾拦下第 6 处命中，来自我新写的 javadoc 示例，删掉注释里的分号后通过——**注释里的字面量也会被扫描计入**，这本身说明计数口径是纯文本匹配，需要人工判别语义。

### 11.4 `.gitattributes` 与行尾（DEF-D）

`-text` 关掉 autocrlf 归一，对**工作区已是 CRLF 而 blob 是 LF** 的文件，等于立刻把它变成"整文件修改"。本代 manifest 正是这种状态：加规则后 `git diff` 报 10 增 10 删，而实质只有 1 行哈希变化。处置是把工作区归一为 LF，使字节序列与 blob 一致。

判据（实测）：`git check-attr text -- <path>` 返回 `unset` 表示 `-text` 生效、`unspecified` 表示未授。四代 `FIXTURE-SHA256.txt` 工作区均为 CRLF 而 blob 为 LF，故只对本代授规则；对前代授予会让三份前代 manifest 各多 10 行 diff，且未来 add 会把 CRLF 写进前代 blob，属动前代冻结件。


## 12 DoD-4 五路样板收敛（缺陷扫描整改轮追加）

### 12.1 收敛前后实测

`ToolExecutionService` 五条执行支路（`executeDeviceStatus` / `executeFaultManualSearch` /
`executeMaintenanceTicket` / `executeSparePart` / `executeSpareStock`）原各自携带一份
try/catch 样板。计数**只统计剥离块注释与行注释后的代码位点**——不剥离会把我自己写在
javadoc 里的 `catch (TimeoutException)` 字样误计（实测注记 1 + 代码 1 = 文本 2）。

| 指标 | 收敛前 | 收敛后 | 机器锁 |
|---|---|---|---|
| `catch (TimeoutException)` 代码位点 | 5 | **1** | D-03 |
| `deadline != null` 三元式 | 2（统一裁决面 + `deadlineOf`） | **1** | D-04 |
| `volatile Schema` 字段 | 0 | 0 | D-05 |
| `{"error":"TIMEOUT"…}` 回包串字面量 | 5 | **1** | D-06 |
| 「工具执行未预期异常」WARN | 5 | **1** | D-03 |
| `runGuarded(` 位点 | 0 | 1 定义 + 5 调用 | D-07 |

文件 1018 行 / 56736B → **946 行 / 55870B**；全量测试 **310 → 322**（新增 `D50ConvergenceGuardTest`
12 件），两轮均 `Failures: 0, Errors: 0`。

### 12.2 收敛载体

```java
/** DoD-4 五路样板归一：deadline 执行 + BACKEND_FAIL 剩余预算重试 + 超时/未预期异常映射。 */
private <X> GuardedRun<X> runGuarded(Callable<X> call, long effectiveDeadline,
                                    String toolName, Function<X, ToolOutcome> outcomeOf)
```

支路侧只剩一次调用与一组三元取值：

```java
GuardedRun<DeviceStatusTool.ExecutionOutcome> guarded =
        runGuarded(call, effectiveDeadline, toolName, DeviceStatusTool.ExecutionOutcome::outcome);
DeviceStatusTool.ExecutionOutcome exec = guarded.exec();
int attempts = guarded.attempts();
ToolOutcome outcome = exec != null ? exec.outcome() : guarded.outcome();
```

### 12.3 两处语义保真点（改错即静默失真）

- **TIMEOUT 分支的 `attempts` 不得回退为 1**。原码在「首枪 BACKEND_FAIL → 重试枪超时」时
  `attempts` 已是 2 且 catch 不重置，故 `GuardedRun.terminal(...)` 传的是**当前值**。
  若图省事硬编码 1，审计里的重试计数即与事实脱节（H21 行为等价被破）。
- **`ToolRejectedException` 必须先于 `catch (Exception)`**。它 `extends RuntimeException`（不受检），
  顺序合法；原码**没有**该显式分支，会落进 `catch (Exception)` → `BACKEND_FAIL/5000`。

### 12.4 一处**行为变更**披露（非纯收敛，必须单列）

§12.3 第二条引出：前置 `hasCapacity()` 通过后仍可能被别的路径占满，此时 `submit()` 抛
`ToolRejectedException`。原实现把它并入「未预期异常」→ `BACKEND_FAIL/5000`；而 §8.3 与既有测试
`D50ConcurrencyAndChainGuardTest`（断言「并发超限落 DENIED，H19 禁造新码」）要求的是 `DENIED`。
新分支因此映射 `DENIED` + `accessProperties.getDenyCode()` + `CONCURRENCY_GUARD` 载荷，与
`execute()` 前置裁决面**同码同串**。判定依据：这是与本代既有契约对齐，而非擅自扩语义；
322 全绿说明无既有用例依赖旧的 `BACKEND_FAIL` 形态。

## 13 命令速查

Shell 均为 **PowerShell 7（pwsh）**，工作目录 = 仓库根 `E:\AI\project\AI-Learning-one\M4-Java`。
本仓无 Bash 可用；`&&`/`||` 需 pwsh 7。

```powershell
# 全量单测（模块级，离线）
& mvn -o -B -f D50\pom.xml -pl D50_TSAID test 2>&1 | Tee-Object logs\D50\mvn-test.log

# 只跑本轮新增守卫类
& mvn -o -B -f D50\pom.xml -pl D50_TSAID test '-Dtest=D50ConvergenceGuardTest'

# 取汇总行（必须取 Match 而非最后一个类级行，否则读到的是单个测试类计数）
Select-String -Path logs\D50\mvn-test.log -Pattern '(?m)^\[INFO\] Tests run: \d+, Failures: \d+, Errors: \d+, Skipped: \d+\r?$'

# 依赖树留痕（pom 改动前后各一次，H20/D22）
& mvn -o -B -f D50\pom.xml -pl D50_TSAID dependency:tree | Out-File docs\evidence\D50\r01\dep-tree-after.txt -Encoding utf8

# 行尾与属性核查（本仓 core.autocrlf=true，落件后必查）
git config --get core.autocrlf
git check-attr text -- D50/D50_TSAID/src/test/resources/d50-table-fixtures/FIXTURE-SHA256.txt
@([IO.File]::ReadAllBytes('docs\proj_docs\D50\D50-02_工具Schema与输入防御_说明与操作实践指南.md')).Length

# 工作区差异（计数须滤掉 warning 行，否则虚高）
git diff --shortstat
@(git diff --name-only | Where-Object { $_ -and $_ -notmatch '^warning' }).Count
```

## 14 报错排坑

### 14.1 运行期终态对照

| 现象（回包） | 触发条件 | 根因位点 | 处置 |
|---|---|---|---|
| `INVALID_ARGS` / `4001` / `SCHEMA_GATE` | 入参越白名单、类型不符 | `ToolInputValidator` 登记表分派 | 按 Schema 修正入参，勿放宽白名单 |
| `DENIED` / `denyCode` / `CONCURRENCY_GUARD` | 在飞数达 `max-inflight` | 前置 `hasCapacity()` 或 `submit()` 竞态兜底 | 降并发或上调 `max-inflight`（§15） |
| `TIMEOUT` / `5002` / `TIMEOUT` 载荷 | 单工具墙钟超 `meta.deadlineMs()` | `runGuarded` 唯一超时捕获位 | 查后端耗时；**不重试**（`retryOnReadTimeout=false` 冻结） |
| `TIMEOUT` / `5002` / `CHAIN_BUDGET` | 同回合累计工具墙钟超 `max-wall-ms` | `execute()` 链级裁决面 | 上调 `max-wall-ms` 或减工具数（§15） |
| `BACKEND_FAIL` / `5000` | 未预期异常（不吞，D8） | `runGuarded` 末路 WARN 留根因类名 | 看 `log.warn` 的类名定位，勿当超时处理 |
| `BACKEND_FAIL` / `5002` / `RESOURCE_GUARD` | 同名/族内调用超限 | `execute()` 与支路前置 | 见 D29：任务书 §8.3 要求 `DENIED`，代码被既有用例锁为 `BACKEND_FAIL`，**须用户裁决** |

### 14.2 工程操作坑（本代真实踩中，勿重犯）

| 症状 | 根因 | 正确写法 |
|---|---|---|
| 落 md 后 `git diff` 整文件显改 | `[IO.File]::WriteAllLines` 在 Windows 取 `Environment.NewLine`＝写 CRLF | `WriteAllText` + 显式 `` `n `` 拼接 |
| 正则计数=0 但肉眼见得到 | Java 字符串里的 `\"` 是转义，文件字节含反斜杠 | 先 `.Replace("\"," ")`/剥反斜杠再比，或按整行判定 |
| 方法体切片退化成一行 | 前置正则 `^\s*` 中 `\s` **吞换行**，匹配起点被拽到方法前的空行 | 起点取 `match.Value.IndexOf('private')` 偏移，边界用 `find(lineEnd)` |
| 扫描断言「恒 6 值」实为 7 值 | `^\s{4}([A-Z_]+)\s*(?:\(|,|;)` 漏末位常量（后跟 `}` 无分隔符） | 分支补 `\}`；枚举类判定优先用运行时 `values()` |
| 路径片段被截断到代目录 | 懒配符 `*?` | 贪婪量词 + 标点排除集 + 尾部噪声剥离 |
| here-string 后内容凭空消失 | 结束符 `'@` 未顶格，被并入字符串，且语法检查仍判 OK | `'@` 必须顶格；写后必回读 |
| `[Array]::Copy` 报 `op_Subtraction` | `@()` 给的是 `PSObject[]` | 源须 `[string[]]` 强转 |
| PowerShell 正则报「字符串缺终止符」 | 双引号串里写 `\"`（PS 转义符是反引号） | 含引号的正则一律单引号串 + `[regex]::Escape` |

## 15 三上限调参指引

三个闸各自独立，默认值全部**代码常量为唯一真值源**，`application.yml` 只做注入与覆盖
（H16：禁在 yml 另立第二个数字）。

| 闸 | 配置键 | 环境变量 | 默认 | 代码真值源 | 语义 |
|---|---|---|---|---|---|
| 回合次数 | —（未配置化） | — | 4 | `ToolExecutionService.MAX_TOOL_CALLS_PER_TURN` L53 | 同回合工具调用总次数上限 |
| 并发在飞 | `app.tool.concurrency.max-inflight` | `TOOL_CONCURRENCY_MAX_IN_FLIGHT` | 4 | `ToolConcurrencyGate.DEFAULT_MAX_IN_FLIGHT`（引用上一项，同源） | 同时在飞任务数上界，超限**立即拒绝**不排队 |
| 链级墙钟 | `app.tool.chain.max-wall-ms` | `TOOL_CHAIN_MAX_WALL_MS` | 29000 | `ToolExecutionService.DEFAULT_CHAIN_MAX_WALL_MS` | 同回合工具累计墙钟；**≤0＝闸不启用**（非预算 0 全拒） |
| 单工具墙钟 | 未配置化 | — | T1/T2=5000，T3/T4/T5=8000 | `ToolRiskMetadata` 各实例 `deadlineMs` | 单次调用超时，D45 冻结值 |

29000 的推导（`application.yml` L268–270 原文）：`totalDeadline 60000 − modelTurnReservedMs 30000 = 30000`
可用，可达最坏组合 `3×R2(8000) + 1×R1(5000) = 29000`，对 60000 留 1000 余量。注意此组合隐含
「同回合最多 4 次调用」——若上调 `MAX_TOOL_CALLS_PER_TURN` 而不改 `max-wall-ms`，5 个 R2 工具
（5×8000=40000）将必然触发 `CHAIN_BUDGET`。

调参约束：

1. **只动环境变量，不动 yml 缺省值**：形如 `${TOOL_CHAIN_MAX_WALL_MS:29000}` 的冒号后数字与代码常量
   重复，改一处即成双真值源。
2. `max-inflight` 应与 `MAX_TOOL_CALLS_PER_TURN` 保持同源关系（前者默认引用后者）；单独放大其一
   会使另一闸先触发，观测到的拒绝码随之改变（`DENIED` vs `RESOURCE_GUARD`）。
3. `max-wall-ms` 由 `ToolGuardConfigurer` 以 `@Value("${app.tool.chain.max-wall-ms}")` **无缺省**绑定
   （L38）——删掉该配置项会导致启动期占位符解析失败，这是刻意的 fail-fast，不是缺陷。
4. 改完必复跑 §13 全量命令：`timeout-recheck.json` 与 `verify/c04-schema-equality.json` 由
   `D50ContractConsumptionTest` 在测试期回写（见 D50-01 §6 DEF-G），跑测试会改动这两件已跟踪证据件，
   属已知副作用，提交前需甄别。

### 15.1 未配置化的项（现状登记，非建议）

- 三态开关 `app.tool.t3/t4/t5.enabled` 的环境变量名**不一致**：T3 为 `D50_TOOL_T3_ENABLED`（带代际号，
  与同文件 L266「键名按 H12 命名令不带代际号」自述冲突），T4/T5 为 `TOOL_T4_ENABLED`/`TOOL_T5_ENABLED`。
  后果是运维按 `TOOL_T3_ENABLED=true` 注入会静默无效。此项属外部注入接口变更，登记为待拍板项
  （见 D50-01 §6 DEF-H），本代未改。
