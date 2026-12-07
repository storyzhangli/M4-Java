# LOOP-BOUND　循环上界与计数分流

判定：**PASS**　用例 `D53LoopBoundTest` 17 件（`LB-01..LB-17`），R18 全绿

## 1. 双上界的算术关系（现读源码，非推导）

| 常量 | 值 | 落点 | 关系 |
|---|---|---|---|
| `MAX_TOOL_CALLS_PER_TURN` | **4** | `ToolExecutionService:44`（public） | 单回合工具调用上限 |
| `MAX_TOOL_ROUNDS` | **5** | `RemoteAiChatService:67` | `= MAX_TOOL_CALLS_PER_TURN + 1` |

`+1` 而非另写字面量：`LB-03` 锁定该写法（消副本，H45 相关性约束）——若两处各写一个数字，改一处即静默失配。

`LB-01` 断言三者同时成立：`MAX_TOOL_ROUNDS == MAX_TOOL_CALLS_PER_TURN + 1 == 5`。
`LB-02` 断言两者**均为编译期常量**（`static final int`），既是文档事实，也是本代不做运行期置值反证的根据（见 `gate-selftest.md §4`）。

## 2. 为什么 +1：最后一轮要给模型收口

`while(true)` 循环（`RemoteAiChatService:293`）每轮可能返回若干 toolCalls。上界取「调用上限 + 1」的用意是：第 5 轮不再执行工具，而是把断链信号回注给模型，让它有机会给出最终答复——`LB-04`（模型恒回 toolCalls 时模型调用数被钳在上界）与 `LB-06`（第二轮无 toolCalls 即正常出口）构成这对语义的正反两面。

断链处 `:300` 显式跳出并打 `TOOL_LOOP_GUARD` WARN（`LB-16`）——**断链不静默**，日志面可直接发现，这是 H47 的观测要求。

## 3. 三闸终态（逐行核实，与任务书 §1.3 拓扑图不一致处见 D86）

| 闸 | 触发点 | 终态 | 载荷 | attempts |
|---|---|---|---|---|
| 次数超限（执行侧） | `TES:316-327` | `BACKEND_FAIL` + **5002** | `{"error":"RESOURCE_GUARD","outcome":"BACKEND_FAIL"}` | 1 |
| 并发超限 | `TES:329-336` | `DENIED` + **4030**（denyCode） | `{"error":"CONCURRENCY_GUARD","outcome":"DENIED"}` | 1 |
| 链级耗尽 | `TES:341-348` | `TIMEOUT` + **5002** | `{"error":"CHAIN_BUDGET","code":"5002"}` | 1 |
| 服务侧同族 | `RemoteAiChatService:308-313` | 不执行工具，直接回注 `RESOURCE_GUARD` 文本 | 同上串 | — |

三条终态互不互洗由 `RG-16` 锁定；`LB-09` 与 `LB-10` 分别锁「次数闸落 BACKEND_FAIL+5002」与「并发闸落 DENIED+denyCode」，即**同码族不同终态**的两支必须分列。

## 4. 计数分流：族计数与同名计数不是一回事

`LB-12` 锁循环侧按 `riskLevel` 分流：**R2 传族计数，R1 传同名计数**。工程后果：

- `LB-11`：R2 族（T3/T4/T5）在同一回合内**第 4 次**即 `5002` 且不进执行体——即使三次调用的都是不同的 R2 工具，族额度照样共用；
- 同名计数则只在同一 `toolName` 上累加（`TES` 的 `sameToolCalls` 形参）。

这两把尺子若被实现混用（例如把 R2 族当成同名计数），`LB-11` 会直接翻红，`LB-05` 也会失配。

## 5. 链级剩余量的下传与钳制

| 用例 | 锁定点 |
|---|---|
| `LB-13` | 有闸态：ctx 内出现 CHAIN 键且**严格递减**（两次调用不共享满额） |
| `LB-14` | 去闸态（`chainWallBudgetMs<=0`）：ctx **原样下传**，不注入链级键 |
| `LB-15` | 服务侧不另立墙钟数字——`29000` 字面量禁出现在 `RemoteAiChatService`（单一真值源 H16） |
| `LB-17` | 运行期真反证：同一执行体同一耗时，只拨链级剩余量 → 结论随之翻转 |
| `DG-11` | 钳制取小不取大：链剩 50ms + catalog 8000ms → 按 50ms 收口（`TES:349`） |

## 6. 指针

`r01\gate-selftest.md`（反证矩阵）、`r01\fi-timeout.md`（超时支与链级支的路径差）、`r01\endpoint-baseline-unchanged.md`（本代未触碰端点面）；日志 `logs\D53\mvn-test-R18-full-final.log`。
