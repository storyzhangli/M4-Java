# KP21 附审 — `one_ticket_draft` 保留 / 删除影响评估

采集时间：2026-12-04（R01 结案后补审）｜采集方式：**全程只读**（零 DDL、零 DML）
探针：`docs\temp_docs\D51\D51DbAudit.java`、`docs\temp_docs\D51\D51SchemaReconcile.java`
日志：`logs\D51\db-audit-01.log`、`logs\D51\schema-reconcile-01.log`（假阳性，留痕不删）、`logs\D51\schema-reconcile-02.log`（终值）
凭证入口：`application.yml` 占位符缺省值（未新增任何配置文件；实测环境变量面为 `MYSQL_URL` 未设、`MYSQL_USER` 未设、`MYSQL_PASSWORD` 已设）

---

## 1. 库面实测事实

| 项 | 实测值 | 来源 |
|---|---|---|
| 连接 | `CONNECT OK` server=`9.7.0-commercial` catalog=`ai_db` | db-audit-01 |
| 库内表总数 | **52**（全 InnoDB，合计 5,701,632 B） | db-audit-01 §A/§G |
| `one_*` 族 | **5** 张：`one_auth_principal`、`one_document_chunk_index`、`one_document_vector_index`、`one_spare_stock`、`one_ticket_draft` | §A |
| 本表行数 | **0**（`COUNT(*)` 真值，非 `table_rows` 估算） | §B |
| 本表结构 | 14 列 / 4 索引；唯一索引实测 = `PRIMARY`, `uk_draft_id`, `uk_draft_key`；`idx_user_status_created` `NON_UNIQUE=1` | §C / reconcile-02 |
| 本表占用 | data 16,384 + index 49,152 = **65,536 B（约 64 KB）** | §A |
| 建表时刻 | `create_time=2026-12-04 11:54:46`（与清场前最后写入同刻） | §A |
| 外键反向引用 | **0**（无任何表以本表为父表） | §D |
| 视图 / 存储过程 / 触发器依赖 | **0 / 0 / 0** | §E |
| DDL 与库态对账 | **NO_DRIFT**：声明 14 列 = 实 14 列；声明 4 索引 = 实 4 索引；缺列 0、多列 0、缺索引 0、多索引 0 | reconcile-02 |

前代同族表的既成事实（决定「本仓惯例」基线）：

- `one_spare_stock`（12-02 建，0 行）与 `one_auth_principal`（12-02 建，0 行）**至今仍保留在库**，
  D49 留痕原话为「表结构 16/9 列保留转正」「表结构保留」，其 `ddl-rollback.sql` 同样是**交付不执行**。

---

## 2. 代码侧对这张表的真实依赖强度

| 依赖问题 | 实测结论 | 判据 |
|---|---|---|
| `mvn test` 是否连这张表？ | **否。删表后 392 件全绿不受影响** | 测试树严格扫 `DriverManager` / `.getConnection(` / `@SpringBootTest` / `javax.sql.DataSource` / `@MybatisTest` / `@DataJpaTest` = **命中 0**（此前宽口径命中的 30 处全是 `dataSource` 审计**字段名**，非连接） |
| 唯一提到表名的测试会不会红？ | **不会** | `D51DraftGuardTest.java:219` 断言的是 DDL **文件文本**含 `CREATE TABLE IF NOT EXISTS one_ticket_draft`，不连库 |
| 应用能否启动？ | **能（表缺失不影响启动）** | main 树扫 `DriverManager` / `.getConnection(` / `CREATE TABLE` / `ScriptUtils` / `ResourceDatabasePopulator` = **命中 0**；MyBatis 为懒连接，`@Mapper` 接口不在启动期校验表存在 |
| 表缺失何时才暴露？ | **首次真实写入**（SQLState 42S02） | 写面仅 `MybatisTicketDraftStore`（`@Repository`，`OneTicketDraftMapper extends BaseMapper`） |
| 当前是否可能真实访问这张表？ | **否，运行期被开关挡住** | `ToolDescriptor.T6_ENABLED_KEY = "app.ticket.draft.enabled"`（L63），yml L285 = `${TICKET_DRAFT_ENABLED:false}`，环境变量实测未设 ⇒ 生效值 **false**；且 A-15 未建 HTTP 端点，仅工具暴露 |
| 表名字面量分布（改动面） | 源码/资源 **15 处 / 11 文件**；技术文档 9 处 / 3 文件；证据件 12 处 / 6 文件；temp 脚本 24 处 / 5 文件 | 全仓 `Matches.Count` 计数 |

---

## 3. 两种选择的影响对照

### 3.1 保留（现状）

正面：

1. **零成本**：64 KB + 0 行，库内既有 52 表规模下不构成负担。
2. **符合本仓既成惯例**：D49 两张同类表均「清行留表」，回滚件一律只交付不执行。
3. **保住需求②的真库实证可复核性**：`uk_draft_key NON_UNIQUE=0` 与真库 32 路并发（插入 1 / 23000×31）是 DoD-3/DoD-4 升级为双层 PASS 的唯一库面依据；表在，任何人可随时重跑 `D51DbProbe` 复核。
4. **下代零额外授权**：若后续迭代继续做草稿/工单面，表已就位；若删掉，续用需重新走 L1 建表授权。

负面（且可治理）：

1. **`IF NOT EXISTS` 的重跑是空操作**——本代实测第二次执行仅 **5 ms**，并未做任何结构校验。因此**下代若改 DDL，重跑不会报错也不会生效**，代码与库态会静默分叉。
2. 该风险的治理手段是**逐项对账**，不是删表。本件 §1 的 `NO_DRIFT` 即首个对账基线；建议下代把「DDL ↔ `information_schema` 逐项对账」设为改表类任务的强制门禁。

### 3.2 删除（执行 `r01\ddl-rollback.sql`）

正面：

1. 库回到「本代无遗留对象」的干净态。
2. 强制下代重新按当时最新 DDL 建表，结构必然与代码一致（附带消除 §3.1 的静默分叉）。

负面：

1. **不可逆且需 L1 授权**：`DROP TABLE` 属硬熔断项。
2. **数据后果为 0**（当前 0 行），真正损失的是**库面可复核性**：DoD-3/DoD-4 的「真库 PASS」退化为「转录件记载的既往 PASS」，复核须重建表。
3. **台账须同步改写**：`probe\kp21-table-presence.md`、`r01\ddl-and-rollback.md`、`r01\quality-report.md`（DoD-3/DoD-4）、`D51-01` §7.1、本状态件 §3/§11 内「表已建成保留」的全部现时态表述，都要追加「已按用户指令回滚」段（证据只追加，原行不改）。共涉 12 处 / 6 文件证据 + 9 处 / 3 文件文档。
4. 若删表而**未先提交 DDL**（实测 `schema-one-ticket-draft.sql` 目前**未被 git 跟踪**，属未入库新文件），重建定义只存在于工作树，丢失面变大。

---

## 4. 结论与建议

**建议：保留**，并追加一条对账规则。三条决定性价码：

1. 代码侧对表的依赖是**有条件的**（开关 false + 无 HTTP 端点 + 懒连接），保留**不会**带来任何运行期或测试期副作用；
2. 删除**不能**换来测试或启动收益（两边都是 0 影响），只换来库面整洁；
3. 保留唯一实质风险是 `IF NOT EXISTS` 静默分叉，而该风险**已由本件对账实测证伪当前不存在**（`NO_DRIFT`），并可由下代门禁持续压制。

若你仍选择删除，建议的执行顺序是：**先把 DDL 与三件文档入 git**（当前 DDL 未跟踪）→ 再执行 `ddl-rollback.sql` → 再对本件 §3.2-3 列出的 18 处表述追加回滚声明。

## 5. 本件未覆盖项（NOT RUN）

- 应用真实启动 + 关掉开关的端到端启动耗时对比（本代无 `@SpringBootTest` 切片，未启容器）。
- `MybatisTicketDraftStore` 走真库的端到端并发（A-15 未建端点 + 无容器装配，状态件 §2 既列）。
- MySQL 共享表空间下 `.ibd` 文件级物理回收量（`innodb_file_per_table` 未实测取值）。

---

## 6. 用户裁决与门禁落地（2026-12-04，本件结论后续）

**裁决原文**：「保留one_ticket_draft，并把「改表必做结构对账」升为下代门禁」→ 即本件 §4 建议的 **A + C**。

落地情况（全程只读，零 DDL/DML）：

| 项 | 状态 | 证据 |
|---|---|---|
| A 保留表 | PASS | 本件 §1 库面事实仍有效；未执行任何 DROP/ALTER |
| 回滚件处置 | 转「永久不执行」 | `r01\ddl-rollback.sql` 保留为纸面定义（A-15 若关闭 T6，需此件恢复表定义），与 D49 两表同规格 |
| C 门禁（可执行） | PASS | `docs\temp_docs\D51\D51SchemaGate.java` 六维对账，退出码 `0/2/3/4/5` |
| C 门禁（自证能挡事） | PASS | `gate_selftest.ps1`：7 例全中（P1=0、N1/N2/N6=2、N3=4、N4/N5=3）、六维全覆盖、`SCRIPT_EXIT=0`，日志 `logs\D51\gate-selftest.log` |
| 权威对账现值 | NO_DRIFT | 正例 P1：真 DDL vs 真表 `one_ticket_draft` = 14 列 / 4 索引全符（含索引列组成与顺序） |

**下代（D52）接入门禁的最小要求**：
凡本轮授权范围含「新建表 / 改列 / 改索引 / 执行 DDL」者，执行 DDL **之后**必须跑该探针并留日志，判定以退出码为准：`0` 记 PASS，`2` 记 FAIL 并附违例清单，`3/4/5` 一律记 **NOT RUN**（工具或环境未成立，禁写成通过）。

**已知边界（不可由本门禁推出的结论）**：列顺序、`charset/collation`、`COMMENT`、`AUTO_INCREMENT` 值、表引擎、分区与**数据内容**均不在比对范围；需要「完全等价」断言时须另附 `SHOW CREATE TABLE` 落盘件。
