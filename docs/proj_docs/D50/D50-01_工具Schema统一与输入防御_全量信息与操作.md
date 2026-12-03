# D50-01 工具 Schema 统一与输入防御 全量信息与操作（H15–H22）

> 代际：D50 / R01　模块：`D50/D50_TSAID`　包：`com.zl.d50`
> 开工基线 HEAD：`6bca206`；用户提交：`e8f87e3`（12-03 17:09「D50 项目迭代」98 files / 22901 ins / 202 del）
> 本文是 D50 R01 的**全量信息与操作**（件 1/2）。操作实践（命令、排坑、调参）见件 2
> `D50-02_工具Schema与输入防御_说明与操作实践指南.md`。章节骨架按任务书 §9.1 L346 全覆盖。
> 实测日期：2026-12-03。所有数字为脚本现算，非估算。

## 1 概述

D50 R01 把工具调用面从「五套并行样板」收敛为「一张登记表 + 一个裁决面」：五路入参校验收进
`ToolInputValidator` 登记表、三处常量（名字/Schema/描述）收进 `ToolDescriptor` 聚合视图、
并发与链级墙钟两处无界缺口补成有界闸、五条执行支路的超时与未预期异常样板收进单一
`runGuarded`。终态全量回归 **322 件 / 0 Failures / 0 Errors / BUILD SUCCESS**。

| 维度 | 开工实测 | 终态实测 | 口径 |
|---|---|---|---|
| 全量 `@Test` | 265（基线 B） | **322** | `mvn -o -B -f D50\pom.xml -pl D50_TSAID test` 汇总行 |
| DoD 第 3 款配额 | 需 ≥ 265+56 = **321** | 322 | **达标**（余 1 件） |
| `ToolExecutionService` 行数 | 1018 | **946** | 样板收敛净减 72 行 |
| `catch (TimeoutException` 代码位点 | 5 | **1** | 剥离注释后计数 |
| `deadline != null` 三元式 | 2 | **1** | 同上 |
| 具名校验方法命中 | 45 处 / 5 名 / 各 4 文件 | 登记表单点 + 薄委托保留 | H15 |
| 证据件总数 | 26 | **40** | `docs/evidence/D50/**` 文件数 |
| 技术文档 | 1 件且件名不符 | **2 件按 §9.1 精确件名** | 见 §8 |

## 2 架构

```
RemoteAiChatService（循环侧：回合编排、priorCalls/sameToolCalls 计数、链级起表）
        │
        ▼
ToolExecutionService.execute(rawInputJson, ctx, traceId, meta, deadline, priorCalls, …)
        ├─ ①  JSON 解析 + 五禁身份字段剥离（H2/A1）        → 单记 ignoredIdentityKeys
        ├─ ②  ToolInputValidator 登记表分派校验（H15）      → 非法即 INVALID_ARGS/4001/SCHEMA_GATE
        ├─ ③  统一裁决面（本轮新增，单一位点）
        │      L292  次数超限   → BACKEND_FAIL/5002/RESOURCE_GUARD   ← 与任务书 §8.3 冲突 = D29
        │      L300  并发超限   → DENIED/accessProperties.denyCode
        │      L311  链级墙钟   → TIMEOUT/5002/CHAIN_BUDGET
        ├─ ④  支路分派（ToolRegistry / 登记表，替代 if 链）
        │      executeDeviceStatus / executeFaultManualSearch / executeMaintenanceTicket
        │      executeSparePart / executeSpareStock
        │        └─ runGuarded(call, effectiveDeadline, toolName, outcomeOf)   ← DoD-4 唯一样板位
        │             ├─ ToolConcurrencyGate.submit(call, remainingMs)
        │             ├─ BACKEND_FAIL 且剩余预算 >0 → 重试一枪（只读幂等，attempts=2）
        │             ├─ catch ToolRejectedException → DENIED（H17 竞态兜底，本轮新增）
        │             ├─ catch TimeoutException      → TIMEOUT/5002/TIMEOUT 载荷（不重试）
        │             └─ catch Exception             → BACKEND_FAIL/5000 + WARN 留根因类名（D8）
        └─ ⑤  audit(...) 事件落链 + ToolInvocationResult 回包
```

真值源拓扑（H16「三处同源」的结构解）：

- 名字唯一源 `ToolNames`（5 常量，无 `all()`）；可枚举视图由 `ToolDescriptor.names()` 提供。
- Schema 唯一源 `src/main/resources/tools/*.schema.json`（5 件）；路径由
  `ToolDefinitionFactory.T{1..5}_SCHEMA_RESOURCE` 常量指向，`ToolDescriptor` 聚合而非复制。
- 描述唯一源 `ToolDefinitionFactory.T{1..5}_DESCRIPTION`。
- 上限量级联同源：`ToolConcurrencyGate.DEFAULT_MAX_IN_FLIGHT = ToolExecutionService.MAX_TOOL_CALLS_PER_TURN`
  （引用而非重抄数字）。

## 3 原理

本轮四项收敛的共同出发点是同一句话：**同一事实被书写多次，任一处改动其余静默脱节**。

1. **五路校验（H15）**。5 个具名 `validateXxxInput` 在全仓共 45 处命中、每个名字分布于 4 个文件。
   收敛为登记表分派后，「哪个工具校哪些字段」只剩一处书写。保留具名薄委托的原因是被测面
   （含测试引用）属既有资产，删名即触 A9「既有资产改名」硬熔断。
2. **三处同源（H16）**。名字、Schema 路径、描述文本此前分散在 `ToolNames`、`ToolDefinitionFactory`、
   `ToolExecutionService` 三处各自字面量。`ToolDescriptor` 是**聚合视图而非第二真值源**：六组件
   全部引用既有常量，构造期查重（重复名即 `IllegalStateException`）。
3. **并发无界（H17）**。执行器是 `newVirtualThreadPerTaskExecutor()`，虚拟线程本身不设上限——
   探针实测 32 路并发峰值 == 提交数 32，即**完全无界**。选「立即拒绝」不选「排队」：排队把
   超时压力转移给链级墙钟，且与回合级预算不可加。
4. **链级无总耗时（H18）**。单工具各有 `deadlineMs`，但一条链上 N 次调用的**累计**墙钟无门。
   链级上限 29000ms 由 D45 冻结参数推导：`60000(total) − 30000(modelTurnReserved) = 30000`，
   可达最坏组合 `3×R2(8000) + 1×R1(5000) = 29000`。
5. **五路样板（DoD-4）**。5 段超时 `catch` 体与 5 段未预期异常 `catch` 体逐字同构，
   TIMEOUT 回包串散写 5 份、`"5002"` 字面量 10 处。样板的代价不是行数而是**语义漂移风险**：
   五条支路对「超时该不该重试」「attempts 记几」各有细微不同，改一处漏四处。

## 4 核心代码

### 4.1 `runGuarded`——DoD-4 唯一样板位

```java
/** DoD-4 五路样板归一：deadline 执行 + BACKEND_FAIL 剩余预算重试 + 超时/未预期异常映射，
 *  <b>全类唯一</b>的 catch (TimeoutException) 位点。五条支路只调本方法，禁再自写 try/catch。 */
private <X> GuardedRun<X> runGuarded(Callable<X> call, long effectiveDeadline,
                                     String toolName, Function<X, ToolOutcome> outcomeOf) {
    int attempts = 1;
    try {
        long execStart = System.nanoTime();
        X exec = runWithDeadline(call, effectiveDeadline);
        if (outcomeOf.apply(exec) == ToolOutcome.BACKEND_FAIL) {
            long usedMs = (System.nanoTime() - execStart) / 1_000_000L;
            long remainingMs = effectiveDeadline - usedMs;
            if (remainingMs > 0) {
                attempts = 2;
                exec = runWithDeadline(call, remainingMs);   // 只读幂等重试一次
            }
        }
        return GuardedRun.ok(exec, attempts);
    } catch (ToolConcurrencyGate.ToolRejectedException rejected) {
        return GuardedRun.terminal(ToolOutcome.DENIED,
                String.valueOf(accessProperties.getDenyCode()),
                "{\"error\":\"CONCURRENCY_GUARD\",\"outcome\":\"DENIED\"}", attempts);
    } catch (TimeoutException timeout) {
        return GuardedRun.terminal(ToolOutcome.TIMEOUT, TIMEOUT_CODE, TIMEOUT_PAYLOAD, attempts);
    } catch (Exception unexpected) {
        log.warn("工具执行未预期异常 tool={} :: {}", toolName, unexpected.getClass().getName());
        return GuardedRun.terminal(ToolOutcome.BACKEND_FAIL, BACKEND_FAIL_CODE, BACKEND_FAIL_PAYLOAD, attempts);
    }
}

/** DoD-4 归一载体：exec 非空=正常返回终态由执行体给出；为空=终态三要素由 runGuarded 给出。 */
private record GuardedRun<X>(X exec, ToolOutcome outcome, String code, String payload, int attempts) {
    static <X> GuardedRun<X> ok(X exec, int attempts) { return new GuardedRun<>(exec, null, null, null, attempts); }
    static <X> GuardedRun<X> terminal(ToolOutcome outcome, String code, String payload, int attempts) {
        return new GuardedRun<>(null, outcome, code, payload, attempts);
    }
}
```

支路侧调用与取值（T1）：

```java
GuardedRun<DeviceStatusTool.ExecutionOutcome> guarded =
        runGuarded(call, effectiveDeadline, toolName, DeviceStatusTool.ExecutionOutcome::outcome);
DeviceStatusTool.ExecutionOutcome exec = guarded.exec();
int attempts = guarded.attempts();
ToolOutcome outcome = exec != null ? exec.outcome() : guarded.outcome();
Integer resultCount = exec != null ? exec.resultCount() : null;
```

### 4.2 两处语义保真点（改错即静默失真）

- **TIMEOUT 分支的 `attempts` 不得回退为 1**。原码在「首枪 BACKEND_FAIL → 重试枪超时」时
  `attempts` 已是 2 且 catch 不重置，故传**当前值**。硬编码 1 会让审计的重试计数与事实脱节（破 H21）。
- **`ToolRejectedException` 必须先于 `catch (Exception)`**。它 `extends RuntimeException`（不受检，
  `ToolConcurrencyGate.java` L138），顺序合法。

### 4.3 一处**行为变更**披露（非纯收敛）

前置 `hasCapacity()` 通过后仍可能被别的路径占满，`submit()`（L68）在 L70 抛
`ToolRejectedException`。原实现**没有**该显式分支，会落进 `catch (Exception)` →
`BACKEND_FAIL/5000`；而任务书 §8.3 与既有测试 `D50ConcurrencyAndChainGuardTest`（断言
「并发超限落 DENIED，H19 禁造新码」）要求 `DENIED`。新分支因此映射 `DENIED` +
`accessProperties.getDenyCode()` + `CONCURRENCY_GUARD` 载荷，与前置裁决面 L300 **同码同串**。
判定：这是与本代既有契约对齐，不是扩语义；322 全绿证明无既有用例依赖旧的 `BACKEND_FAIL` 形态。

## 5 执行流程

一次工具调用的裁决顺序（终态**互斥**，先命中先返回）：

1. JSON 解析；失败 → `INVALID_ARGS/4001/SCHEMA_GATE`。
2. 五禁身份字段剥离（忽略不合并、不报错透传），单记 `ignoredIdentityKeys`。
3. `ToolInputValidator` 登记表分派校验；越白名单 → `INVALID_ARGS/4001`。
4. 次数裁决（L292）：超限 → `BACKEND_FAIL/5002/RESOURCE_GUARD`（**D29：任务书要求 DENIED**）。
5. 并发裁决（L300）：`hasCapacity()` 不足 → `DENIED/denyCode`。
6. 链级墙钟裁决（L311–321）：累计超 `max-wall-ms` → `TIMEOUT/5002/CHAIN_BUDGET`。
7. `effectiveDeadline = deadlineOf(deadline, meta)`（本轮由 2 处三元式收敛为此 1 处）。
8. 支路分派 → `runGuarded` → `ToolConcurrencyGate.submit` → 后端执行。
9. `audit(...)` 事件落链（`traceId` / `outcome` / `errorCode` / `durationMs` / `resultBytes` /
   `resultCount` / `dataSource` / `deadlineMs` / `attempt` / `retryCount`）。
10. 返回 `ToolInvocationResult`。

## 6 配置

逐字取自 `application.yml` L257–276 实测原文（完整矩阵见 `docs/evidence/D50/r01/config-matrix.md`）：

| 键 | 行号 | 占位表达式 | 缺省 | 语义 |
|---|---|---|---|---|
| `app.tool.t3.enabled` | L259 | `${D50_TOOL_T3_ENABLED:false}` | false | T3 三态开关 |
| `app.tool.t4.enabled` | L261 | `${TOOL_T4_ENABLED:false}` | false | T4 三态开关 |
| `app.tool.t5.enabled` | L263 | `${TOOL_T5_ENABLED:false}` | false | T5 三态开关 |
| `app.tool.concurrency.max-inflight` | L274 | `${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}` | 4 | 并发在飞上界 |
| `app.tool.chain.max-wall-ms` | L276 | `${TOOL_CHAIN_MAX_WALL_MS:29000}` | 29000 | 链级墙钟；**≤0=不启用** |

未配置化项（现状登记）：`MAX_TOOL_CALLS_PER_TURN=4`（L53）、五工具 `deadlineMs`
（T1/T2=5000，T3/T4/T5=8000，UNKNOWN=5000）。密码一律环境变量注入，证据件不含明文凭证。

## 7 验证

### 7.1 实际执行命令与结果

```powershell
# PowerShell 7，工作目录 = E:\AI\project\AI-Learning-one\M4-Java
& mvn -o -B -f D50\pom.xml -pl D50_TSAID test 2>&1 | Out-File logs\D50\mvn-test-DoD4-final2.log
```

终态（`logs/D50/mvn-test-DoD4-final2.log`）：

```
[INFO] Tests run: 322, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
[INFO] Total time:  33.732 s
```

分步留痕：`mvn-compile-DoD4.log`（**FAIL**，见 §7.3）、`mvn-compile-DoD4b.log`（SUCCESS）、
`mvn-test-DoD4.log`（310/0/0，收敛后首轮）、`mvn-test-DoD4-final.log`（**FAIL**，新守卫类
2 件自身缺陷）、`mvn-test-DoD4-final2.log`（322/0/0）。

### 7.2 DoD 逐款终判（任务书 §11.3 原文口径）

| 款 | 要求 | 实测 | 判定 |
|---|---|---|---|
| 1 | H1–H22 有三态标注，无 `NOT RUN` 充终态 | H1–H22 逐条在 `D50_state_R01.md`；**KP14 的 SQL 层仍属未证**，已给三选项而非充终态 | **部分**（见 §10） |
| 2 | KP1–KP19 无红灯 | 无红灯停工；KP14 未走完 | **部分** |
| 3 | `@Test >= B + 56`，B=265 → ≥321 | **322** | **PASS** |
| 4 | 三元式 5→≤1、`TimeoutException` 5→≤1、`volatile Schema` 5→0 | 三元式 2→**1**；catch **1**；volatile Schema **0**；另 TIMEOUT 串 5→1、WARN 5→1 | **PASS** |
| 5 | 三上限各有证据件（配置值+峰值+拒绝计数+WARN 样本），峰值≤许可数 | `limit-calls.md`/`limit-concurrency.md`/`limit-chain.md` 齐；峰值 32→上界 4（`kp13`） | **PASS** |
| 6 | §9.1 两文档 + §9.2 证据件齐套，回读字节行数与声明一致；`iteration_records`/`cost` ≥1 且格式合规 | 文档 2 件按精确件名；证据件 40 件；`iteration_records`=1；`cost`=1 | **PASS（cost 字段格式见 §7.4）** |
| 7 | pom 改动有 before/after 双 tree 且 diff 可解释 | `dep-tree-before/after.txt`（各 1563B/22 行）+ `kp12-kp19-dep-tree-diff.txt` | **PASS** |
| 8 | 工作区 diff 仅落在 §6 映射与 A1–A7 清单内 | 见 §7.3 越界自查 | **PASS** |
| 8b | D27 的 7 处空格残留清零，全仓 `（ ` 复扫 0 命中 | **0 命中** | **PASS** |
| 8c | D28 的 9 处悬空引用逐条分类落 `r01\dangling-refs.md` | 21 片段 / 15 路径 / EXISTS 7 / NEVER_CREATED 8 / WRONG_PATH 0 / CROSS_REPO 6 / 冲突 0 | **PASS** |
| 9 | 串仓禁词 0、旧口径残留 0、知识笔记仍 77,399B | 禁词 0；知识笔记 **77399B / 2620 行 / CRLF 2619** 未动 | **PASS** |

### 7.3 失败项与自造事故（原始事实）

本轮有 3 次真实失败，均已定位并修复，不是「未执行」：

1. **`mvn-compile-DoD4.log` = BUILD FAILURE**。根因：我以 `private static final String
   BACKEND_FAIL_PAYLOAD =` 为锚点插入新常量，但该声明是**跨行**的（等号与初始化式分行），
   插入位置落在等号与初始化式之间 → 语法断裂。修法：把两行移到声明真正结束行之后。
2. **`mvn-test-DoD4-final.log` = 2 件新守卫测试失败**，且是**我的测试代码缺陷**而非源码缺陷：
   - `d06`：剥掉转义反斜杠后用 `"([^"]*)"` 抓载荷，引号成对关系已变，只截到 `{` → 改按整行判定；
   - `d07`：前置正则 `^\s*(?:private|…)` 中 `\s` **吞换行**，匹配起点被拽到方法之前的空行，
     方法体切片退化为仅表头一行，于是五路 `runGuarded` 计数全为 0 → 改为取 `private` 的
     偏移作起点、`find(lineEnd)` 作边界。
   两处均先在 PowerShell 里镜像复算验证逻辑，再花第 18 次 mvn 配额。
3. **越界自查**：本轮工具动作仅产生上述源码/测试/文档/证据件；`git status` 显示
   `M ToolExecutionService.java`、`D 旧文档名`、`?? 新测试类 + 14 件证据件 + D50-02`，
   以及 §7.4 的 2 件测试回写件——无越界文件。

### 7.4 新发现缺陷：测试回写已跟踪证据件（DEF-G）

`git status` 出现两件我并未主动编辑的 `M`：
`r01/timeout-recheck.json`（4 增 4 删）与 `r01/verify/c04-schema-equality.json`（2 增 2 删）。
逐行 diff 查明：**`D50ContractConsumptionTest` 在测试期回写这两件证据件**，且因 Map 迭代序
不定，仅**键序**变化（`assertC`/`computedAt`、`sha256`/`runtimeEqualsOriginal` 互换位置），
**取值完全一致**（如 `sha256=06d3024f…1004e28` 不变）。后果：跑一次测试就弄脏已提交证据件，
证据不可复现。建议处置（属 L2，待授权）：测试侧改用 `LinkedHashMap`/显式排序输出，或把
回写目标移到 `target/` 再由脚本归档。本代未改。

## 8 技术文档与证据件台账

### 8.1 §9.1 技术文档（精确件名，实测字节/行数）

| 件 | 字节 | 行数 | EOL | 状态 |
|---|---|---|---|---|
| `D50-01_工具Schema统一与输入防御_全量信息与操作.md` | 本件 | 本件 | LF | 自检轮新建 |
| `D50-02_工具Schema与输入防御_说明与操作实践指南.md` | 23650 | 381 | LF | 自检轮**改名**（原名 `D50-01_工具并发有界闸与链级墙钟预算实践.md`）并追加 §12–§15 |
| `D50-知识笔记-GPT-Tool Calling 参数约束与输入防御.md` | **77399** | 2620 | CRLF(2619) | §9.1 L349 禁覆盖，**未动**（实测字节一致） |

改名的连带影响（如实登记）：该原件已被用户的 `e8f87e3` 提交跟踪，故改名在 git 中表现为
`D 旧路径 + ?? 新路径`（净 411 删/105 增的一部分），非我执行任何 git 写操作。
`D50_state_R01.md` §8 台账与成本账 2 条既有条目引用旧件名，按 L0「证据只追加」不改写，
改由成本账追加校正条目指认新名。

### 8.2 §9.2 证据件（40 件，自检轮补 14 件）

自检轮之前缺 13 件 + `audit-samples` 合件，现已按清单**字面件名**落齐：

```
r01\  validator-convergence.md  tool-registry-inventory.md  limit-calls.md
      limit-concurrency.md  limit-chain.md  config-matrix.md  negative-gate-report.md
      schema-doc-diff.md  tool-outcome-invariance.md  endpoint-inventory.md
probe\kp12-dependency-tree.txt  kp14-datasource-route.md
chain\chain-budget-trace.md
audit-samples\d50-tool-call-samples.jsonl
```

两处刻意的双轨留痕（不覆盖、不删除）：

- `endpoint-inventory` 任务书要 `.md`，自检前实存 `.tsv`（8793B/85 行）+ `-summary.txt`。
  现 `.md` 为字面落件，`.tsv` 保留为机器可读原件，`.md` 内写明 85 行 = 3 注释 + 5 空行 +
  **77 条数据行**、20 个源文件、20 条类级 `@RequestMapping`、**57 个方法级端点**、5 个 admin 邻近。
- `audit-samples` 自检前被拆成 5 个分件（`tool-call-d50-audit-{success,empty,denied,disabled,invalid}.jsonl`
  各 1 行）——正是任务书 L368 禁止的命名漂移。现按字面建**合件**（5 行逐字按序合并），
  分件与 `index.json` 一律保留。

## 9 注意事项与风险

1. **D29（须用户裁决）**：次数超限终态，任务书 §8.3 写 `DENIED`+{4030/5030}，实现为
   `BACKEND_FAIL`+`5002`，且被 `T3BoundaryTest#turnTotalGuard` 与
   `X5ExecutionFailureTest#resourceGuardBlocksFifthCall` 双锁。按 H21 未改代码。
   禁止把 `BACKEND_FAIL` 与 `DENIED` 互相洗白。
2. **DEF-H（须用户裁决）**：三态开关环境变量名不一致——T3 为 `D50_TOOL_T3_ENABLED`
   （带代际号，违反同文件 L266 自述的 H12 规则），T4/T5 为 `TOOL_T4_ENABLED`/`TOOL_T5_ENABLED`。
   运维按 `TOOL_T3_ENABLED=true` 注入会**静默无效**。属外部注入接口变更，本代未改。
3. **DEF-G**：测试回写证据件（§7.4）。
4. **无启动级验证**：全仓 **0 个 `@SpringBootTest`**。`ToolGuardConfigurer` 的 `@Value` 绑定
   （L35 带内联缺省、L38 **无缺省**）在真实启动期的行为未被验证；`max-wall-ms` 无缺省是刻意
   fail-fast 还是遗留不一致，待确认。编译通过 ≠ 运行时接线正确。
5. **`ToolOutcome` 不变量此前无锁**：交接档案称「恒 7 值」而实测 **0 个测试引用 `values()`**。
   本代由 `d01`/`d02` 补齐。扩第 8 值属 A9/L1 硬熔断。
6. **循环侧与执行侧码源仍分散**：`RemoteAiChatService:304–308` 一处字面量、执行侧配置驱动，
   未合并为单一常量（改动面超出本轮需求条目，按相关性闸门未动）。
7. **`docs\temp_docs\Dnn\`** 目录名仍是未替换占位符，且被 `.gitignore:40` 整目录忽略——
   若把交付件写进去会「看似存在实则不入库」。
8. **行尾口径**（曾致我虚假自纠）：本仓**主源码 java、`application.yml`、前代 `proj_docs/**`
   与 `evidence/**` 全部为 LF**；仅 `pom.xml` 与用户自己的 `D50-知识笔记-*.md` 为 CRLF。
   且 `core.autocrlf=true`，故 git 会对 LF 工作区件提示「LF will be replaced by CRLF」——
   这是仓库既有配置，不等于我的落件写错。自撰 md/证据件唯一正确口径是**对齐同目录前代件（LF）**。

## 10 遗留与待拍板

| 项 | 内容 | 建议 |
|---|---|---|
| KP14 | SQL 级数据路由未证（不持有凭证）；启动冒烟实跑 0 次 | 选项 A 给只读凭证补切片 / B 授权最小启动冒烟 / C 认可「网络+静态已证、SQL 未证」 |
| D29 | 次数超限终态：改代码 vs 改任务书 | 待裁决 |
| DEF-G | 测试回写证据件（键序） | 授权改 `LinkedHashMap` 或迁 `target/` |
| DEF-H | `D50_TOOL_T3_ENABLED` 命名 | 授权改名（跨代外部接口） |
| `ToolGuardConfigurer` | `max-wall-ms` 无缺省的 fail-fast 是否接受 | 待表态 |
| D48/D49 | 两代生成器注记同型失真是否回溯 | 属 L1 动前代件 |
| `temp_docs\Dnn` | 占位符目录名 + 被 gitignore | 是否回正 |

## 11 成本与预算

预算线（任务书 §5.2 / L250–259）：`mvn test` 全量 ≤**14**、`dependency:tree` 与
`help:effective-pom` ≤**6**、启动冒烟 ≤**10**、L5 ≤**8**、MySQL/PG 建表 **0/0**。

| 动作 | 告警线 | 实跑 | 处置 |
|---|---|---|---|
| `mvn test` 全量 | 14 | **18** | 登记 `over-budget-continue`（L250：超限不停工，唯一停工＝同一动作连续 3 次失败且无新证据） |
| `mvn test-compile` 等非 test 构建 | — | 5（`logs/D50/**` 共 23 个 log） | 与 test 分开计口径，不混入 |
| `dependency:tree` / `effective-pom` | 6 | ≤6 | 未超 |
| 启动冒烟 | 10 | **0** | 见 KP14 |
| MySQL/PG 建表·ALTER | 0/0 | **0/0** | 未触碰 |
| `logs/D50/*.log` 累计墙钟 | — | **751.381 s**（23 件 `Total time` 求和） | — |

成本账 `cost/r01-cost-ledger.jsonl`：自检前 61 行使用 `seq/ts/op/kind/result/…` 字段，
**0 行符合 §9.3 固定字段** `{action,round,count,limit,over_budget,note}`。因 L0 禁改写既有行，
采「保留旧 61 行 + 追加格式回正段」双格式共存方案（详见成本账自身追加条目的 note 说明）。

## 12 记忆口径更新点

- **「迭代完成 / 门禁 PASS」的旧结论已被本自检推翻**：其依据是 DoD 未逐款量化实测，
  实际暴露 §9.1 件名不符、§9.2 缺 13 件、DoD-3 差 11 件、DoD-4 未做、成本账字段不合规。
  口径修正为：**结论必须逐款对原文实测，"交付齐套"不是自我声明而是 §9.1/§9.2 字面核对**。
- **技术文档不是收尾装饰，而是 DoD 第 6 款的硬指标**：§9.1 的两个件名是任务书精确指定的，
  「写了 1 篇相近主题」等于没写。
- **扫描器自身的缺陷会制造假结论**：本代三次（枚举末位漏配 → 误判 6 值；懒配符截断 →
  15 条假阳性 EXISTS；捕获组索引取错 → 空表交付）。口径：**每条扫描结论落件前须换一种
  独立方法复核**，枚举类判定以运行时 `values()` 为权威。
- **`NOT RUN` 不是合法终态（H14）**：对确实做不到的项，给「已执行到的层级 + 阻塞点 + 处置选项」，
  而非留空或写成通过。
- 长期记忆已同步：`p1_AXAuCUlvWRE`（真实换行口径 + PowerShell 落件死路合集）。
