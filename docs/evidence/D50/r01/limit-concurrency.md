# 上限二：并发在飞（H17，D50 R01）

## 缺陷实证（收敛前）

探针件 `docs/evidence/D50/probe/kp13-concurrency-probe.txt`（1496B / 18 行）实测：
32 路并发提交，`AtomicInteger` 峰值计数两轮均为 **32 == 提交数**，即
`newVirtualThreadPerTaskExecutor()` **完全无界**，D17 成立（不是推断，是峰值观测）。

## 收敛后

| 项 | 实测 |
|---|---|
| 闸门类 | `ToolConcurrencyGate`（6072B / 143 行） |
| 默认上界 | `DEFAULT_MAX_IN_FLIGHT = ToolExecutionService.MAX_TOOL_CALLS_PER_TURN`（L37，**同源引用**非另立数字） |
| 构造钳制 | L48（≤0 归一，防配置倒挂） |
| 工厂 | `withDefaults()` L53 |
| 提交口 | `submit(Callable<T>, long) throws Exception` L68 |
| 拒绝 | L70 `throw new ToolRejectedException("in-flight 许可耗尽 maxInFlight=" + maxInFlight)` |
| 异常类型 | `ToolRejectedException extends RuntimeException`（L138，**不受检**） |
| 配置键 | `app.tool.concurrency.max-inflight`，环境变量 `TOOL_CONCURRENCY_MAX_IN_FLIGHT`，缺省 4 |

## 拒绝策略选型

选「立即拒绝」而非「排队等侯」：排队会把超时压力转移到链级墙钟，且与回合级预算不可加；
见 `D50-02 §3.2`。

## 两处行为要点（本代新增，须留痕）

1. **前置裁决**：`execute()` L300 检 `hasCapacity()`，不足即 `DENIED + denyCode`（既有）。
2. **竞态兜底**：前置通过后 `submit()` 仍可能抛 `ToolRejectedException`。原实现无显式分支，
   会落 `catch (Exception)` → `BACKEND_FAIL/5000`；本代在 `runGuarded` 内新增显式分支映射
   `DENIED`，与前置裁决面同码同串。依据：`D50ConcurrencyAndChainGuardTest` 断言
   「并发超限落 DENIED（H19，禁造新码）」，属契约对齐而非扩语义。全量 [INFO] Tests run: 322, Failures: 0, Errors: 0, Skipped: 0 证明无测试依赖旧形态。

## 停机与许可泄漏

自审发现见 `D50-02 §3.3`：闸门关闭路径与许可归还的配对关系是本类唯一真实的泄漏面，
已按 `assertThrows(ToolRejectedException)` 与停机用例分别锁定，且测试明确禁止把「停机」与
「并发超限」合并为同一异常以免误诊。
