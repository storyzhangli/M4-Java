# D53 R02 功能完成度矩阵（人工审批线之后、终态权威件）

生成 2026-12-07。判据源为 `docs\temp_docs\D53\D53-项目迭代任务书Prompt-工具超时、限次与失败恢复.md`；实测源为 R31/R32 终轮日志与源码逐行扫描。
状态仅三值：**PASS**（已执行并通过）／**FAIL**（已执行且失败）／**NOT RUN**（未执行，不得视为通过）。

## 1. 三条功能需求（任务书需求①②③）

| 需求 | main 锚点（实测行号） | 测试锁点 | 结论 |
|---|---|---|---|
| ① 副作用操作默认不盲目重试（失败恢复） | `ToolExecutionService.java:65` `static final Set<String> RETRY_SAFE_SIDE_EFFECTS = Set.of("NONE", "DRAFT_ONLY")`（源码原文现读注入；T6 的 `DRAFT_ONLY` 入白名单即 Q1=A，唯一非 NONE 入册项，依据为库侧唯一约束）／`:71-72` `retrySafe`／`:874` `runGuarded` 定义／`:884` 重试判据合取（含 `sideEffect` 项） | RP 24 件（`D53RetryPolicyTest`）+ LB 17 件中的重试侧 + FI-06/07 双面 | **PASS** |
| ①的运行时接线（防「只单元绿」） | 六个 `executeXxx` 全部经 `runGuarded`：调用点 `:425 :498 :589 :674 :756 :846`，**无不带 `sideEffect` 的重载旁路** | 逐点扫描件 `docs\temp_docs\D53\D53-r02-guard-arg-scan.ps1` 留痕 | **PASS** |
| ② 超时 / 限次 / 限流三闸 | `:44` `MAX_TOOL_CALLS_PER_TURN=4`／`:47` `MAX_ATTEMPTS=2`／`ToolConcurrencyGate`（`D95/D96` 修复后 7110B/155L）／链级 `:341-348` | DG 20 + RG 20 + CTS 10 | **PASS** |
| ②的停机生命周期（H17③/H48④） | `ToolConcurrencyGate#close`：先入 `pending` 再 `execute`，`awaitTermination(2s)` 未终止落 WARN | **FI-18（本轮新增）** | **PASS（原 NOT RUN 已闭合）** |
| ③ 审批状态图 / 审核 API / 审计样例 | 沿用 D52 交付面；本代审计键契约 `record 21 / toOrderedMap 22 / schema properties 20` | `r01\audit-samples\` 24 件（含 6 件 `tool-call-d53-*.jsonl`） | **PASS** |

## 2. H43–H53 硬款落点

| 硬款 | 内容要点 | 落点 | 状态 |
|---|---|---|---|
| H43 | 重试判据加副作用闸（本代唯一 main 增量·R01） | `TES:884` | PASS |
| H44–H47 | 三闸终态映射、载荷字节、审计字段、`ToolOutcome` 不扩 | 终态：次数超限 `BACKEND_FAIL/5002/attempts=1`(51B)、并发超限 `DENIED/4030`(48B)、链级耗尽 `TIMEOUT/5002`(38B)；`ToolOutcome` 仍七值 | PASS |
| H48 | 四款可观测面（含④停机 WARN） | ①②③由 RG/FI 锁；**④本轮由 FI-18 补口** | PASS（④原 NOT RUN） |
| H49–H50 | 台账 SHA/引用点闭环；建件后逐点复核 | 引用点声明 11 / 磁盘命中 **11**；行号偏差 1 处（记 D93） | PASS |
| H51 | 冻结面（六件 schema、`ToolDefinitionFactory.java`、D45 原文） | 六件 SHA/字节逐条 `Get-FileHash` 复算不等数 **0**；`ToolDefinitionFactory.java` 未动 | PASS |
| H52–H53 | 权限矩阵 T4/T5 复演、`max-wall-ms` 无默认值（故意 fail-fast） | `r01\permission-matrix-t4t5-replay.csv`；`ToolGuardConfigurer:38` 无默认值，注释 `:23` 书面论证 | PASS |

## 3. KP49 复判（对 R01 报告的更正）

R01 的 `quality-report.md` 把 KP49 记 **FAIL**，依据是「源码注释不得指向未建件路径」的**清零**判据。
任务书 `D83` 已把该判据明文改为**三态**（枚举引用点 + 逐条定性 + 本代是否建件），理由原文为「源码注释里的证据件路径每轮都指向下一代才会建的目录」。
按 D83 复判：12 条被引路径终态 EXISTS 3 / ABSENT 9，9 条 ABSENT 均属「预登记路径，本代未建且已定性」，故 **KP49 = PASS（三态口径）**。
R01 的 FAIL 属**判据版本用错**，登记自纠 S-63；R01 件不覆盖，以本件与 `quality-report-R02.md` 为准。

## 4. 计数恒等与轮次

- 终态权威：**R31 全量 621 / 0F / 0E / 0Skipped / BUILD SUCCESS / 01:34**；**R32 随机类序同数 / 54.633s**。
- 恒等式：512（迁移基线） + 109（本代六类 DG20/RP24/LB17/**FI18**/RG20/CTS10） = **621**。
- 三口径（mvn 汇总 / surefire 逐类求和 / 源码 `@Test`）差值均为 **0**；`*Test.java` 74 类 + 1 支撑类 = 75 个测试 java 文件。
- 六类合计 167764B / 3019L / CR 合计 0。

## 5. 本轮 main 侧改动（相关性闸门已过）

| 文件 | 改动 | 指到的需求条目 |
|---|---|---|
| `ToolConcurrencyGate.java` | `D95` 计数/峰值登记前移；`D96` 自建 `FutureTask` 先登记后执行 | 需求② 并发闸与 H17③/H48④ 取证面 |
| `ToolExecutionService.java` | **未改**（64430B/1071L 维持 R01 态） | — |
| `pom.xml` / `ToolOutcome` / 六件 schema / `ToolDefinitionFactory.java` | **未动** | — |

## 6. 未完成与遗留（不得并入 PASS）

| 项 | 状态 | 说明 |
|---|---|---|
| H48④ 停机 WARN | **已闭合**（FI-18，R28e 绿） | 原 NOT RUN |
| D52 遗留 4 项（列注释 ALTER 越权、`ACCESS_ENABLED=true` 部署前置、401/403 折叠 4030、草稿表继承面收窄） | 待用户拍板 | 非本代授权范围 |
| Q2/Q3/Q5/Q6/Q7、A-24 追认、A-28 `.gitattributes`、D84 口径 | 待用户拍板 | Agent 不代决 |
| DoD-11 零越界口径下的 main 改动确认 | 待用户追认 | 本轮改了 `ToolConcurrencyGate`，属 L2 需求驱动但涉 main |
| 前代注释失真：`ToolGuardConfigurer:26` 指向不存在的 `D53SchemaDescriptorGuardTest` | 记 D94，未改（归属未确认，git log 空） | 实质锁由本代 DG-04/CTS-02 承担 |
## 7. 六类明细（现算）

| 测试类 | 字节 | 行数 | @Test | 行尾 |
|---|---|---|---|---
| D53DeadlineGovernanceTest | 20216B | 389L | 20 | CR=0 |
| D53RetryPolicyTest | 26115B | 454L | 24 | CR=0 |
| D53LoopBoundTest | 24138B | 444L | 17 | CR=0 |
| D53FaultInjectionTest | 55096B | 961L | 18 | CR=0 |
| D53ResilienceGuardTest | 23597B | 446L | 20 | CR=0 |
| D53ResilienceContextSliceTest | 18602B | 325L | 10 | CR=0 |
