# FAULT-INJECTION-REPORT　五类故障注入报告（R3 / 五段四列）

执行轮次：**R18**（终局全量 `617/0F/0E/0Skipped`，`BUILD SUCCESS`，`01:39`，日志 `r01\mvn-test-R18-full-617.log`）
注入用例：`D53FaultInjectionTest` **14 件** + `D53RetryPolicyTest` **24 件** + `D53DeadlineGovernanceTest` **20 件** + `D53LoopBoundTest` **17 件**
产件事件：`FI-12` 于同一用例内自造六条注入链 → `r01\audit-samples\tool-call-d53-*.jsonl` **6 件**

「是否符合恢复策略」一列的判据 = 三条硬规则：① 终态码族正确（H19 映射表，禁互洗）② 重试次数符合 H43（结果码 ∧ 副作用白名单）③ 拒绝/超时态下执行体零调用（不产生副作用）。

## 段一　离线 / 后端不可达（KP41）

| 注入手法 | 期望终态 | 实测终态 | 符合恢复策略 |
|---|---|---|---|
| 替身 `thenThrow(new IllegalStateException("注入：库存源不可达"))`，T5 `query_spare_stock`，`ctx(null)`，traceId `trace-fi-arch-3`（`FI-01`/`FI-12`） | `BACKEND_FAIL` + `5000` + `attempts=1`，WARN 含根因类名 | `outcome=BACKEND_FAIL errorCode=5000 attempt=1 retryCount=null durationMs=2 resultBytes=81 resultCount=null` | ✅ 异常支不进重试；载荷串 `{"error":"BACKEND_FAIL","code":"5000","message":"系统繁忙，请稍后重试"}` 实测 **81B** == `resultBytes` |
| 未注册工具名 `"no.such.tool"`（`RP-19`/`CTS-05`，`TES:303-310`） | `BACKEND_FAIL` + `5000` + `attempts=1`，执行体**零**调用 | `attempts=1`，替身 `verifyNoInteractions` 通过 | ✅ 短路支不占许可、不进 `runGuarded` |
| 执行体返回 `null` 载荷（`FI-10`） | 不得 NPE 逃逸，归 `BACKEND_FAIL` 族 | `BACKEND_FAIL`，无异常逃逸 | ✅ |
| 对照：`BACKEND_FAIL` **返回值**（非异常）且 `sideEffect=NONE`（`FI-02`） | 过闸后重试一枪 | `attempt=2 retryCount=1`，次枪成功即 `SUCCESS` | ✅ 与上一行构成「同名不同数」的分支区分 |

## 段二　有限重试与副作用（KP42，本代最高价值项）

| 注入手法 | 期望终态 | 实测终态 | 符合恢复策略 |
|---|---|---|---|
| 反射面拨 `sideEffect="NONE"`（`RP-09`） | `attempts=2` | 2 | ✅ 白名单内 |
| 反射面拨 `sideEffect="DRAFT_ONLY"`（`RP-10`/`RP-03`） | 2（按 Q1=A 裁决；任务书 §4 原文写 1，冲突见 **D84**） | 2 | ✅ 入册依据为库侧 `uk_draft_key` 实测在册 |
| 反射面拨 `sideEffect="UNKNOWN"`（`RP-11`/`RP-04`） | `attempts=1` | 1 | ✅ 缺省拒绝 |
| 反射面拨 `sideEffect=null` / `""` / `"none"` / `"NONE "`（`RP-05`/`RP-06`/`RP-12`） | 一律 `attempts=1` | 1 | ✅ fail-closed，含空值且不 NPE |
| `SUCCESS` + `NONE`（`RP-13`） | 仍 `attempts=1`（合取另一支） | 1 | ✅ 结果码支独立有效 |
| 两枪皆 `BACKEND_FAIL`（`FI-03`/`RP-22`，traceId `trace-fi-arch-1`） | 止于 `attempts=2`，禁第三枪 | `attempt=2 retryCount=1 resultBytes=21` | ✅ 成本不放大 |
| 慢首枪后重试（`RP-23`，deadline=1000ms，首枪 700ms、次枪需 800ms） | 次枪只享剩余 → 不得 `SUCCESS` | `attempt=2`，终态非 `SUCCESS`，总耗时 < 1400ms | ✅ 总预算语义，禁每枪满额翻倍 |
| T1..T6 六个在册工具行为面（`RP-15..RP-18`） | 与 H43 落地前逐要素相同 | 全等；R02→R03→R18 = 512→512→617 全绿 | ✅ 行为零变更 |

## 段三　超时与取消真实生效（KP43 / H48）

| 注入手法 | 期望终态 | 实测终态 | 符合恢复策略 |
|---|---|---|---|
| 替身 `Thread.sleep(600)` + `ctx(120L)` 显式短 deadline（`FI-04`/`FI-12`，traceId `trace-fi-arch-5`） | `TIMEOUT` + `5002`，工作线程被真中断 | `outcome=TIMEOUT errorCode=5002 attempt=1 durationMs=121 deadlineMs=120 resultBytes=64` | ✅ `TIMEOUT_PAYLOAD` 实测 **64B** == `resultBytes`；`dur>deadline` 仅 1ms 调度粒度，非预算翻倍 |
| 中断标志恢复（`FI-05`） | 不吞中断，池内后续任务不受污染 | 中断位被置起后如实恢复 | ✅ |
| 链级预算耗尽 `ctxWithChain(0L)`（`FI-09`/`DG-10`，traceId `trace-fi-arch-4`） | `CHAIN_BUDGET` / `TIMEOUT` + `5002`，执行体零调用 | `attempt=1 durationMs=0 resultBytes=38`（载荷 `{"error":"CHAIN_BUDGET","code":"5002"}` 实测 **38B**） | ✅ `durationMs=0` 即执行体从未被调用（派发前拦截，与段三首行「真跑后被 cancel」是两支不同路径） |
| 峰值在飞回落（`FI-08`） | 故障注入后 `peakInFlight` 与许可数回落基线 | 8 路并发每路皆有终态，`peakInFlight <= maxInFlight`，结束后 `availablePermits()` 满值 | ✅ 许可无泄漏 |
| 时钟同源（H48，D52 AP-06 假 4090 教训） | 断言不依赖系统墙钟 | deadline 由 ctx 显式注入，被测侧读同值；结论用 `attempt`/终态判别，不用绝对耗时 | ✅（**独立 Clock 注入面未做**，见质量报告 §4 说明） |

## 段四　重复响应与幂等（KP44）

| 注入手法 | 期望终态 | 实测终态 | 符合恢复策略 |
|---|---|---|---|
| `thenReturn(failTicket(), failTicket())`（`FI-03`） | 不产生第三次执行 | `attempt=2` 止 | ✅ |
| 每次注入的审计落库次数（`FI-11`） | 恰好 1 行，禁双记/漏记 | 1 行/注入 | ✅ 重试两枪在同一行内以 `attempt`/`retryCount` 表达 |
| 库层同键二写（真连 `ai_db`，事务内 `ROLLBACK`） | 被 `uk_draft_key` 拒绝 | `sqlState=23000` / `errorCode=1062` / `Duplicate entry 'KEY-PROBE-SAME' for key 'one_ticket_draft.uk_draft_key'`；`0 → 2 → rollback → 0`，`NO_RESIDUE=true` | ✅ 应用层单原语 `store.putIfAbsent`（`TicketDraftService:122`），三层短路 L1>L2、L3 不参与裁决 |
| 异键写入（反面） | 照常写入，证拒绝源于键冲突而非全面禁写 | `diffKey.insertRows=1` | ✅ |
| 「无唯一索引时 2 行」对照 | — | **NOT RUN**（须建表/ALTER，L1 未授权）→ 以异键成功作等价反面，登记 **D85** | ⚠️ 信息量不等价，已在 `fi-duplicate-response.md §4` 写明差距 |

## 段五　限流与无限循环（KP45 / KP48）

| 注入手法 | 期望终态 | 实测终态 | 符合恢复策略 |
|---|---|---|---|
| `applyGuardConfig(1,null)` + 单线程占位（`FI-06`/`FI-12`，traceId `trace-fi-arch-6`） | `DENIED` + `4030`，执行体零调用，**禁落 5000 族** | `outcome=DENIED errorCode=4030 attempt=1 durationMs=0 resultBytes=48`（`{"error":"CONCURRENCY_GUARD","outcome":"DENIED"}` 实测 **48B**） | ✅ 前置支 `TES:329-336` |
| 竞态兜底支（`RP-24`，反射绕开前置探测） | 与前置支三要素全等 | `DENIED` / `4030` / `attempts=1` / 执行体 0 次 / 同载荷串 | ✅ `TES:894-898` 未落 `catch (Exception)` 的 5000 族（H19） |
| 去闸面（`FI-07`） | 同占位量下放宽许可即照常执行 | 通过 | ✅ 证明 FI-06 的拒因确为闸 |
| 模型恒回 toolCalls（`LB-04`） | 模型调用数被钳在 `MAX_TOOL_ROUNDS==5` | 钳制成立；`LB-16` 断链 `TOOL_LOOP_GUARD` WARN 在位（不静默） | ✅ 杜绝无界外呼 |
| 单轮 5 个 toolCalls（`LB-07`） | 第 5 个不执行并回注 `RESOURCE_GUARD` 文本 | 成立，服务侧用 `5002` 族码不新造（`LB-08`） | ✅ |
| 次数超限终态（`LB-09`） | `BACKEND_FAIL` + `5002` + `attempts=1`（**非** `DENIED`） | 成立 | ✅ 与 `LB-10`（并发 `DENIED`+`denyCode`）分列，同码族不同终态 |
| R2 族第 4 次（`LB-11`/`LB-12`） | `5002` 且不进执行体（族计数由循环侧下传） | 成立 | ✅ 族计数与同名计数分流未被混用 |
| 早收敛正对照（`LB-06`） | 第二轮无 toolCalls 即正常出口，守卫不误伤 | 成立 | ✅ 排除 `LB-04` 恒真 |

## 附　产件纪律与两条必须点名的观察

1. **禁记参数原文与凭据**：六件 JSONL 的 `argsDigest` 均为 12 位摘要（如 `8959bf6ad7e1`），`argKeys` 只记键名（如 `["partCode"]`），全件无 `password` / `apiKey` / `token` 字段——H9 达成。键序与 `ToolAuditRecord.toOrderedMap()` 的 **22 键**同序（`LinkedHashMap` 保序），回读断言在 `FI-12` 内完成。
2. **顺序耦合已排除**：`FI-12` 自带六条注入链产件，不读其他用例的副作用（首版把产件分散到各用例、本用例只数目录，因 JUnit 不保证方法序而只见 3 件即翻红——已改为自产自用）。
3. **代际命名**：六件皆 `tool-call-d53-`，本代六类内 `'d50'`/`'d51'`/`'d52'` 字面量命中 **0**；同目录另有 **5 件 `tool-call-d50-audit-*.jsonl`** 系迁移件写死字面量所产，依 L0（不回写前代件、不删历史证据）**保留原样**并登记 **D87**，明细见 `probe\kp50-naming-scan.md`。
4. **`dataOrigin` 在失败行上仍是声明值**：如离线行记 `dataOrigin=AVAILABLE` / `dataSource=mysql:one_spare_stock`。这是 `TES:979`/`:981` 的既有冻结语义（恒取 `meta.*`），**不是**「本次真取了数」的证据；审计判读须用 `outcome`+`errorCode`+`resultCount`/`resultBytes`。详见 `fi-offline.md §3`。
