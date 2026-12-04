# D51 R01 质量报告 — 工单草稿与幂等键

代际 D51｜模块 `D51/D51_WODAIK`｜包 `com.zl.d51`｜主题「工单草稿与幂等键」｜HEAD `53c3036`（master）

**终局测试**：`mvn -o -B -f D51\pom.xml -pl D51_WODAIK test` = **58 测试类 / 392 件 / 0 Failures / 0 Errors / 0 Skipped / BUILD SUCCESS / 32.087 s**，日志 `logs/D51/mvn-test-comment-fix-verify.log`（39,014 B）。前序两件同值留存为历史指针：`mvn-test-final-after-ddl-comment.log`（37,828 B / 20.877 s）、`mvn-test-clean-final2.log`（40,730 B / 53.279 s）。
clean 交叉核对轮：`logs/D51/mvn-test-clean-final2.log`（40,730 B / 53.279 s / 同 392/0F/0E）。

本报告不出现「整体良好」式表述；所有判定取四码，且四码不互洗。

## 1. DoD 逐款判定（任务书 §11.2，10 款）

| # | DoD 条款（摘要） | 码 | 证据与口径 |
|---|---|---|---|
| 1 | 需求①：T6 全链路六件联动；`ToolOutcome` 仍 7 值；`FormalTicketPort` 引用面仍 9 且实现类仍 1 | **PASS** | `D51TicketDraftAssemblyTest` 13 件 + `D51DraftGuardTest` G-01/G-02/G-11；枚举以运行时 `values()` 为权威（H27）＝7 值；引用面含声明实测 10 / 不含声明 9（H23 口径共存，见 §3） |
| 2 | 需求①：去重三层（L1/L2/L3）各有单测；键向量入 `key-vectors.json` | **PASS** | L1 显式键 K-15/S-07/X-04，L2 派生键 K-01..K-14，L3 会话投影 A-05..A-08（`D51TicketDraftAssemblyTest` 内投影填充）；`r01/key-vectors.json` 交 **8** 向量 ≥ 要求 6 |
| 3 | 需求②：同键并发 N=32 → 有效草稿行数恒 1 且 draftId 全等；真库 BLOCKED 须给层级 | **PASS（双层）** | 镜像层 `concurrency-draft.json` S1 rows=1/distinct=1/hit=31；真库层 `kp21-db-exec-transcript.txt` inserted=1/23000 拒 31/终态 1 行/`created_min==created_max`。原 BLOCKED 已因真连成功而撤销，不再作交付形态 |
| 4 | 需求②：`uk_draft_key` 存在性由 `information_schema` 快照实证 | **PASS** | `STATISTICS` 实测 `uk_draft_key / draft_key / NON_UNIQUE=0 / BTREE` + `SHOW CREATE TABLE` 全列原文 |
| 5 | 需求③：ADR + 并发测试 + 工具三件齐套，件名与 §6 字面一致 | **PASS** | `D51-03_工单草稿幂等键设计决策记录ADR.md`；测试类名 `D51TicketDraftIdempotencyTest` / `D51DraftConcurrencyTest` / `D51DraftGuardTest`（U2/U3 曾落 `tool\draft\` 子包，已按 §6 字面迁至 `com\zl\d51\tool\`，见自纠 S-16） |
| 6 | 技术文档 2 件八段骨架 8/8 命中 | **PASS** | `D51-01`、`D51-02` 各含 8 个 `## ` 级标题，逐标题正则核验 8/8（核验脚本 `temp_docs/D51/w17_docskeleton.ps1` 见 §6 核验记录） |
| 7 | 测试总数 ≥ **374** 且 0F/0E | **PASS** | 392 ≥ 374，超出 **18** 件；0 Failures / 0 Errors / 0 Skipped |
| 8 | H21 零回归：B 的失败集合与新增失败集合逐条点名比对 | **PASS** | 基线 B 失败集＝{`D51ContractTest.schemaShasIdentical`}（1 件，骨架级）；终局失败集＝∅。改造过程 5 红（afterT6 轮）全部点名且属 §8.5 预告的 5→6 计数联动，无前代测试回归失败（`probe/kp27-baseline-freeze.md` §4） |
| 9 | 成本账六字段全行可 `ConvertFrom-Json`，与实件字节核对失配 0 | **PASS** | `cost/r01-cost-ledger.jsonl` **23 行**（mvn_test 14 + mvn_non_test_build 6 + probe_run 1 + db_write 1 + git_write 1）全行可反序列化且字段数恒 6（校验脚本输出：`非空行数=23 六字段且可解析=23 异常=0`）；14 条 mvn_test 行与实盘日志逐一对名：`logs/D51/` 目录共 25 件，其中 `mvn-test-*` 前缀 **13** 件 + `mvn-replay-first.log`（单件重放轮，同属 mvn test 生命周期但件名无该前缀）= **14**，`over_budget=true` 行数 0 |
| 10 | 全部数字带统计口径；四码无互洗 | **PASS** | 本报告及全部证据件逐处标注口径；「穷举上界」与「运行时实测峰值」分列（KP25），「镜像层」与「真库层」分列（需求②），「表存在/有数据/可查」三级分列（KP21） |

## 2. 测试分层计数（§5.1 口径：`@Test` 方法数，非文件数）

| 层 | 类（终态包路径） | 配额 | 实交 | 判定 |
|---|---|---|---|---|
| U1 纯函数 | `com.zl.d51.tool.draft.D51IdempotencyKeyFactoryTest` | 12 | **17** | PASS |
| U2 服务层 | `com.zl.d51.tool.D51TicketDraftIdempotencyTest` | 14 | **18** | PASS |
| U3 并发 | `com.zl.d51.tool.D51DraftConcurrencyTest` | 8 | **10** | PASS |
| U4 工具装配 | `com.zl.d51.tool.D51TicketDraftAssemblyTest` | 10 | **13** | PASS |
| U5 守卫 | `com.zl.d51.tool.D51DraftGuardTest` | 8 | **12** | PASS |
| 本代合计 | 5 类 | **≥52** | **70** | **PASS（超 18）** |
| 迁移基线 | 53 类 | — | 322 | B 值定档 1F（骨架级，已在 U4 轮闭环为 0F） |
| 终局合计 | **58 类** | ≥374 | **392** | **PASS** |

逐类权威计数：`temp_docs/D51/surefire-per-class-final.json`（58 类）。
取数方法＝`target/surefire-reports/TEST-*.xml` 按写盘时间过滤后逐件解析（**禁全目录求和**：本代实测未过滤得 60 类/418 件，比 mvn 汇总多 28 件，恰为迁包前两件旧 XML 残留）。

## 3. 硬契约 H23–H31 终态判定

| 编号 | 判定 | 实测值与判据 |
|---|---|---|
| H23 草稿面/正式面物理分离 | **PASS** | 含声明 10 / 引用面 9 / 实现类 1 / 本代新件净贡献 0。本代曾在 `TicketDraftStatus.java:7`、`TicketDraftTool.java:23` 注释里写该 Java 标识符致引用面推至 12（违 H23），已改措辞复测回 9（自纠 S-14） |
| H24 键构成封闭 | **PASS** | 8 向量钉死；.NET 侧独立实算常量已写入 Java 测试源码（实测 4 个十六进制常量存在于 U1 类内），构成机器锁而非单向抄录 |
| H25 窗口参数单一来源 | **PASS** | main 树（非配置文件）`3600` 命中 0；yml 生效位 1（L286）；注入位唯一点 `TicketDraftService.java:51` |
| H26 有效工单零产生 | **PASS** | `TicketDraftStatus.values().length==1`（运行时枚举权威）；`resources/db/*.sql` 内 `INSERT INTO maintenance_ticket` 命中 0（10 件 SQL 全扫） |
| H27 幂等命中不回新码 | **PASS** | `ToolOutcome.values()` 运行时仍 **7 值**（SUCCESS/EMPTY/DENIED/TIMEOUT/INVALID_ARGS/BACKEND_FAIL/DISABLED）；命中由载荷 `idempotentHit` 表达 |
| H28 唯一约束终裁 + 回查 | **PASS** | `MybatisTicketDraftStore` 采 INSERT→`DuplicateKeyException`→`selectByKey` 回查胜出行；回查空则原样 rethrow（X-09/X-10 单测锁）；真库终态 1 行 |
| H29 链级墙钟恒等 | **PASS** | T6 `deadlineMs=5000` 反射实读；1554 组合穷举最大值 29000 与 yml `max-wall-ms` 恒等，余量 0 ms |
| H30 行尾两类口径 | **PASS** | 自撰 md/jsonl 全 LF/无 BOM（回读五元组见 `temp_docs/D51/w18_eolcheck.txt`）；mvn 与测试原生成件未改写 |
| H31 编号跨代消歧 | **PASS** | 本代新增件内裸 `D\d+`/`H\d+` 命中 0；守卫 G-31 判据经两次修正才成立（`D45 期` 内 `D45` 本身即代前缀，原实现漏判；白名单误留 `"D451"` 已清）——**守卫自身口径错与本代曾违例是两件事，均已修** |

继承项：H1 在 `one_ticket_draft` 单表范围内按 A-10 例外（库内其它表零写入），其余 H2/H4/H7/H12/H14/H16/H17/H18/H19/H21/H22 继续生效并逐项实测。

## 4. 四码统计（本代全部判定项）

| 码 | 数 | 明细位置 |
|---|---|---|
| PASS | DoD 10 款 + KP 6 项（KP21/22/23/26/27/28）+ H 11 条 | 本件 §1–§3 |
| FAIL | **0** | 无 |
| PARTIAL（含等效手法声明） | 1 | KP22（生效值以 Spring 解析链实算，未启容器，差异面在件内 §5 声明） |
| NOT RUN | 3 | KP25 运行时链级墙钟峰值；KP24 官方弃用条目核查；DDL 回滚件（按 D49 惯例作交付不执行） |
| BLOCKED | **0** | 原「零凭证 → 真库 BLOCKED」判定已被实测推翻并撤销（`probe/kp21-table-presence.md` 件首声明） |

注：KP26 的「改前/改后 diff=0」因本代零改 pom 而**触发前提不成立**，记 `NOT RUN（未触发）+ 单侧快照 PASS`，不得记 PASS 亦不得记 BLOCKED。

## 5. 遗留风险（按影响面排序）

1. **`mvn test` 预算已超线：15 / 14**。第 15 次由纯 javadoc 更正触发（见 §5-6），已按 §7.2 记 `over_budget: true`；任何后续源码改动仍需用户追加预算授权，否则无法回归验证——下代开工第一条即重划预算。
2. **H29 的 29000 余量为 0 ms**。任一工具 deadline 上调即击穿；且 KP25 反事实证明：T6 即使违规取 8000，穷举上界仍为 29000 ⇒ **预算面挡不住该违例**，必须依赖 `deadlineMs==5000` 显式守卫。该结论已写入 ADR 后果栏。
3. **骨架遗留 CJK 空洞未修**（偏差 D49）：`ToolDefinitionFactory.java` L132–150 共 4 处 + `application.yml` L265 共 1 处，系骨架迁移把代际字面量**删除**而非改写，形成「而对  件恒不成立」类病句。任务书未授权该范围，本代不动，列 §6 待拍板。
4. **行尾与 git 交互风险**：仓库无 `.gitattributes`、`core.autocrlf` 生效，`git diff` 伴随「LF will be replaced by CRLF」警告 ⇒ 用户提交时行尾会被改写。H30 口径在**工作树**成立，入库后不保证。
5. **`evidence/D51/r01/audit-samples/tool-call-d50-audit-*.jsonl` 为前代测试产物**（偏差 D52）：本代测试写盘沿用前代文件名常量，目录内名实不符，非本代造成。
6. 交付件**全部未入库**（A-14 未授权，Agent 零 git 写）；`.gitignore` L24/L40/L41 使 `logs/*`、`/docs/temp_docs/` 天然不入库 ⇒ 脚本与日志仅本地路径留存，禁称「已提交」。
7. **凭证口径已由用户裁定固化**（2026-12-04）：配置入口唯一取 `application.yml`，环境变量已设则用之、缺失即用冒号后默认值，**不再搜索 `application-local.yml`**。该口径与本代实测一致（CONNECT OK 即由缺省值取得，且 `application.yml:13` 注释早有成文）；据此清除源码内过期表述 1 处（偏差 D59），并新增回扫脚本 `docs/temp_docs/D51/w23_stale_claim_scan.ps1`（命中 41 处，其中 F5 类 7 处已更新、其余经逐条裁决为「引用废止句以记事」或设计定性，保留）。

为省一次运行而把过期结论留在源码里，代价远大于一次 30 s 回归。
15. **门禁必须自证「能挡事」，否则假门禁比没门禁更危险**：本代门禁不交条款文字，而交可执行探针 + **正例 1 + 负例 6** 的自检矩阵（四类退出码 + 六维漂移各配一夹具）。且负例要按「哪一维只有它能挡」设计——`gate-negative-fixture3.sql` 让索引名与唯一性都不变、只改列组成，G4/G5 双双放过，唯有 G6 能拦；缺这一例，门禁会给人「索引面已全覆盖」的错觉（S-36 即由正例 P1 变红才暴露解析缺陷）。
16. **`CREATE TABLE IF NOT EXISTS` 的重跑是空操作，不可当结构一致证据**：本代实测第二次执行仅 5 ms 即「成功」，而真库若曾被手改，该语句静默跳过。故「DDL 跑通」只证明语句合法，**结构一致必须靠列/索引级 `information_schema` 逐项对账**，且对账器自身要带解析自检（列数=14 / 索引数=4，S-34）。
17. **去留类评估要量「依赖强度」而非「引用次数」**：表名字面量在仓内 60 处，但删表影响由**严格形态**的真连扫描决定（测试树 `DriverManager|.getConnection(|@SpringBootTest|@MybatisTest|@DataJpaTest` = 0 命中）。宽口径（含 `DataSource`）当年给出 30 处假命中，全是审计字段名 `dataSource`（S-33 同族教训）。
## 6. 核验记录（本报告数字的复核方法）

按 §9.3-2「每条扫描结论落件前换一种独立方法复核」：

| 断言 | 方法一 | 方法二 | 结果 |
|---|---|---|---|
| 392 件 / 58 类 | mvn 汇总行 | surefire XML 逐件解析求和 | 恒等 |
| 本代新 70 件 | 五类 `@Test` 注解计数（17+18+10+13+12） | surefire XML 按类名过滤逐件读 `tests` 属性 | 恒等，均 =70 |
| `ToolOutcome` 7 值 | 源文件正则 | 运行时 `values().length`（U4 断言） | 恒等 |
| 引用面 9 | 正则扫 main 树 | 反射扫 `device` 包 + 逐号点名 | 恒等（含声明 10） |
| 成本账 24 行可解析 | `ConvertFrom-Json` 逐行计数 | 逐行解析异常捕获 + 六字段数断言 | 24/24，异常 0；`mvn_test` 行 15 条，其中 `over_budget: true` 恰 1 条 |
| 八段骨架 8/8 | 逐标题正则匹配 | 人工对照 §9.1 标题清单 | 三件技术文档各 8/8 |
| 过期结论已清 | `w23_stale_claim_scan.ps1` 六形态并扫 41 命中 | 逐条打开原行人工裁决（F1/F4/F6 共 16 处为引用废止句或设计定性，F5 共 7 处已改） | 无残留必改项 |
| 交付件 EOL=LF 无 BOM | `[IO.File]::ReadAllBytes` 统计 CR/LF | `Get-Content -Raw` 正则计数 | 恒等 |
