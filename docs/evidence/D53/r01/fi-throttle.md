# FI-THROTTLE　并发限流支（KP45）

判定：**PASS**（两条拒绝路径各命中一次）　执行轮次：R17 / R18

## 1. 拒绝路径的实际结构（先纠拓扑图）

`ToolConcurrencyGate.submit()`（L70-102）**只有一次** `tryAcquire()`（L71），不存在「检查后再扣减」的二次动作。因此并发拒绝在实现上是两条**独立**支路，而非一条支路的两个阶段：

| 支路 | 落点 | 触发条件 | 命中用例 |
|---|---|---|---|
| ① 前置探测 | `ToolExecutionService:329-336` | `!hasCapacity()` → 直接构造 `DENIED + denyCode` | `FI-06` |
| ② 竞态兜底 | `ToolExecutionService:894-898` | `submit` 抛 `ToolRejectedException` → `GuardedRun.terminal(DENIED, denyCode, …)` | `RP-24` |

任务书 §1.3 拓扑图把 `RESOURCE_GUARD` 画成 `DENIED`，实测为 `BACKEND_FAIL + 5002`（TES L324-325、RemoteAiChatService L308-313）——图错文对，已登记偏差，本件只处理并发闸。

## 2. ① 前置支观测真值（`tool-call-d53-throttle.jsonl`，traceId `trace-fi-arch-6`）

```
toolName = get_device_status   outcome = DENIED    errorCode = 4030
attempt = 1                    retryCount = null   durationMs = 0
deadlineMs = 5000              resultBytes = 48    resultCount = null
argKeys = null                 argsDigest = f45ffebcf5a2
dataOrigin = DERIVED           dataSource = conversation_projection
```

构造：`applyGuardConfig(1, null)` 收口为单许可 → 单线程执行器内用 `concurrencyGate().submit(...)` 占住该许可并阻塞在 `freePermit.await()` → `holding.await()` 与 `assertFalse(hasCapacity())` **两道就位断言**（缺任一即本用例退化为空测）→ 再走公开 `execute`。

`durationMs = 0` 即「执行体一次都没跑」的行为面证据；`attempt = 1` 证明拒绝后未再开第二枪。

## 3. ② 兜底支观测真值（`RP-24`）

反射面直调 `runGuarded`（绕开 L329 前置探测），使 L894 成为唯一可达支路，断言三要素与前置支**全等**：

| 要素 | 前置支 FI-06 | 兜底支 RP-24 | 一致 |
|---|---|---|---|
| outcome | `DENIED` | `DENIED` | ✅ |
| errorCode | `4030` | `4030` | ✅ |
| attempts | `1` | `1` | ✅ |
| 执行体调用次数 | 0 | 0 | ✅ |

并附 `payload` 同串 `{"error":"CONCURRENCY_GUARD","outcome":"DENIED"}`。

**手法说明（勿误读为「构造了竞态」）**：本代没有伪造多线程竞态——单许可闸下 `hasCapacity()` 与 `tryAcquire()` 之间无法稳定插入抢占。改证「两支路终态一致」这一契约本身，比碰运气式的多线程注入更强：竞态若真发生，其落点即 L894，而 L894 的产出已被逐要素锁定与前置支相同。

## 4. 去闸反证（证拒因确为闸）

`FI-07`：同样占位量下把许可放宽（`applyGuardConfig(4, null)`）→ 调用照常成功。若不加此条，`FI-06` 的拒绝可能来自别的原因（如权限、校验），闸即未被证明。

`FI-08`：8 路并发注入下每一路都拿到终态，`peakInFlight() <= maxInFlight`，且结束后 `availablePermits()` 回到满值——证许可无泄漏（对应 `submit` 的 `finally` L97-101 与提交失败归还 L77-82）。

## 5. 指针

用例 `FI-06 / FI-07 / FI-08 / RP-24 / LB-10`；代码 `ToolConcurrencyGate:70-102`、`ToolExecutionService:329-336`、`:894-898`；原始载荷 `r01\audit-samples\tool-call-d53-throttle.jsonl`、`r01\audit-samples\d53-fi-concurrency-denied.json`。
