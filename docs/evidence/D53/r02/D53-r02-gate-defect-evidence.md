# D95 / D96 定档证据（并发闸两处真缺陷）

取证链：R27 随机类序红点 → R28/R28d 定位 → R28e/R31/R32 复验。全部为实测，非推断。

## 1. 触发（R27，修复前）

命令：`mvn -f D53\pom.xml -pl D53_TTLAFR -Dsurefire.runOrder=random -o test`（PowerShell）
结果：**620 / 1F / 0E / 0Skipped / BUILD FAILURE / 51.739s**
红件原文（`logs\D53\mvn-test-R27-full-randomorder.log:367-374`）：

```
org.opentest4j.AssertionFailedError: 峰值应真达到 4，否则未形成占满态 ==> expected: <4> but was: <3>
	at com.zl.d53.tool.D53FaultInjectionTest.concurrencyGateDeniesWhenExhausted(D53FaultInjectionTest.java:233)
```

**为什么这不是「测试不稳」**：同用例 L206 先 `applyGuardConfig(4, null)`、L207 断言 `maxInFlight()==4` 通过；L231 `hasCapacity()==false`、L232 `availablePermits()==0` 均通过——许可确实被 4 个占位任务占满（`inside.await(10s)` 返回 true，即四个执行体都进到方法里）。**许可占满而峰值只记到 3，只能是计数登记晚于任务开跑。**

## 2. D95：`inFlight`/`peakInFlight` 登记晚于任务启动（main 侧）

改前顺序：`permits.tryAcquire()` → `executor.submit(call)` → `inFlight.incrementAndGet()` → `peakInFlight.accumulateAndGet()`。
虚拟线程可在 `incrementAndGet()` 执行前就已进入 `call`，于是「任务在飞」与「计数在飞」之间存在窗口：

- 后果一：`peakInFlight` **低报**实测并发。而 `peakInFlight` 正是 H48/KP43/DoD-5 用来证明「闸真生效」的取证面——取证面自身失真，等于「配了许可数」被当成「限住了并发」。
- 后果二：R22 的同族顺序耦合在类间重现（R22 是 FI-12 目录扫描吃到 FI-15 产物；本轮是跨类的调度时序差异把窗口暴露出来）。

修法：计数与峰值登记前移至交执行器之前（`ToolConcurrencyGate.java:80-81`），提交失败路径同步回退计数（`:92`）。

## 3. D96：`pending.add` 滞后于任务启动，停机 drain 取到空队列（main 侧）

FI-18 首跑（`mvn -f ... -Dtest=D53FaultInjectionTest#closeWarnsWhenExecutorDoesNotTerminate`，R28d）为取证轮，断言消息给出全部事实：

```
org.opentest4j.AssertionFailedError: H48④：停机未终止须恰落 1 条 WARN；cost=1ms holderAlive=false permitsAfter=1 win0=1796636566614 体内时长ms=-1796636566614 submitReturnAt=0 exit=[THREW:java.util.concurrent.CancellationException / null, 1796636566614] 全部捕获=[WARN :: FI18-PROBE appender 控制组] ==> expected: <1> but was: <0>
```

逐项读数：`win[0]≠0`（执行体已进入）、`win[1]=0`（执行体未跑完，体内时长为负说明未赋终值）、`exit[0]=THREW:CancellationException`、`cost=1ms`（`awaitTermination` 立刻返回）、`permitsAfter=1`（许可已归还）、探针 WARN 已在 `allLines` 中（证明 appender 与日志通路正常，**不是捕不到，是没发**）。

结论：`close()` 走 `pending.toArray()` 时该任务**尚未入 `pending`**（原代码 `pending.add(future)` 在 `executor.submit` 之后），于是 drain 到空队列 → 既不 `cancel`，`awaitTermination` 又因任务实际已随 holder 退出而结束 → **WARN 支永不触发**。H17③「不留滞留任务」在该窗口内是虚的：一个刚开跑、且不响应中断的任务，停机时既看不到也取消不了。

修法：自建 `FutureTask<T>`，**先 `pending.add` 再 `executor.execute`**（`:85-88`）；提交失败路径同时 `pending.remove` + 回退计数 + 归还许可（`:91-93`）。

## 4. 复验（修复后）

| 轮次 | 命令要点 | 结果 |
|---|---|---|
| R28e | 单测 FI-18 | 1/0F · **SUCCESS · 4.176s**（`cost≥2000ms` 等满 + 恰 1 条 `CONCURRENCY_GUARD 执行器` WARN + `cost<6000ms` 不死等） |
| R29 | 全量 | 621/0F/0E/0Skipped · SUCCESS · 01:34 |
| R30 | 全量 + random 类序 | 621/0F/0E/0Skipped · SUCCESS · 56.293s |
| R31 | 全量（注释校正后终态） | **621/0F/0E/0Skipped · SUCCESS · 01:34** |
| R32 | 全量 + random 类序（终态） | **621/0F/0E/0Skipped · SUCCESS · 54.633s** |

R27 的 1F 在 R30/R32 同命令下不复现，且**未使用改名、跳号、`@Disabled` 或调整执行序等绕过手段**——修复落在 `ToolConcurrencyGate.submit` 的登记时序。

## 5. 零行为变更证据

- `submit` 对外语义未变：许可不足仍抛 `ToolRejectedException`（`:72-74`），超时仍 `cancel(true)` 后抛 `TimeoutException`（`:98-100`），`finally` 仍撤登记+回退计数+归还许可（`:107-110`）。
- 三闸终态映射与载荷字节不变：次数超限 `BACKEND_FAIL/5002`(51B)、并发超限 `DENIED/4030`(48B)、链级耗尽 `TIMEOUT/5002`(38B)。
- `ToolOutcome` 未扩（仍七值）；`DEFAULT_MAX_IN_FLIGHT` 仍与 `MAX_TOOL_CALLS_PER_TURN` 同源（H45 锁面未动）。
- 六件 schema SHA/字节未受影响（`ToolConcurrencyGate` 不在 H51 冻结清单内），RG-11 锁的 `ToolDefinitionFactory.java` 未动。
- 全量 621 件在改动前后同为全绿（改前 620 绿 + 改后 621 绿），无任何用例因该修复由绿转红或由红转绿以外的变化——唯一由红转绿者即 R27 的 FI-06。
