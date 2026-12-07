# D53 质量报告（R01）

代际 **D53**　轮次 **R01**　终局验证 **`mvn-test-R25-full-620.log`：620 / 0 Failures / 0 Errors / 0 Skipped，BUILD SUCCESS，01:04**
统计口径一律现算；四码严格区分 **PASS / FAIL / NOT RUN / BLOCKED**，`NOT RUN` 一律不描述为通过。

---

## 1. 四码统计（分行，附计数口径）

| 码 | 件数 | 明细 |
|---|---|---|
| **PASS** | 测试 **620** 件（mvn 汇总口径；surefire 逐类求和 620；源码 `@Test` 正则 620，三口径差值 **0**）；门禁 **KP40–KP54 中 14 条**；**DoD-1…DoD-11 中 10 款** | 见 §3、§4 |
| **FAIL** | **1** 条（KP49 悬空引用未清零） | 原判据要求「命中不存在者须清零或建件」，本代仅建 2 件（`d53-protocol.json`、`t5-schema-drift.md`），D83 登记的 11 路径型 + 14 文件名型剩余项未清；待 Q7 裁决（建议 B 即转 PASS） |
| **NOT RUN** | **4** 项 | ① 「无唯一索引时同键落 2 行」对照（须建表/`ALTER`，L1 未授权，登记 D85）② D52 遗留 HTTP 端到端冒烟（`ACCESS_ENABLED=true` 真起容器 + curl 全链，Q5 未拍板）③ 独立 `Clock` 注入面（本轮以「deadline 由 ctx 显式注入且被测侧读同值」满足 H48，未建 Clock 抽象）④ `.gitattributes` 追加 D53 夹具目录条目（A-28，L1 边缘未擅动） |
| **BLOCKED** | **0** 项 | 库面未判 BLOCKED——已真连 MySQL 9.7.0-commercial / `ai_db`（唯一取值来源 `application.yml` 冒号后默认值 + 环境变量优先），符合「判 BLOCKED 前必须真连一次」的纪律 |

测试件计数拆分口径：迁移基线 **512** 件（75 个 `src\test\java` 文件中的迁移件，权威复现于 `mvn-test-R02-baseline-512.log`）+ 本代新增 **108** 件（6 类：20/24/17/17/20/10）= **620**；跑测类 **74** 个。

---

## 2. 终局验证与轮次收敛轨迹

| 轮 | 结果 | 意义 |
|---|---|---|
| R01 | `512/1F/0E/1Skipped` | 迁移首跑，1 红为迁移件锚点未换本代代际 |
| **R02** | **`512/0/0/0`（01:17）** | **迁移基线权威值**（KP40 判据） |
| R03 | `512/0/0/0` | H43 落地后回归——证**零行为变更** |
| R10 / R11 | `103/4F/2E` → `103/0F/1E` | 本代新测试首两轮，全部红因是我自己的尺子/引用错（见状态件 §9） |
| R12 | `14/0/0` | U4 单类 |
| R13 | `615/0/0/0` | 首次全量（本代 103 件版本） |
| R14–R16 | U6 `1F1E` → 修 → `10/0/0` | 容器切片三处自错修正 |
| R17 | `24/0/0` | U2 + RP-24（竞态兜底支） |
| R18 | `617/0/0/0`（01:39） | 含 CTS-10 的全量 |
| R19 / R20 | U4 `16/1F` → `16/1F` | FI-15 两处自错：占位任务未真阻塞致 `SUCCESS`；`contains("RESOURCE_GUARD")` 被同族措辞假命中 |
| R21 | `16/0/0` | U4 绿 |
| **R22** | **全量 `619/1F`** | **顺序耦合暴露**：FI-12 目录扫描断言吃到 FI-15 产的指纹表（单类绿、全量红） |
| R23 | `619/0/0/0`，BUILD SUCCESS，01:34 | 上一版终局（本代 107 件版本） |
| R24 | `17/0/0`，4.575 s | FI-17 补 H50②（审计写失败可观测）——单类一次绿 |
| **R25** | **`620/0/0/0`，BUILD SUCCESS，01:04** | **终局权威**（顺序耦合根因修复 + H50② 补口） |

`DoD-1` 双列口径要求已满足：mvn 汇总 620、surefire 逐类求和 620、源码 `@Test` 正则 620，**差值 0**（脚本 `docs\temp_docs\D53\D53-full-regression-R13.ps1` 可直接复用）。

---

## 3. KP40–KP54 判定表（15 条）

| # | 判据要点 | 判定 | 证据 |
|---|---|---|---|
| KP40 | 迁移基线 512 复现 + 三口径双列 | **PASS** | `r01\mvn-test-R02-baseline-512.log`、`r01\verify\ledger-identity.md` |
| KP41 | 离线：`BACKEND_FAIL/5000`、attempts 合 H43 规则、**WARN 含根因类名** | **PASS** | `r01\fi-offline.md`、`FI-15` 用 Logback `ListAppender` 实测到 `工具执行未预期异常 tool=query_spare_stock :: java.lang.IllegalStateException`（恰 1 条） |
| KP42 | 双桩：`NONE⇒2`、`DRAFT_ONLY⇒`（判据原文 1，Q1=A 后为 2）、白名单外新增即翻红 | **PASS（冲突登记 D84）** | `r01\fi-retry-sideeffect.{md,json}`、`RP-02…RP-13/RP-15…RP-18`、`RG-01…RG-04` |
| KP43 | 超时且取消真实生效 + 时钟同源 + 峰值回落 | **PASS（Clock 面见 §5-3）** | `r01\fi-timeout.md`、`probe\kp43-cancel-transcript.txt`、`FI-04/FI-05/FI-08` |
| KP44 | 重复响应：同键 1 行 + 与「无唯一索引 2 行」对照 | **PASS 含替代（D85）；对照项 NOT RUN** | `r01\fi-duplicate-response.{md,json}`、`probe\h39-kp44-reconcile-transcript.txt` |
| KP45 | 限流：`DENIED+denyCode`，禁落 5000 族；**两条拒绝路径各命中一次** | **PASS** | `r01\fi-throttle.md`（①`FI-06` 前置支 ②`RP-24` 兜底支，三要素全等） |
| KP46 | 配置取值限定命名空间（非 prompt-cache 旁键） | **PASS** | `probe\kp46-namespace-scope.md`、`CTS-01…CTS-03` |
| KP47 | 容器层读 MyBatis 注册表，不只扫声明 | **PASS** | `r01\verify\mapper-registry.json`（statements **259** / namespaces **16** / declared **16** / 两面差集全空；另报 `nonMappedStatementEntriesSkipped=19`、`ambiguityEntriesSkipped=0`、`nameOnlyMapperClasses=[ChunkViewMapper, EmbeddingViewMapper]`） |
| KP48 | 三闸各自反证能转红（禁恒真） | **PASS（置值支不可执行，改行为反证）** | `r01\gate-selftest.md`、`LB-02`（把「编译期常量」写成断言作事实根据） |
| KP49 | 悬空引用清零或建件 | **FAIL** | `probe\kp49-dangling-refs.md`、`probe\kp54-token-replace-guard.md §2.2`；建件 2 件已闭环 D73，D83 余项未清，待 Q7 |
| KP50 | 记录件代际命名 `d53`；本代六类内 d50/d51/d52 字面量 0 | **PASS（迁移件豁免登记 D87）** | `probe\kp50-naming-scan.md`、`r01\audit-samples\`（`tool-call-d53-*` 6 件 / 历史 `tool-call-d50-audit-*` 5 件保留原样） |
| KP51 | 冻结面哈希改前改后全等 | **PASS** | `r01\verify\frozen-hashes.json`、`FI-13`、`RG-11` |
| KP52 | 跨线禁表命中 0 + 无默认值占位符仅白名单 3 处 | **PASS** | `probe\kp52-scan.md`（`db/*.sql` 11 件 + `d53-table-fixtures` 11 件，合计 **0**）、`RG-17`（现算 3 处） |
| KP53 | 冻结基线一律现算，台账三列并排 | **PASS** | `r01\t5-schema-drift.md`（T3 `82eac28f…` **EQUAL**、T4 `ab7ae9f3…` **EQUAL**、T5 `FF26FBF2…` 注释值 vs 实测 `9124da30…` **NOT_EQUAL**；D49 交叉件 1,310B/`d78d384d…` 与注释 **EQUAL** ⇒ 反向自证测量无误；双行回退后逐字节全等） |
| KP54 | token 替换副损守卫（替换前后各跑空洞正则） | **PASS** | `probe\kp54-token-replace-guard.md`（权威值 **5 次 / 4 行 / 2 文件**，四尺交叉；先前自记「21 处」明文作废） |

---

## 4. DoD-1…DoD-11 逐款判定

| # | 判据 | 判定 | 依据 |
|---|---|---|---|
| DoD-1 | 512 基线复现 + 本代 ≥84 件 + 全量 0F0E + 双列口径注明差值 | **PASS** | 108 件 ≥84；620/0/0/0；三口径差值 0 |
| DoD-2 | H43 双桩对照（NONE⇒2、非 NONE⇒1） | **PASS** | `RP-09` vs `RP-11/RP-12`（同桩反射面单变量拨动） |
| DoD-3 | 五类故障各有唯一四元组指纹，报告实测列填真值 | **PASS**（`FI-15` 六支互异 + `FI-17` 补写失败指纹口） | `FI-15` + `r01\audit-samples\d53-fi-fingerprint.json`（六支两两互异，第四维取载荷/日志实测串）；`FI-17` 另补 H50② 写失败可观测口 |
| DoD-4 | KP48 三闸各自反证转红 | **PASS** | `r01\gate-selftest.md §2`（含去闸面 DG-12/LB-14、真翻转 LB-17） |
| DoD-5 | 中断置位 + 峰值回落 + `close()` 后许可复原 | **PASS** | `FI-04/FI-05/FI-08` + 新增 `FI-16`（`close()` 后 `availablePermits` 复原，且证复原由 `submit` 的 `finally` 完成而非 close 补发） |
| DoD-6 | 无无限循环：第 5 轮断链 + WARN 留痕 + `executedCalls ≤ 4` | **PASS** | `LB-04/LB-05/LB-07/LB-16` |
| DoD-7 | 账目恒等三断言全绿 + 1000ms 差额结论 | **PASS** | `DG-02/DG-03/DG-04/DG-06/DG-19`、`CTS-03`；差额已由 H18 结案（`application.yml:268-270`），Q4 作废，改双式并列复算 |
| DoD-8 | 封闭面零扩张 | **PASS** | `RG-06`（`ToolOutcome` 仍 7 值）、`RG-07`（四码族无新增）、`RG-08`（副作用取值域未扩大） |
| DoD-9 | §9.2 逐目录件数对账全达标 | **PASS** | `r01`=24（≥13）、`r01\verify`=6（≥3）、`audit-samples`=24（≥4）、`probe`=9（≥6）、`cost`=1、`iteration_records`=1；点名 12 件逐字命中 |
| DoD-10 | 三件文档件名逐字命中 §6、八段齐、LF/无 BOM/行数回读一致；报告与 ADR 交叉引用一致 | **PASS** | `D53-01`(17,535B/229L)、`D53-02`(11,529B/209L)、`D53-03`(14,600B/192L)，三件均 LF/无 BOM；八段按本代 §9.1 措辞逐段在册；交叉引用见 `D53-03` 末节 |
| DoD-11 | 零越界 | **PASS** | 端点仍 59（`RG-09`）、`requireAdmin` 16/10 与 15/9 并列（`RG-10`，任务书「16/9」混口径已登 D89）、`two_` 线引用 0（`RG-12`）、A-26/A-29 确认未执行（`git diff --stat` 仅 2 文件、零 commit/push）、`temp_docs\D53` 19 件无一删除 |

---

## 5. 未执行项与根因（集中列，禁散落）

1. **「无唯一索引时 2 行」对照**——根因：须 `CREATE TABLE` 或 `ALTER`，属 L1 硬熔断未授权。替代手法「异键可写」只证「拒绝源于键冲突」，**不证**「索引缺失则必然 2 行」。
2. **HTTP 端到端冒烟**——根因：Q5 未拍板（任务书建议 A 并入本代，但本代预算优先给了 KP 闭环）。
3. **独立 `Clock` 注入面**——根因：`deadlineOf` 与 `runGuarded` 均读同一 ctx 显式值，时钟同源已由 `RP-23`（剩余预算钳制）与 `FI-04`（`dur=121 / deadline=120`）满足；未额外建 `Clock` 抽象属设计取舍，不是漏做。
4. **`.gitattributes` D53 夹具目录条目**——根因：A-28 属仓库级共享配置（L1 边缘），未擅动。实测风险已确证：`git diff` 对两个 LF 改动文件打出 `LF will be replaced by CRLF the next time Git touches it`，`core.autocrlf=true`，D51/D52/D53 三代夹具目录 `text=unspecified`。
5. **注释空洞回填与失真 SHA 更正**——根因：A-30/A-31 未授权 + 回填词属内容非排版（Q6 建议 B）。

---

## 6. 遗留风险

| 风险 | 等级 | 说明 |
|---|---|---|
| `d53_admin_audit` 连续第九代虚表 | **高** | 审计臂指向不存在的表且写失败不报警；`d43_admin_audit` 实测 121 行说明写入动作真实存在，只是代际表名没人建（Q3 建议 B，下一轮优先修迁移规则） |
| 白名单依赖外部唯一索引 | **中** | `DRAFT_ONLY` 可重试的前提是 `uk_draft_key` 在册；索引被删则重试会产两行。已由「改表必做结构对账」门禁化（ADR-9） |
| 跨机器行尾漂移 | **中** | 本机全绿不等于他人 checkout 全绿（§5-4） |
| 审计 `dataOrigin` 语义坑 | **中** | 失败行仍记声明值，误读会以为「取过数」；只能靠文档约束（改它=改 D45 冻结面） |
| 注释缺陷（空洞 + 失真 SHA + 悬空引用） | **中** | KP49 唯一 FAIL 项；`ToolGuardConfigurer` 注释指向的 `D53SchemaDescriptorGuardTest` 全仓 0 命中（实为 `D51SchemaDescriptorGuardTest`） |
| 跨用例副作用 | **低（已修）** | R22 暴露并已根因修复；纪律写入 `D53-02 §6` |

---

## 7. 与任务书不符项汇总（本代新登，只追加）

| 编号 | 内容 |
|---|---|
| **D84** | 任务书 §4 KP42 判据与 §11 Q1=A 自相矛盾（`DRAFT_ONLY` 期望 1 vs 2） |
| **D85** | KP44 要求的「无唯一索引 2 行」对照须建表，本代以「异键可写」等价替代（信息量不等价） |
| **D86** | §1.3 拓扑图把 `RESOURCE_GUARD` 画成 `DENIED`，实测 `BACKEND_FAIL/5002`（代码注释 L312-315 早已记此缺陷，图未同步） |
| **D87** | `r01\audit-samples\` 内 5 件 `tool-call-d50-audit-*.jsonl` 系迁移件写死字面量所产，落 D53 证据目录（依 L0 不回写不删） |
| **D88** | `d43_admin_audit` 行数 116（编制轮）→ **121**（本代现算），两口径独立复算互为交叉 |
| **D89** | `requireAdmin` 任务书「16 次 / 9 文件」为混口径：含定义处 16/10，仅调用点 15/9 |
| **D90** | Mapper 声明面按「件名以 Mapper 结尾」统计虚高 2 件：`ChunkViewMapper`、`EmbeddingViewMapper` 实为 `@Component` 手写视图装配类（改按 `extends BaseMapper \| @Mapper` 判定） |
| **D91** | 任务书 H50② 写「记录写失败须有 **WARN/ERROR** 可观测」，实现（`ToolAuditRecorder:40-45`）实为 **INFO 级最小摘要 + `"error":"LOG_SERIALIZE_ERROR"` 载荷标记**——可观测性靠标记而非日志级别，且此前全仓**无任何用例**锁定该兜底支（现扫 `LOG_SERIALIZE_ERROR` 在 `src/test` 命中 0）。本代不擅自改观测面（越界），改由新增 **`FI-17`** 锁实际契约：兜底行恰 1 条、保留 `toolName`/`outcome`、异常原文不入载荷（防参数/凭据外泄）、`emit` 绝不向上抛 |
| **D92** | 成本台账 `cost\r01-cost-ledger.jsonl` 历史行存在 **seq 跳号（缺 20/21）与重号（两个 22）**，且各行字段名不统一（早期行以 `scope=FULL / result=green` 简写记，无 `round/tests` 键）。依 L0「证据只追加」**不回写不删**；本轮新增行取 **seq 27/28** 避让。现测 27 行全部可被 `ConvertFrom-Json` 解析、`CR=0`（纯 LF） |

自纠 22 条（S-41…S-62）与禁做清单 20 条（DEF-X…DEF-AQ）见 `docs\evidence\D53\iteration_records\D53_state_R01.md §9 / §10`。
