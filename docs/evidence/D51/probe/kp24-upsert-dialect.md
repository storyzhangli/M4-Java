# KP24 — MySQL 9.7 上 upsert 两种写法存活实测

判读结论先行：**`VALUES()` 旧写法在 MySQL 9.7.0-commercial 仍可执行；`AS new` 别名写法同样可用。
本代实现两种都不用——`MybatisTicketDraftStore` 采「INSERT → 捕 `DuplicateKeyException` → 回查」路径。**

任务书给的处置分支是「不可用 → 改 `AS new` 别名写法，禁静默换实现」。实测结果是**两种都可用**，
故该分支不触发；但本代仍不采用 upsert，理由与实测结论是两件事，分列如下（混为一谈会构成结论失真）。

## 1. 命令与原始输出

命令：`java --source 21 -cp target/classes;<deps> docs\temp_docs\D51\D51DbProbe.java`
（日志 `logs/D51/db-probe-01.log`，转录 `probe/kp21-db-exec-transcript.txt`）

原始输出（逐字）：

```
=== 5) KP24：MySQL 9.7 上 upsert 两种写法存活实测 ===
  VALUES() 旧写法首次插入 = OK  affected=1
  VALUES() 旧写法冲突再入 = OK  affected=2
  AS new 别名写法冲突再入 = OK  affected=1
  冲突再入是否覆盖 created_at（须不变，H28 前提）：
    | draft_key | symptom_summary | created_at              | updated_at              | same_ts |
    | PROBE-kp24-alias  | second | 2026-12-04 11:54:46.608 | 2026-12-04 11:54:46.608 | 1 |
    | PROBE-kp24-values | first  | 2026-12-04 11:54:46.586 | 2026-12-04 11:54:46.600 | 0 |
  SHOW WARNINGS（紧接上一条语句会话）：
  注：VALUES() 在 9.7 是否被标记弃用，需以服务端告警/官方版本条目为准（见 kp24 件）。
```

补充环境事实：`SELECT VERSION()` = `9.7.0-commercial`；驱动 `com.mysql.cj.jdbc.Driver`（pom 记 `mysql:mysql-connector-java:8.0.33`，
构建期告警显示已被 relocated 到 `com.mysql:mysql-connector-j:8.0.33`，见 `probe/kp26-dep-tree-diff.txt` 首行）。

## 2. 判读

| 事项 | 实测 | 判读 |
|---|---|---|
| `VALUES()` 是否存活 | 首次 affected=1，冲突再入 affected=2 | **存活**。affected=2 是 MySQL 对「冲突并更新了一行」的标准计数（1 插入计 1、更新计 1 的两倍语义），不是错误 |
| `AS new` 别名是否可用 | affected=1 | 可用。affected=1 说明该行虽命中唯一键但 `symptom_summary` 实际值未变（`second`→`second` 同值），服务端判无变更 |
| 弃用告警 | `SHOW WARNINGS` 输出 0 行 | **本次未产生告警**。但该语句查询的是「紧接上一条语句」的告警队列，属会话级瞬时状态，**不能据此断言 `VALUES()` 全生命周期无弃用告警** |
| `created_at` 是否被覆盖 | values 写法行 `same_ts=0`（updated 晚于 created 14 ms） | `ON UPDATE CURRENT_TIMESTAMP(3)` 只挂 `updated_at` ✓ `created_at` 保持首写。别名写法行 `same_ts=1` 是因为插入与更新落在同一毫秒，非「created 被覆盖」 |

## 3. 为什么本代仍然不用 upsert（与设计取舍分列）

`ON DUPLICATE KEY UPDATE` 的语义是「冲突则改」，而 H28 要的是「冲突则**读回既有行并原样返回**」：

1. 草稿命中要求既有行的 `created_at` 与内容**一字不改**。upsert 天然携带「改」的意图，
   即便只更新 `updated_at`，也让「命中」与「变更」在 SQL 层混为一条语句，回查证据面变薄。
2. upsert 的 `affected rows` 语义（0/1/2 三态）依赖服务端计数细节，跨版本行为差异是额外风险面
   （上表已见同值更新返回 1 而非 2 这种需要解释的形态）。
3. 采「INSERT → 捕 23000 → `selectByKey` 回查」三段，命中路径与首写路径在**审计日志上可分辨**
   （本代回包 `idempotentHit` 字段即来源于此），符合 D50 D29 教训「禁造新码，用载荷字段表达差异」。

这一条与 F-09 记录的仓内先例（备件库存面用 upsert）**刻意偏离**，偏离已在 `proj_docs/D51/D51-03_…ADR.md` 决策段点名。

## 4. 判定

| 项 | 码 | 说明 |
|---|---|---|
| `VALUES()` 在 9.7 可执行 | **PASS** | 真库实跑 |
| `AS new` 在 9.7 可执行 | **PASS** | 真库实跑 |
| `VALUES()` 是否被官方标记弃用 | **NOT RUN** | 未查官方版本条目，且本代 `SHOW WARNINGS` 只覆盖单次会话。禁以「本次无告警」冒充「无弃用标记」。若下代要依赖此结论，须引 MySQL 9.x Release Notes 原文 |
| 本代是否使用 upsert | 不适用 | 未使用，故上述方言问题对本代实现无影响面 |
