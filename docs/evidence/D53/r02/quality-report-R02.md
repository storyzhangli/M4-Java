# D53 质量报告（R02 轮）——完成度核对、缺陷修复与终态验收

轮次：D53「工具超时、限次与失败恢复」**R02 执行轮**。日期 2026-12-07。
本轮用户指令拆解为四问：① 扫描核对功能完成度 ② 未完成的功能继续迭代 ③ 在完成全部功能前提下检查明显缺陷并修复 ④ 出具质量报告。
判据源：`docs\temp_docs\D53\D53-项目迭代任务书Prompt-工具超时、限次与失败恢复.md`（**以 D83 改判后的三态判据为准**）。
本报告自 R31/R32 起为**唯一权威终态口径**，R01 的 `quality-report.md`（620/R25）转为历史留痕，不再作为引用基准。

---

## 1. 结论（先看这里）

| 维度 | 结论 |
|---|---|
| 终态全量 | **621 / 0F / 0E / 0Skipped / BUILD SUCCESS / 01:34**（R31） |
| 随机类序稳定性 | **621 / 0F / 0E / 0Skipped / BUILD SUCCESS / 54.633s**（R32） |
| 功能完成度 | 需求①②③ **全 PASS**；H43–H53 **全 PASS**；H48④ 由 R01 的 **NOT RUN 闭合为 PASS** |
| 本轮 main 侧改动 | **1 个文件**：`ToolConcurrencyGate.java`（D95 计数时序、D96 停机登记时序） |
| 本轮测试侧改动 | **1 个文件**：`D53FaultInjectionTest.java` 新增 `FI-18`（17→18 件） |
| 绕过手段 | **零**：未改名、未跳号、未加 `@Disabled`、未调执行序、未放宽断言 |
| 计数恒等 | 512 + 109 = **621**，三口径差值 **0** |

**一句话**：本轮真正的问题不在「功能没做」，而在**取证面自身有 bug**——用来证明「并发闸真生效」的 `peakInFlight` 与用来保证「停机不留滞留任务」的 `pending` 登记，都晚于任务实际启动。随机类序把这两个窗口撞出来了。

---

## 2. 完成度核对（三问之一）

明细件：`D53-r02-completion-matrix.md`。要点：

| 项 | R01 状态 | R02 复核 | 依据 |
|---|---|---|---|
| 需求① 副作用不盲目重试 | PASS | **PASS（并补运行时接线证据）** | 六个 `executeXxx` 全部经 `runGuarded` 且全部传 `meta.sideEffect()`：调用点 `ToolExecutionService.java:425/498/589/674/756/846`，定义 `:874`，判据合取 `:884`，**无不带 sideEffect 的重载旁路** |
| 需求② 超时/限次/限流 | PASS | **PASS** | 三闸终态与载荷字节未变（51B/48B/38B）；`ToolOutcome` 仍七值 |
| 需求③ 状态图/审核 API/审计样例 | PASS | **PASS** | `r01\audit-samples\` 24 件；审计键 record 21 / toOrderedMap 22 / schema properties 20 |
| H48④ 停机 WARN | **NOT RUN** | **PASS** | 新增 `FI-18`，R28e 实测 `cost≥2000ms` 等满 + 恰 1 条 `CONCURRENCY_GUARD 执行器` WARN |
| KP49 悬空引用 | **FAIL** | **PASS（三态口径）** | 判据版本更正，见 §3 |
| H50 引用点复核 | 建件已做，逐点复核**缺** | **PASS** | 声明 11 处 / 磁盘命中 **11** 处，全部指向同一件 |
| 台账 `testTotals` | **未回填（仍是 616/R13）** | **已回填 621/R31** | 11 处源码注释把它当权威，不回填即为假账 |

## 3. KP49 复判与对 R01 报告的更正（自纠 S-63）

R01 报告记 KP49 = FAIL，用的是「源码注释不得指向未建件路径，须**清零**」。
任务书 **D83** 已把该判据明文改为**三态**：「枚举 + 逐条定性 + 本代是否建件」，并给出理由——源码注释里的证据件路径每轮都指向下一代才会建的目录。
按 D83 复判：12 条被引路径 = EXISTS 3 / ABSENT 9；9 条 ABSENT 逐条定性为「预登记路径，本代未建且已在件内说明」，无一条属「指向本代应建而未建的件」。
故 **KP49 = PASS（三态口径）**。R01 的 FAIL 是把上一代判据套到本代（同时违反在册偏好「核验前代交付件须用该代自身任务书判据」的反向情形），登记自纠 **S-63**。R01 件不覆盖。

## 4. 缺陷修复（三问之三）

两条都是 **main 侧真缺陷**，定档证据见 `D53-r02-gate-defect-evidence.md`。

| 编号 | 位置 | 缺陷 | 触发证据 | 修法 | 复验 |
|---|---|---|---|---|---|
| **D95** | `ToolConcurrencyGate#submit` | `inFlight` 自增与 `peakInFlight` 登记晚于 `executor.submit` → 虚拟线程可先跑后计数 → **峰值低报** | R27 随机序：FI-06 许可确实占满（`availablePermits()==0` 已过）而 `peakInFlight()==3`，`expected: <4> but was: <3>` | 计数/峰值前移至交执行器之前（`:80-81`），提交失败同步回退（`:92`） | R30/R32 随机序 621 全绿 |
| **D96** | 同上 | `pending.add(future)` 晚于任务启动 → `close()` 的 `pending.toArray()` 可取到**空队列** → 既不 cancel 也判不出未终止，H17③「不留滞留任务」在该窗口内为虚 | R28d FI-18 首跑自记窗口：`exit=THREW:CancellationException`、`cost=1ms`、`permitsAfter=1`、探针 WARN 已入列（证明不是捕不到，是没发） | 自建 `FutureTask` **先入 pending 再 `executor.execute`**（`:85-88`），失败路径撤登记+回退+归还（`:91-93`） | R28e FI-18 绿；R31/R32 全绿 |

**为什么这属于「明显缺陷」而非可留待下代**：`peakInFlight` 是本代 KP43/DoD-5/H48 用来「自证闸生效」的唯一取证面；取证面低报会让后续每一代都建立在假绿之上。D96 直接推翻 H17③ 的书面承诺。两者都不需要改契约、不需要建表、不需要扩枚举，属 L2 需求驱动（改动指到需求②与 H48 原文），已按在册偏好留痕执行。

**零行为变更自证**：`submit` 对外语义（许可不足抛 `ToolRejectedException`、超时 `cancel(true)` 后抛 `TimeoutException`、`finally` 撤登记/回退/归还）逐项保留；三闸终态映射与载荷字节不变；`ToolOutcome` 未扩；`DEFAULT_MAX_IN_FLIGHT` 仍与 `MAX_TOOL_CALLS_PER_TURN` 同源（H45 锁面）；H51 冻结面未触碰（六件 schema SHA/字节复算不等数 **0**，`ToolDefinitionFactory.java` 未动）。改前 620 全绿、改后 621 全绿，唯一由红转绿者即 R27 的 FI-06。

## 5. 台账与引用点闭环（H50 补强硬款）

- **11 处引用点**：`ToolContextKeys:55`、`ToolDefinitionFactory:54/80/107/174`、`ToolExecutionService:102`、`ToolRegistry:102/119`、`application.yml:112/254`、`ToolDescriptor:61` → 全部解析到 `docs\evidence\D53\probe\d53-protocol.json`。
- **偏差 D93**：任务书把 `ToolExecutionService.java` 的引用行记成 75，实测引用在 **102**（75 为字段声明行）；计数 11 不变。建议下代改任务书措辞，不改代码。
- **台账回填**：`testTotals` 原为 616/classes 75/`canonicalTestLog=R13`，件内自陈「须以最终全量日志为准回填」却未回填 → 先回填至 620/R25，本轮再回填至 **621/R31**，并新增 `backfilledAt`、`protocolRefPointsVerified`、`r02Round`（含 D95/D96 全记录）。历史中间态值（616、620）不回删，仅在 `note` 说明。台账终态 **8,758B / LF / 无 BOM / JSON 可解析**。
- 六件 `schemaSha256`/`schemaBytes` 逐条 `Get-FileHash` 复算：**不等数 0**。

## 6. 本轮新增偏差 / 自纠 / 禁做

偏差（续 D92）：

| 编号 | 内容 | 处置 |
|---|---|---|
| D93 | 任务书引用行号 75 vs 实测 102 | 只登不修（建议下代改任务书） |
| D94 | `ToolGuardConfigurer.java:26` 注释称在册性由 `D53SchemaDescriptorGuardTest` 的 D-06 锁定，**该类不存在**（实为 `D51SchemaDescriptorGuardTest`）；实质锁已由本代 DG-04/CTS-02 承担 | 注释级失真，未改前代件（该文件 git log 空、归属未确认） |
| **D95** | 并发闸计数时序（main） | **已修**，R30/R32 复验 |
| **D96** | 停机 `pending` 登记时序（main） | **已修**，R28e/R31 复验 |
| **D97** | `FIXTURE-SHA256.txt` 的 `fixture-truth.json` 行在本代工作区为 `9a00bc…`，HEAD 内为 `82771a…`；而 `git hash-object` 证明夹具本体与 HEAD blob 全等（11,798B）——即 HEAD 提交时的 manifest 行本就与本体不自洽。根因正是 `.gitattributes` 自述的 D50 `DEF-D`：checkout smudge 改写夹具行尾使文件级哈希漂移，而 **D53 夹具目录不在 `-text` 册内** | 现态自洽（manifest==实测，完整性用例绿）；**A-28 由「建议」升为「下代必办」**，且须做 fresh-clone 复跑才能真正证伪 |

自纠（续 S-62）：

- **S-63**：R01 报告 KP49 用错判据版本（清零 vs D83 三态）→ 已按 D83 复判并说明。
- **S-64**：本轮对 `D53FaultInjectionTest.java` 使用了**未校验命中数**的 `.Replace()`，同构片段串扰到 FI-14（编译错 5 处），已按行号手术复原并逐项回读确认（净减 4 行，FI-14 与首版一致）。
- **S-65**：串扰根因是我把源码锚点 `-> ` 误写成 `=>`（字符码 45,62 vs 61,62），连续两轮 MISS 仍未察觉——此后匹配串必须先 dump 实际字符码再写。
- **S-66**：曾把两处缺陷临时标成 `DEF-AR/DEF-AS`，而 `DEF-*` 是禁做清单专用命名空间 → 已改为偏差号 D95/D96，main/test 内误用清零（残留 `DEF-A/B/C` 为前代既有整改标签，非误用）。
- **S-67**：R01 汇报「git diff --stat = 2 files / 48+ / 11-」未含 `FIXTURE-SHA256.txt`；本轮实测为 **3 files / 65+ / 18-**，第三条即 D97，属当时漏记。
- **S-68**：本轮曾一度判「T6 绕闸」，逐行读 `:846-847` 后证伪（T6 同样经 `runGuarded` 并传 `sideEffect`），结论以 §2 为准。

禁做清单（续 DEF-AQ）：

- **DEF-AR**：禁在同文件存在同构片段时用未校验命中数的 `.Replace()` 打补丁；命中数 ≠ 1 即放弃并改用行号 + 前后行双锚定。
- **DEF-AS**：禁凭记忆写源码锚点串；匹配失败两轮内必须 dump 实际字符码比对。
- **DEF-AT**：禁把 `DEF-*` 用作缺陷/偏差编号；缺陷入 `D<NN>` 偏差册，自纠入 `S-<NN>`。

## 7. PASS / FAIL / NOT RUN 总账

| 码 | 项 |
|---|---|
| **PASS** | R31 全量 621；R32 随机序 621；R26 连跑 620；三口径对账；六件 schema SHA 复算；11 处引用点复核；接线核查（6 execute × sideEffect）；FI-18 补 H48④；台账回填；D95/D96 修复复验；零 git 写 |
| **FAIL** | **无**（R27 的 1F、R28/R28d 的 FI-18 红均为定位过程取证，已随 D95/D96 修复转绿，不作遗留 FAIL 登记） |
| **NOT RUN** | ① fresh-clone 后重跑（D97 的真正证伪手段，需一次干净 checkout，本代未授权动 git）② 真库写路径回归（本代无建表/ALTER 授权，`one_ticket_approval_audit` 仍 0 行）③ `ACCESS_ENABLED=true` 部署前置链（D52 遗留）④ 高压力 soak（并发 4030 持续打满）⑤ `.gitattributes` 补 D51/D52/D53 夹具条目（A-28，待授权） |

## 8. 待用户拍板（Agent 不代决）

- **A-28 是否升为本代即办**：建议即办（D97 已实证后果），但改 `.gitattributes` 属配置迁移，按 L1 需显式授权。
- **DoD-11 零越界口径追认**：本轮改了 `src\main` 一个文件（`ToolConcurrencyGate.java`）。若你认为 D53 的 DoD 应严格「零 main 改动」，可要求回退并以「测试侧自足化」替代（做法：FI-06 自建独立闸，不再依赖共享闸的 `peakInFlight`）——但那会让 H48/KP43 失去产品侧取证面，我不建议。
- 前代遗留仍未回：Q2/Q3/Q5/Q6/Q7、A-24 显式追认、D84 口径、D52 遗留 4 项。

## 9. 交付与留痕

| 件 | 路径 | 状态 |
|---|---|---|
| 完成度矩阵 | `docs\evidence\D53\r02\D53-r02-completion-matrix.md` | 5,940B / LF |
| 缺陷定档证据 | `docs\evidence\D53\r02\D53-r02-gate-defect-evidence.md` | 5,226B / LF |
| 三口径对账 | `docs\evidence\D53\r02\D53-r02-three-count-reconcile.md` | 2,344B / LF |
| DisplayName 清单（109） | `docs\evidence\D53\r02\D53-r02-displayname-inventory.txt` | 12,437B / LF |
| 日志副本 ×9 | `docs\evidence\D53\r02\mvn-test-R26..R32*.log` | 字节全等（不等数 0） |
| 台账 | `docs\evidence\D53\probe\d53-protocol.json` | 8,758B / LF / JSON 可解析 |
| 本报告 | `docs\evidence\D53\r02\quality-report-R02.md` | — |
| 状态件 | `docs\evidence\D53\iteration_records\D53_state_R02.md` | 另立不覆盖 R01 |
| 三件文档 | `docs\proj_docs\D53\D53-01/02/03` | 追加「R02 增补」段（不重写前代结论） |
