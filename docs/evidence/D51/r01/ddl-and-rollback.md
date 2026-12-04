# R01 DDL 执行与回滚留痕 — one_ticket_draft

体裁对标 `docs/evidence/D49/r01/ddl-exec-log.txt` + `ddl-rollback.sql` 两件。
任务书 §9.2 所称 `D49/r01/ddl-and-rollback.md` 单件**实测不存在**（登记为偏差，见状态件 §7）。

判定：**执行 PASS（真连真建）/ 回滚 NOT RUN（按 D49 惯例，回滚件作交付物不执行，表结构保留）**

## 1. 执行对象与授权

| 项 | 值 |
|---|---|
| 目标库 | `ai_db` @ `127.0.0.1:3306`，server `9.7.0-commercial` |
| 凭证来源 | `application.yml` 占位符缺省值（`${MYSQL_USER:root}` / password 长度 6）；**无明文新增**，未写入任何新配置文件 |
| 授权 | 用户裁决 A-10（2026-12-04）：本代建表范围**仅此单表** |
| DDL 文件 | `D51/D51_WODAIK/src/main/resources/db/schema-one-ticket-draft.sql` |
| 表名 | `one_ticket_draft`（前缀 `one_`，H16） |

H1（全库只读）例外说明：本代在**单表范围内**获授权写入（建表 + 探针数据 + 清场删除），
库内其它表零写入——由 §4 的 before/after 快照实证（`total_rows_now=0` 仅统计本表；
探针脚本全程只引用 `one_ticket_draft` 与 `information_schema`）。

## 2. 执行前快照（KP21 ① 级）

```
    | TABLE_NAME | TABLE_ROWS |
    | (0 行)
  ① 表存在 = false
```

⇒ 表在本次执行前不存在，本 DDL 是**首次真实建表**，非对既有表的幂等空跑。

## 3. 执行记录

```
  DDL 语句长度 = 1706 字符（头注释块不入执行）
  DDL run#1 = OK  (60 ms)
  DDL run#2 = OK  (5 ms)
```

两次执行均 OK ⇒ `CREATE TABLE IF NOT EXISTS` 幂等成立；第二次未改结构
（`SHOW CREATE TABLE` 前后一致）。

结构实证（`information_schema.STATISTICS`）：

```
    | INDEX_NAME            | SEQ_IN_INDEX | COLUMN_NAME    | NON_UNIQUE | INDEX_TYPE |
    | PRIMARY               | 1            | id             | 0          | BTREE      |
    | uk_draft_key          | 1            | draft_key      | 0          | BTREE      |
    | uk_draft_id           | 1            | draft_id       | 0          | BTREE      |
    | idx_user_status_created | 1/2/3      | user_id / draft_status / created_at | 1 | BTREE |
  uk_draft_key 唯一索引列数(NON_UNIQUE=0) = 1 -> 判定 = PASS
```

`SHOW CREATE TABLE` 全量原文见 `probe/kp21-db-exec-transcript.txt` §3。列与类型要点：
`draft_key varchar(128)`、`fault_code varchar(128) NOT NULL`、`draft_status varchar(32) NOT NULL
DEFAULT 'PENDING_APPROVAL'`、`created_at datetime(3) DEFAULT CURRENT_TIMESTAMP(3)`（**无 ON UPDATE**）、
`updated_at ... ON UPDATE CURRENT_TIMESTAMP(3)`、字符序 `utf8mb4_0900_ai_ci`、引擎 InnoDB。

## 4. 清场记录（仅删本探针自造行）

```
=== 6) 清场（仅删本探针自造行，表结构保留） ===
  DELETE affected = 35
    | remaining_probe_rows |
    | 0 |
    | total_rows_now |
    | 0 |
```

删除条件为 `draft_key LIKE 'PROBE-%'` 与探针派生键白名单，**未使用无条件 DELETE**。
35 = 同键 32 路（1 行）+ 异键 32 路（实际 32 行）+ KP24 两种写法（2 行）= 1+32+2 ✓ 与写入计数自洽。

## 5. 回滚件（交付不执行）

```sql
-- docs/evidence/D51/r01/ddl-rollback.sql
-- 仅在用户明确授权回滚后执行；本代执行状态 = NOT RUN（表 one_ticket_draft 保留在 ai_db）
DROP TABLE IF EXISTS `one_ticket_draft`;
```

未执行理由：DoD-4 与需求②的真库实证依赖该表存在；下代若续用可直接复用，删表即自毁证据面。
**当前库内状态：表存在、行数 0、无探针残留。** 是否回滚属用户裁决范围。

## 6. 与 D49 惯例的差异

D49 留痕为 `ddl-exec-log.txt` + `ddl-rollback.sql` 两件；本代按任务书 §9.2 的点名件名
`ddl-and-rollback.md` 产出**单件 md 承载执行段**，同时保留 `ddl-rollback.sql` 独立可执行件。
件名与 D49 不一致的原因已在偏差登记说明，未回改 D49 目录（跨代证据只追加）。
