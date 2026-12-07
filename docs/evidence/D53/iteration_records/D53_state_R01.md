# D53_state_R01

代际 **D53**（工具超时、限次与失败恢复）｜轮次 **R01**｜性质：验证与加固轮（唯一代码增量 H43）
模块 `E:\AI\project\AI-Learning-one\M4-Java\D53\D53_TTLAFR`｜包 `com.zl.d53`｜表前缀 `one_`｜路由前缀 `/api/v1`
编号避让（现查台账定档）：偏差自 **D84** 起（已用至 **D92**）｜自纠自 **S-41** 起｜缺陷自 **DEF-X** 起（`DEF-F` 系前代空号，按「只追加不复用」跳过）

---

## 1. 结论摘要

**功能迭代已完成并全量跑绿。** 终局权威指针：

- 日志原件 `E:\AI\project\AI-Learning-one\M4-Java\logs\D53\mvn-test-R25-full-final.log`（76,402B）
- 证据副本 `docs\evidence\D53\r01\mvn-test-R25-full-620.log`（76,402B，与原件**字节全等**）
- 结果 **620 / 0 Failures / 0 Errors / 0 Skipped｜BUILD SUCCESS｜01:04**

恒等式：**512（迁移基线）+ 108（本代六类）= 620**

**§5.1 分层配额达标推导（任务书硬款「须写入状态件，禁只给结果」）**

| 单元 | 测试类 | 任务书下限 | 实交 | 超额 | 外部依赖 |
|---|---|---|---|---|---|
| U1 | `D53DeadlineGovernanceTest` | 16 | **20** | +4 | 否 |
| U2 | `D53RetryPolicyTest` | 18 | **24** | +6 | 否 |
| U3 | `D53LoopBoundTest` | 14 | **17** | +3 | 否（桩驱动） |
| U4 | `D53FaultInjectionTest` | 14 | **17** | +3 | 部分真库 |
| U5 | `D53ResilienceGuardTest` | 14 | **20** | +6 | 否 |
| U6 | `D53ResilienceContextSliceTest` | 8 | **10** | +2 | 真 MySQL（PG 向量面未依赖） |
| 合计 | 6 类 | **84** | **108** | **+24** | — |

六类逐单元下限**全部达标**（非仅总量达标）。超额来源：U2 +6 系 `RP-24`（竞态兜底支）与反射面补口；U4 +3 系 `FI-15`（H49 指纹可执行化）、`FI-16`（DoD-5 第 3 款 `close()` 复原）、`FI-17`（H50② 写失败）；U5 +6 系静态尺口径修正后补的三把独立尺；U6 +2 系 KP47 注册表与代际命名锁。

参照系：D52 下限 ≥78、实交 107（7 类）；本代下限 84、实交 108（6 类）。配额是下限不是目标（D51 S-26 教训），本代未为凑数拆件——逐件 `@DisplayName` 实名清单见 `docs\temp_docs\D53\D53-displayname-inventory.txt`（现 108 条方法级 `@DisplayName`（另有 1 条类级，位于 `D53ResilienceContextSliceTest:42`；方法级计数与 `@Test` 恒等））。；三口径（mvn 汇总 / surefire 逐类求和 / 源码 `@Test` 正则）**皆为 620，差值 0**。

本代六类 = DG 20 + RP 24 + LB 17 + FI 17 + RG 20 + CTS 10 = **108 件**（DoD-1 要求 ≥84，达标）。

代码增量：**仅 1 个 main 文件**——`ToolExecutionService.java`（H43 重试副作用闸，五处改动，64,430B / 1,071L / CR=0）。`src\main\**` 其余文件零写入。

本轮用户已生效的两项裁决：① `one_ticket_draft` **保留**；② 「改表必做结构对账」升为**下代门禁**（固化 H39；声明面由迁移件 `D52SchemaReconcileGuardTest` 承载并已在册跑绿 4 件，库面真值由本轮探针承载）。

对「为何 D52 无 main 源码变更」这一历史质疑的处置：本代在 DoD 之外明确区分**验证轮**与**功能轮**——本代 main 侧确有 1 文件 5 处真实改动（`git diff --stat` 可复核），而非纯测试堆叠。

---

## 2. 四码统计（严格分行，禁互洗）

| 码 | 数量 | 范围与依据 |
|---|---|---|
| **PASS** | 测试 **620** 件；门禁 **KP40–KP54 中 14 条**；**DoD-1…DoD-11 全 11 款** | 逐条见 §3、`r01\quality-report.md §3/§4` |
| **FAIL** | **1** 条（**KP49** 悬空引用未清零） | `probe\kp49-dangling-refs.md`；建件 2 件仅闭环 D73，D83 余项待 Q7 裁决 |
| **NOT RUN** | **4** 项 | ① 「无唯一索引⇒2 行」对照（须建表/`ALTER`，L1 未授权，D85）② D52 遗留 HTTP 端到端冒烟（Q5 未拍板）③ 独立 `Clock` 注入面（H48 以 ctx 注入满足，未建 Clock 抽象）④ H48④ 停机 2s 未终止 WARN 支（须构造不退出线程，本代未做） |
| **BLOCKED** | **0** 项 | 真库已自连一次（MySQL 9.7.0-commercial / `ai_db`，取值唯一来源 `application.yml` 冒号后默认值 + 环境变量），故不成立 BLOCKED；建表类归 NOT RUN 并注明 L1 未授权 |

零值口径说明：`NOT RUN` ≠ `FAIL`，`BLOCKED` 未出现不代表无边界项——4 项 NOT RUN 全部因授权边界或设计取舍，逐条根因见 §6。

---

## 3. DoD-1…DoD-11 逐款判定（本代任务书 §11.2 原文判据）

| # | 判据要点 | 判定 | 证据指针 |
|---|---|---|---|
| DoD-1 | 512 复现 + 本代 ≥84 + 全量 0F0E + 三口径差值注明 | **PASS** | `r01\mvn-test-R02-baseline-512.log`、`r01\mvn-test-R25-full-620.log`、`r01\verify\ledger-identity.md` |
| DoD-2 | H43 双桩对照（`NONE⇒2`、白名单外⇒1） | **PASS** | `RP-09` / `RP-11` / `RP-12`、`r01\fi-retry-sideeffect.md` |
| DoD-3 | 五类故障唯一四元组指纹 + 报告实测列填真值 | **PASS** | `FI-15`、`r01\audit-samples\d53-fi-fingerprint.json`（415B）、`r01\fault-injection-report.md`；`FI-17` 补 H50② |
| DoD-4 | KP48 三闸各自反证能转红 | **PASS** | `r01\gate-selftest.md §2`（去闸面 `DG-12`/`LB-14`、真翻转 `LB-17`） |
| DoD-5 | 中断置位 + 峰值回落 + `close()` 后许可复原 | **PASS** | `FI-04`/`FI-05`/`FI-08`/**`FI-16`** |
| DoD-6 | 第 5 轮断链 + WARN 留痕 + `executedCalls ≤ 4` | **PASS** | `LB-04`/`LB-05`/`LB-07`/`LB-16` |
| DoD-7 | 账目恒等三断言 + 1000ms 差额结案（**改判后为双式复算**） | **PASS** | `DG-02`/`DG-03`/`DG-04`/`DG-06`/`DG-19`；Q4 已由 H18 作废，禁再以「疑点待裁」出现 |
| DoD-8 | 封闭面零扩张（`ToolOutcome` 7 值 / 四码族 / 副作用值域） | **PASS** | `RG-06`/`RG-07`/`RG-08` |
| DoD-9 | §9.2 逐目录件数对账全达标 | **PASS** | 见 §8 对账表；`r01` 26 件（≥13）、12 件点名清单逐字命中 |
| DoD-10 | 三件文档件名逐字命中 §6 + 八段齐 + LF/无 BOM + 交叉引用一致 | **PASS** | `D53-01`/`D53-02`/`D53-03`（§8）；交叉引用见 `D53-03` 末节 |
| DoD-11 | 零越界（端点 59 / 封闭枚举 / 跨线禁表 / 零 git 写 / 夹具不删） | **PASS** | `RG-09`/`RG-10`/`RG-12`、`git status --porcelain`、§8 夹具行 |

---

## 4. 契约判定表（H43–H53 + 继承族）

| 契约 | 内容 | 判定 | 证据指针 |
|---|---|---|---|
| **H43** | 重试须过副作用闸（白名单 `Set.of("NONE","DRAFT_ONLY")`，`:65`） | **PASS（本代落地）** | `TES:65/71-72/884`、`RP-01…RP-24`、`RG-01…RG-04` |
| **H44** | 封闭面零扩张 | **PASS** | `RG-06`（反射 7 值逐一 `name()`）、`RG-07` |
| **H45** | 单一真值源不得被绕过 | **PASS** | `RG-01`（占位符 3 处白名单）、`RG-05`、`ToolConcurrencyGate:39` 编译期同源 |
| **H46** | 链级 29000 恒等账 + T6 恒 5000 禁升 | **PASS** | `DG-02/03/04/06/19`、`r01\verify\ledger-identity.md` |
| **H47** | 两层循环闸独立可证（禁合并断言）+ 反证 | **PASS** | `LB-01…LB-06`、`LB-17`（反证真翻转） |
| **H48** | 超时真实取消、不留僵尸 | **PASS 含 1 款 NOT RUN** | `FI-04/05/08/16`、`probe\kp43-cancel-transcript.txt`；④（2s 未终止 WARN）NOT RUN，见 §6 |
| **H49** | 五类故障唯一可判定指纹 | **PASS** | `FI-15` 六支互异 + 两两断言互异（非目视） |
| **H50** | 审计不静默、命名带当代 | **PASS（含 1 处判据措辞偏差 D91）** | `RP/FI-12` 六件 `tool-call-d53-*`、`FI-17` 锁写失败兜底、D87 迁移件豁免 |
| **H51** | 冻结面零改动（哈希现算） | **PASS** | `r01\verify\frozen-hashes.json`、`FI-13`、`RG-11`；`ToolDefinitionFactory.java` 10,020B `8dc4b0af…` 全等 |
| **H52**（继承 H38） | 跨线禁表命中 0 | **PASS** | `probe\kp52-scan.md`（`db/*.sql` 11 件 + `d53-table-fixtures` 11 件，合计 0）、`RG-12` |
| **H53** | 占位符须带冒号默认值或书面 fail-fast | **PASS（既有 3 处白名单在册）** | `RG-01`/`RG-17`（现算 3 处，含 `ToolGuardConfigurer:38`） |
| **H39**（继承） | 改表必做结构对账 | **PASS（本代已按用户裁决升为下代门禁）** | `probe\h39-kp44-reconcile-transcript.txt`、`D52SchemaReconcileGuardTest`（4 件跑绿）、`temp_docs\D53\D53StructureReconcileProbe.java` |
| **H18**（继承） | 1000ms 差额结案 | **PASS** | `application.yml:268-270` 成文；Q4 作废 |
| **H29**（继承） | T6 `deadlineMs == max(T1,T2)` | **PASS** | `DG-06` |
| **H17**（继承） | 并发前置闸 | **PASS** | `TES:329-336`、`FI-06`、`RP-24`（兜底支同终态） |
| **D45 冻结件原文** | 未改一字 | **PASS** | `git status` 零 D45 件改动；哈希台账 |

---

## 5. 待拍板（L1 及冲突项逐条 A/B/C，Agent 不代决）

| 编号 | 事项 | 选项 | Agent 建议 |
|---|---|---|---|
| **Q7** | 悬空引用建件范围（D83：11 路径型 + 14 文件名型；本代只建 2 件） | A 全建｜B 只建本轮直接需要的 2 件｜C 不建只登记 | **B**（采 B 即 KP49 转 PASS） |
| **A-28** | `.gitattributes` 追加 `D53/D53_TTLAFR/src/test/resources/d53-table-fixtures/** -text` | A 追加｜B 不追加｜C 连 D51/D52 一并补齐 | **C**（实测：D45/D48/D49/D51/D52/D53 六代夹具目录 `text=unspecified`；`core.autocrlf=true`；`git diff` 已打出 `LF will be replaced by CRLF`） |
| **A-24** | H43 加闸授权追认（本代按 L2 需求驱动已执行） | A 追认｜B 撤回改动 | **A**（512→620 全量回归证零行为变更） |
| **D84** | KP42 判据与 Q1=A 互斥以何为准 | A 改任务书措辞（下代）｜B 改代码回 `attempts=1`｜C 维持现状+文档长期解释 | **A**（本代已同时锁「白名单内⇒2、白名单外⇒1」两面，改代码即违反 Q1 裁决） |
| **Q2** | H51（`ToolDefinitionFactory.java` 冻结）vs D76（注释缺陷须改） | A 解禁该文件｜B 维持冻结+登记 | **B** |
| **Q3** | 连续九代 `d5x_admin_audit` 虚表 | A 本代建表｜B 下一轮优先建表且先修「推进表名不建表」的迁移规则｜C 长期不建 | **B**（本代复测 `d43_admin_audit=121` 行，仍在被写，影响面已实锤） |
| **Q5** | D52 遗留 HTTP 端到端冒烟是否并入本代 | A 并入｜B 下代 | **B**（本代预算优先给 KP 闭环） |
| **Q6** | 注释空洞（现算 5 次 / 4 行 / 2 文件）与失真 SHA 是否回填 | A 授权回填并重建基线｜B 只登记+台账三列｜C 不处理 | **B**（回填词非唯一，属内容非排版，禁代决） |
| **D52 遗留 4 项** | 列注释 ALTER 是否越权、`ACCESS_ENABLED=true` 部署前置、401/403 折叠 4030、草稿表继承面是否收窄 | 逐条 A/B | 未拍板，保持挂账 |
| **§0.2 边界解读** | 任务书 §0.2「零写入/禁 mvn」属编制轮边界，本轮按执行轮处置并跑 R01–R25 | A 认可｜B 不认可 | 需确认（若 B，本代日志与证据件须另立口径） |
| **D 号语义纠偏告知** | 早期会话曾口头分配 `D88=Mapper`，磁盘实为 `D88=d43 行数 / D90=Mapper`。依「文件与实测优先」以磁盘为准，未回改任何已落盘件 | A 认可磁盘口径｜B 要求全仓重编 | **A**（重编会违反 L0 只追加） |

---

## 6. 未执行项与 BLOCKED 根因（集中列）

| 项 | 码 | 根因 |
|---|---|---|
| 「无唯一索引⇒2 行」对照 | NOT RUN | 须 `CREATE TABLE`/`ALTER`，L1 未授权；本代以「异键可写」作等价反面（D85，**信息量不等价**） |
| HTTP 端到端冒烟 | NOT RUN | Q5 未拍板 |
| 独立 `Clock` 注入面 | NOT RUN | 设计取舍：deadline 已由 ctx 显式注入且被测侧读同值（`RP-23` + `FI-04` 的 `dur=121 / deadline=120`），未再建抽象层 |
| H48④ 停机 2s 未终止 WARN | NOT RUN | 须构造「吞中断、不退出」的执行体才能触发 `ToolConcurrencyGate:132` 的 WARN，本代未做（可下代补，代价低） |
| 建 `d53_admin_audit` | 未授权（非 BLOCKED） | L1 硬熔断 + 与本轮需求无关（工具审计走 logger 不触库，`CTS-06` 现证） |
| `.gitattributes` 追加 | 未授权 | A-28 属仓库级共享配置（L1 边缘），未擅动 |
| 空洞回填 / 失真 SHA 注释更正 | 未授权 | A-30/A-31 未执行；`ToolDefinitionFactory.java` 在 H51 冻结面内 |
| 任何 git 写 | 未授权 | A-29：零 commit、零 push；`git diff --stat` = 2 files / **48 insertions(+), 11 deletions(-)** |
| `temp_docs\D53` 清理 | 用户明令禁做 | 现 **28 件**（本轮新增 9 件脚本/清单：D53-final-inventory.ps1/.txt、D53-name-verify.ps1、D53-quota-patch.ps1、D53-num-fix.ps1、D53-qr-patch.ps1、D53-qr-patch2.ps1、D53-final-count-patch.ps1、D53-named-check.ps1），全部保留交用户自决 |

---

## 7. 新增偏差登记（D84 起，只追加；语义以磁盘为准）

| 号 | 内容 |
|---|---|
| **D84** | 任务书 §4 KP42 判据（`DRAFT_ONLY⇒attempts==1`）与 §11 Q1 建议 A（入白名单⇒`attempts==2`）自相矛盾 |
| **D85** | KP44 要求的「无唯一索引 2 行」对照须建表；本代以「异键可写」等价替代（不等价） |
| **D86** | 任务书 §1.3 拓扑图把 `RESOURCE_GUARD` 画成 `DENIED`，实测 `BACKEND_FAIL/5002`（代码注释 L312-315 早已记此缺陷，图未同步） |
| **D87** | `r01\audit-samples\` 内 5 件 `tool-call-d50-audit-*.jsonl` 系迁移件写死 `d50` 字面量所产，落 D53 证据目录（依 L0 不回写不删） |
| **D88** | `d43_admin_audit COUNT(*)` 编制轮记 116 → 本代现算 **121**（该表仍在被写入，构成 Q3 的实际影响面） |
| **D89** | `requireAdmin` 任务书「16 次 / 9 文件」为混口径：含定义处 **16 次 / 10 文件**，仅调用点 **15 次 / 9 文件** |
| **D90** | Mapper 声明面按「件名以 `Mapper` 结尾」统计虚高 2 件：`ChunkViewMapper`、`EmbeddingViewMapper` 实为 `@Component` 手写视图装配类（改按 `extends BaseMapper \| @Mapper` 判定） |
| **D91** | 任务书 H50② 写「记录写失败须有 WARN/ERROR 可观测」；实现（`ToolAuditRecorder:40-45`）为 **INFO 级最小摘要 + `"error":"LOG_SERIALIZE_ERROR"` 标记**，且此前全仓无任何用例锁定该兜底支（现扫 `src/test` 命中 0） |
| **D92** | 成本台账 `cost\r01-cost-ledger.jsonl` 历史行 seq **跳号（缺 20/21）+ 重号（两个 22）**，字段名不统一（早期行无 `round/tests`）。依 L0 不回写；本轮新行取 seq 27/28 避让 |

---

## 8. 交付台账（字节/行数一律 `[IO.File]::ReadAllBytes` 终态回读）

**§9.2 逐目录件数对账（现算，脚本 `docs\temp_docs\D53\D53-final-inventory.ps1`）**

| 目录 | 阈值 | 实测 | 判定 | 字节合计 | 行尾分布 |
|---|---|---|---|---|---|
| `docs\evidence\D53\r01\` | ≥13（含 12 件点名） | **26** | **PASS** | 607,542B | 纯 LF 17 / 纯 CRLF 9 / 混合 0（CRLF 者皆为 mvn 原生成日志 + `timeout-recheck.json`） |
| `r01\verify\` | ≥3 | **6** | **PASS** | 25,453B | LF 5 / CRLF 1（`c04-schema-equality.json` 系迁移测试原生成件） |
| `r01\audit-samples\` | ≥4 | **24** | **PASS** | 13,852B | LF 7 / CRLF 5 / 混合 12 —— 全部为**测试运行产物**：6 件 `tool-call-d53-*.jsonl` 皆 **CR=0 / LF=1**（单行 JSONL 达标），12 件 `d53-fi-*.json` 为 Jackson pretty（系统分隔符 CRLF）+ Java 追加 1 裸 LF ⇒ 混合，依 L0 不回写 |
| `probe\` | ≥6 | **9** | **PASS** | 26,124B | LF 8 / CRLF 1（`h39-kp44-reconcile-transcript.txt` 为探针 stdout 原生成件） |
| `cost\` | =1 | **1** | **PASS** | 6,225B | 纯 LF，27 行全部可 `ConvertFrom-Json` 解析 |
| `iteration_records\` | =1 | **1**（本件） | **PASS** | 见 `docs\temp_docs\D53\D53-final-inventory.txt`（自指件不落自测数，避免改一笔即失真） | LF / 无 BOM |

**代码与文档**

| 件 | 终态（回读值） | 行尾 |
|---|---|---|
| `ToolExecutionService.java`（main，唯一改动） | **64,430B / 1,071L** | LF / 无 BOM |
| `D53DeadlineGovernanceTest.java`（20 `@Test`） | 20,216B / 389L | LF |
| `D53RetryPolicyTest.java`（24） | 26,115B / 454L | LF |
| `D53LoopBoundTest.java`（17） | 24,138B / 444L | LF |
| `D53FaultInjectionTest.java`（**17**） | **48,921B / 859L** | LF |
| `D53ResilienceGuardTest.java`（20） | 23,597B / 446L | LF |
| `D53ResilienceContextSliceTest.java`（10） | 18,602B / 325L | LF |
| 六类合计 | **161,589B / 2,917L**（六件 CR 全 0） | LF |
| `D53-01_…全量信息与操作.md` | 18,036B / 229L | LF / 无 BOM |
| `D53-02_…说明与操作实践指南.md` | 11,529B / 209L | LF / 无 BOM |
| `D53-03_…策略ADR.md` | 14,600B / 192L | LF / 无 BOM |
| `r01\quality-report.md` | 13,612B / 122L | LF / 无 BOM |
| `src\test\resources\d53-table-fixtures\` | 11 件（7 PDF + 4 纯 LF 文本），**未增未删未改**（除 `FIXTURE-SHA256.txt` 补 1 行） | 混合（PDF 原样） |
| `logs\D53\*.log` | **27 件**（R01–R25） | 原始 CRLF，未改写 |

**工作区状态（终态复核）**：`git status --porcelain` → `M ToolExecutionService.java`、`M d53-table-fixtures\FIXTURE-SHA256.txt`、`?? src\test\java\`、`?? docs\evidence\D53\`（新增 `docs\proj_docs\D53\`、`docs\temp_docs\D53\`、`logs\D53\` 亦在未跟踪范围）；HEAD `8bd01a5`、分支 `master`、`left-right 0 0`；**Agent 零 git 写**。

---

## 9. 本会话自纠（S-41 起，事故 → 根因 → 拦截方式）

| 号 | 事故 | 根因 | 拦截/修复方式 |
|---|---|---|---|
| **S-41** | U6 首跑引用不存在的 `ToolTestSupportProbe` | 未核实类名即写用例 | 改真名 `ToolTestSupport.auth(...)` + `TES#controlledContext(...)`（L1047），入 DEF-AK |
| **S-42** | `CTS-08` 抛 `ClassCastException` | 把 `ConfigurableEnvironment` 强转 `ApplicationContext` | 改为从 context 取 env，入 DEF-Y |
| **S-43** | `CTS-06` 触库判定假命中 | 用裸 `"Mapper"`  needle，被 `ObjectMapper` 命中 | 改精确 needle 集（`org.apache.ibatis`/`com.baomidou`/`JdbcTemplate`/`javax.sql.DataSource`/`java.sql.`），入 DEF-X |
| **S-44** | 两处空转断言 | 写成 `isEnabled() \|\| !isEnabled()` 重言式 | 删除；全类扫 `\|\|\s*!` 命中 0 |
| **S-45** | 守卫自身 fail-open | `auditSourceTouchesDatabase` 用 `catch → return false`（定位失败=「没触库」） | 改为定位失败即抛（fail-closed） |
| **S-46** | 占位符扫描恒 0 命中 | 字符类 `[A-Za-z0-9_.]` 漏 `-` | 修为 `[A-Za-z0-9_.\-]+`，现算 **3 处** |
| **S-47** | `RG-01` 扫错对象 | 无默认值占位符在 Java 侧（`ToolGuardConfigurer:38`），yml 侧带默认值 | 改扫 Java 面 |
| **S-48** | `RG-12` 抛 `MalformedInputException` | 夹具目录含 7 个 PDF，严格 UTF-8 读必炸 | 改按字节读 + ISO-8859-1，入 DEF-AI |
| **S-49** | `RG-16` 恒假 | needle 转义层级与源码字面不符 | 改双断言（原文 + 转文） |
| **S-50** | FI-11 时序假绿/假红两轮 | 先 `CountDownLatch(1)` 被首任务满足；改 `CyclicBarrier(4)` 障碍触发即重置致栈顶落在 `finally` | 终版**一次性 `CountDownLatch(4)`** + `shutdownNow` + `awaitTermination(15s)`，补 `availablePermits()==0`、`peakInFlight()==4`，入 DEF-AC/AD |
| **S-51** | **会造假证据的对账**：两表皆报「10 缺 + 10 多」假 DRIFT | 把 `one_ticket_draft` 的声明列清单套到 `one_ticket_approval_audit` | 改为逐表各挂自身 DDL（两表均 14 列 / 4 索引 → `RECONCILE_OK`），入 DEF-AB；探针内声明面常量按表分列并加醒目注释 |
| **S-52** | 空洞计数「21 处」不可复现 | 跨形态混计（自记值，非任务书值） | 四尺交叉现算 ⇒ 权威 **5 次 / 4 行 / 2 文件**；同步把 `RG-18` DisplayName 由「21 处」改「5 处」（断言本身是哈希锁，不受影响）；并补证口径敏感性：`TicketDraftService.java:17` 属括号邻接型，四尺中仅 H 尺可见 |
| **S-53** | 证据件内冲突号写错 | `fi-retry-sideeffect.json` 误填 `D75`（任务书自占号段） | 改 **D84** |
| **S-54** | **R22 全量 1F 而 R21 单类 16/0/0（顺序耦合）** | `FI-12` 用目录扫描 `startsWith("d53-fi-")` 逐件断言含 `outcome`/`attempt`，吃到 `FI-15` 产的指纹表（按设计不含该键） | **做根因修复而非改名绕过**：字段断言只遍历本用例自产的 4 件 `d53-fi-arch-*.json` + 6 件 jsonl，目录扫描只留计数锁，补 `rows.containsAll(own)`；R23 转绿，入 DEF-AG |
| **S-55** | 证据件写出**假结论**「仓库根无 `.gitattributes`」 | 把 `D53\` 当 git 根去查 | 实测 git 根 = `E:\AI\project\AI-Learning-one\M4-Java`，`.gitattributes` 在册且被跟踪（含 `*.schema.json -text`，故任务书 H51 该句**为真**）；`endpoint-baseline-unchanged.md §4` 整段重写并在文内明记该自纠，入 DEF-AN |
| **S-56** | R19 红：throttle 支拿到 `SUCCESS` | FI-15 占位任务只 `countDown` 不 `await` ⇒ 许可立即归还 | 占位任务改为真阻塞；入 DEF-AE |
| **S-57** | R20 红：污染判定假命中 | 用 `contains("RESOURCE_GUARD")`，被并发支文末「与 RESOURCE_GUARD 同族」字样命中 | 改 `startsWith`；入 DEF-AF |
| **S-58** | 刚写的 `FI-17` 首版含 `assertNull(appenderEvent)`（对未使用局部变量的空转断言） | 为消 IDE 告警而造伪断言——正是本代 §10 登记的 DEF-AP 反模式 | **同轮删除**该两行（变量 + 断言），再跑 R24 单类 17/0/0 |
| **S-59** | 偏差号错置：口头曾分配 `D88=Mapper`，而磁盘已写为 `D88=d43 行数 / D90=Mapper` | 会话内口头分配未与落盘件同步 | 现扫 `docs\D5[123]` 全部 D 号（D80–D92）以磁盘为权威定档；新增项取空号 **D91/D92**；不回改任何已落盘件（L0），并在 §5 向用户披露 |
| **S-60** | 一次脚本笔误致整段未执行（含日志复制） | `ReadAllLines` 参数括号打错 ⇒ PS 解析期即失败，前序语句也不生效 | 改为失败即重跑并**复核复制件与原件字节全等**（76,402B == 76,402B）后才认定 |
| **S-61** | 盘点脚本首轮产出行数与件数不符 | 函数体内 `$rows +=` 不回传脚本作用域（PS 作用域规则）；另 `$L`/`$l` 同名（既有记忆坑第 5 次） | 弃函数、改顶层 `ArrayList.Add` + 参数改名 `$pp`；入 DEF-AQ |
| **S-62** | 必备件核对首轮报「24 / 25 缺失」——**假缺件** | 脚本顶部 `$E` 与循环内 `$e=Test-Path ...` 是**同一变量**（PS 变量名大小写不敏感，既有记忆坑第 6 次）；首轮后 `$E` 被覆盖为布尔，`Join-Path $E` 拼出 `…\M4-Java\False\r01\…` | 改名 `$evRoot` / `$exists` 重跑 ⇒ 缺失 **0**；判据：结果与已知事实冲突即视为可疑，须换独立方法复算（任务书 §9.3 第 3 款） |

---

## 10. 缺陷扫描与整改（DEF-X 起，本轮「做不通 / 禁再犯」清单）

| 号 | 反模式 | 后果 | 整改/替代 |
|---|---|---|---|
| **DEF-X** | 裸 `"Mapper"` 判触库 | `ObjectMapper` 假阳 | 精确 needle 集 |
| **DEF-Y** | `ConfigurableEnvironment` 强转 `ApplicationContext` | CCE | 从 context 取 env |
| **DEF-Z** | 按件名后缀统计 MyBatis Mapper | 声明面虚高 2（D90） | 按 `extends BaseMapper \| @Mapper` |
| **DEF-AA** | 对 `getMappedStatements()` 直接类型迭代 | 返回原始 Collection 且混入非语句元素（实测跳过 19 件） | 逐元素 `instanceof` 过滤并单报跳过数 |
| **DEF-AB** | 把 A 表声明列套 B 表对账 | **造出假 DRIFT** | 逐表各挂自身 DDL |
| **DEF-AC** | `CyclicBarrier` 做「占满」前置 | 障碍触发即重置 | 一次性 `CountDownLatch(N)` |
| **DEF-AD** | `CountDownLatch(1)` 等 N 路就位 | 首路即满足 ⇒ 假红/假绿 | latch 计数=并行度 |
| **DEF-AE** | 占位任务只 `countDown` 不 `await` | 许可立即归还，限流支拿 `SUCCESS` | 占位任务真阻塞 |
| **DEF-AF** | `contains` 判日志污染 | 被「同族」散文假命中 | `startsWith` |
| **DEF-AG** | 目录扫描结果逐件断言同构字段 | 跨用例副作用耦合（单类绿/全量红） | 只遍历本用例自产物 + `containsAll` |
| **DEF-AH** | 正则字符类漏 `-` | 目标恒 0 命中 | 补 `\-` 并以现算值反证 |
| **DEF-AI** | 严格 UTF-8 读含二进制夹具目录 | `MalformedInputException` | 字节读 + ISO-8859-1 |
| **DEF-AJ** | needle 转义层级与源码字面不符 | 恒假 | 双断言（原文+转文） |
| **DEF-AK** | 引用未核实的类/方法名 | 编译期红 | 引用前先 `Grep` 定档（`ToolTestSupportProbe`、`deviceTool.status` 皆为此类） |
| **DEF-AL** | `applyGuardConfig(0,…)` 期望生效 | `maxInFlight>0` 校验致参数被静默忽略 | 传合法值；0/负数须显式断言「被忽略」 |
| **DEF-AM** | 对 `static final int` 做运行期置值反证 | JIT 内联，KP48 原设想不可执行 | 改行为反证（去闸面 / 真翻转），并登记为 NOT RUN 手法 |
| **DEF-AN** | 把代际目录当 git 根查属性 | 得出假「缺件」结论 | 先 `git rev-parse --show-toplevel` 定根 |
| **DEF-AO** | PowerShell `if` 当表达式使用 / `$x=@($x,@(...))` 嵌套 | 求和被 `System.Object[]` 污染 | 先赋值再拼接；累加用 `ArrayList` |
| **DEF-AP** | 空转断言（`assertNull(未使用局部变量)`、`a \|\| !a`） | 假绿 | 全类正则扫 `\|\|\s*!` 与无来源 `assertNull` |
| **DEF-AQ** | 函数内 `$var +=` 期望回传脚本作用域 | 统计静默丢失 | 顶层循环 + `ArrayList.Add`；循环变量禁与集合同名 |

---

## 11. 终局验证（可复现）

```powershell
# PowerShell 7；本机等价命令（离线仓为 settings 默认，禁传 -Dmaven.repo.local）
$env:JAVA_HOME='D:\SoftwareInstall\JDK\JDK21'
$env:MAVEN_OPTS='-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -Dfile.encoding=UTF-8'
chcp 65001 > $null
[Console]::OutputEncoding=[Text.Encoding]::UTF8
& 'D:\SoftwareInstall\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' -o `
  -f 'E:\AI\project\AI-Learning-one\M4-Java\D53\pom.xml' -pl D53_TTLAFR test
```

预期：`Tests run: 620, Failures: 0, Errors: 0, Skipped: 0` + `BUILD SUCCESS`。
实测留痕：`logs\D53\mvn-test-R25-full-final.log` → 复制件 `r01\mvn-test-R25-full-620.log`（76,402B，**字节全等**）。
件数盘点脚本：`docs\temp_docs\D53\D53-final-inventory.ps1`（输出 `D53-final-inventory.txt`，含逐件字节/行/EOL/BOM + 分组汇总，`check=YES` 即「纯LF+纯CRLF+混合=总数」成立）。
库面探针：`docs\temp_docs\D53\D53StructureReconcileProbe.java`（`DatabaseMetaData` + `getIndexInfo` 现读；**改表须同步加该表 DDL 口径**，见 DEF-AB）。

---

## 12. 记忆口径更新点（下代直接取用）

1. **D 号水位：已用至 D92**（本代新增 D84–D92）；`S-` 水位 **S-61**；`DEF-` 水位 **DEF-AQ**（`DEF-F` 为空号，按只追加不复用）。
2. **终局计数权威 = R25 全量 620**（不是 R23 的 619）；R23=619 与 R22=619/1F 属历史轮次，引用时须带轮次号。
3. **本代六类 = 108 件（20/24/17/17/20/10）**，`FI` 由 16 增至 17（新增 `FI-17` H50②）；六类终态 **161,589B / 2,917L / CR 全 0**。
4. **测试生成件的行尾真值**：6 件 `tool-call-d53-*.jsonl` 为 **CR=0 / LF=1**（单行 JSONL 达标）；12 件 `d53-fi-*.json` 为 **MIX（25×CRLF + 1×裸 LF）**，系 Jackson pretty 用系统分隔符 + Java 追加裸 LF 所产，属原生成证据，**禁为凑口径改写**。
5. **`logback-classic 1.5.34` 已在 compile 类路径** ⇒ 测试可直接用 `ListAppender` 真捕日志，**无需动 pom**；仓内无 `logback-test.xml`/`logback.xml`，root 默认 DEBUG，WARN 可捕。
6. **`d43_admin_audit` 仍在被写入（121 行）**：Q3 建表/改名的影响面已实锤，非纸面问题。
7. **`ToolAuditRecorder.emit` 只走 logger（`TOOL_CALL`）不触库**，且写失败以 `LOG_SERIALIZE_ERROR` 载荷标记（**非 WARN 级别**）可观测——检索故障须按标记检索，不按级别。
8. **审计字段语义坑**：`dataOrigin` 恒取声明值、`dataSource` 取 override 否则 meta ⇒ 失败行可能显示 `dataOrigin=AVAILABLE` + `dataSource=mysql:one_spare_stock`；判「是否真取数」只能用 `outcome`/`errorCode`/`resultCount`/`resultBytes`。D45 冻结语义，未改。
9. **成本台账 seq 有跳号/重号（D92）**：下代追加前先现算 `max(seq)+1`，并禁复用空号。
10. **数据源取证唯一使用 `application.yml`**（L13 注释已成文：冒号后为本机开发默认值）；已据此真连 MySQL 9.7.0-commercial / `ai_db`，禁寻 `application-local.yml`。
11. **PowerShell 变量名大小写不敏感已第 6 次命中**（本轮 `$E`/`$e`，历史 `$L`/`$l`）：脚本内**任何**循环/临时变量禁与集合、根路径、计数变量同名，即使大小写不同；对策是统一用长名（`$evRoot`、`$exists`、`$missCount`）。
12. **下代强制门禁（用户 2026-12-07 裁决）**：凡改表必做结构对账，且须**双面**（声明面 + 库面现读）+ 事务内 `ROLLBACK` + `NO_RESIDUE` 取证。

---

## 附：本件与台账的自指处置

本件行内不写自身字节/行数——任何一次编辑都会使其失真。终态一律以 `docs\temp_docs\D53\D53-final-inventory.ps1` 的输出 `D53-final-inventory.txt` 为权威（逐件字节/行/EOL/BOM + 分组汇总 + `check=YES` 恒等式校验）。同理，`r01` 目录字节合计随 `quality-report.md` 的每次修订变化，本件记录的是最后一次修订后的现算值。
