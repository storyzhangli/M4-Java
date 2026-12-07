# d43/d44 审计表增长归因（probe/d43-audit-growth）

对应 KP65（跨线写入排查）与 D53 遗留 Q6（`d43` 写入方处置）。结论：**本轮未向任何跨线表写入**。

## 1. 实算数据（只读回读，来源 `r01\verify\db-readback-transcript.txt` Q12/Q13）

| 表 | 行数 | `created_at` 跨度 | 本轮开工时间 | 判定 |
|---|---|---|---|---|
| `d43_admin_audit` | **121** | `2026-11-26 17:41:38` ~ `2026-11-26 17:54:04` | 2026-12-07 ~ 12-08 | **历史存量**，末次写入早于本轮 11 天 |
| `d44_admin_audit` | **78** | `2026-11-27 17:39:23` ~ `2026-11-27 17:45:17` | 同上 | 历史存量 |

时间差不等于零即可否定「本轮增长」假设：本轮任何一次写入都会把 `MAX(created_at)` 推到 12-07 之后。

## 2. D111 矛盾的正面定性（任务书要求「本代必须查清并给结论」）

任务书 D111 记录：`d43_admin_audit` 行数从 D53 任务书编制时的 **116** 变为本轮实测的 **121**（+5 行），
而同轮 `d53_admin_audit`、`d54_admin_audit` 均不存在。本轮按三条独立证据定性：

**证据一：按日分布（Q12 + 按日聚合）**

```text
SQL: SELECT DATE(created_at) AS d, COUNT(*) AS n, MIN(id) AS lo, MAX(id) AS hi FROM d43_admin_audit GROUP BY DATE(created_at) ORDER BY d
d | n | lo | hi
     2026-11-26 | 121 | 342 | 462
     -> 行数 = 1
```

121 行**全部**落在同一天（2026-11-26），`id` 连续区间 342~462；本轮开工日为 2026-12-07/12-08，
该表在本轮**零新增**（若有任何一行由本轮写入，`MAX(created_at)` 必然越过 12-07）。

**证据二：最新行的字段值直接指向写入方**

```text
SQL: SELECT * FROM d43_admin_audit ORDER BY id DESC LIMIT 6
id | actor_user_id | tenant_id | role | action | target_document_id | version | result | reason_code | request_id | created_at
     462 | adminT1 | T1 | ADMIN | documents.import    | D43-A2-LONG-175403  | 0 | ALLOWED |  | 55969f2c0b5f4c3c85f18d6a45251867 | 2026-11-26 17:54:04
     461 | adminT1 | T1 | ADMIN | documents.register  | D43-A2-LONG-175403  | 0 | ALLOWED |  | fc74633f744548dc952d1119d40bfc0b | 2026-11-26 17:54:04
     460 | adminT1 | T1 | ADMIN | documents.import    | D43-A2-WS-175403    | 0 | ALLOWED |  | c1a243fe80c243bfaa797225b60bed10 | 2026-11-26 17:54:04
     459 | adminT1 | T1 | ADMIN | documents.register  | D43-A2-WS-175403    | 0 | ALLOWED |  | 069fdff9530d4d318dbea21c018026ba | 2026-11-26 17:54:04
     458 | adminT1 | T1 | ADMIN | documents.import    | D43-A2-SHORT-175403 | 0 | ALLOWED |  | 4739f89c581848a6a3a387e7c126bbfe | 2026-11-26 17:54:04
     457 | adminT1 | T1 | ADMIN | documents.register  | D43-A2-SHORT-175403 | 0 | ALLOWED |  | d0901266c21b4916bcb32e88abb3427e | 2026-11-26 17:54:04
```

`target_document_id` 形如 `D43-A2-{SHORT|WS|LONG}-175403`——前缀自标代际（D43）与用例编号（A2），
后缀 `175403` 与 `created_at 17:54:03~04` 互为印证；`actor_user_id=adminT1`、`tenant_id=T1` 是 D43 线的夹具主体。
即写入方 = **D43 线 A2 用例（文档名空白/短/长三态）的 register/import 成对调用**。

**证据三：引用点的归属判定**

全仓扫描 `d43_admin_audit` 字面量（排除 `target\`、`.git\`，限 java/xml/yml/sql/md/json/properties）：

| 命中文件 | 次数 | 类别 |
|---|---|---|
| `.idea\dataSources\b8e274e2-…xml` | 1 | IDE 数据源缓存，非代码 |
| `docs\evidence\D52\r01\verify\entity-table-surface-reconcile.json` | 1 | 前代对账件（文档） |
| `docs\evidence\D53\iteration_records\D53_state_R01.md` | 3 | 前代状态件（文档） |
| `docs\evidence\D53\r01\quality-report.md` | 2 | 前代报告（文档） |
| `docs\proj_docs\D53\D53-03_工具超时限次与失败恢复策略ADR.md` | 1 | 前代 ADR（文档） |
| `docs\evidence\D54\probe\d43-audit-growth.md` | 1 | **本件自身** |
| `docs\evidence\D54\r01\verify\db-snapshots.md` | 1 | 本代快照（文档） |
| `docs\temp_docs\D54\D54-项目迭代任务书Prompt-Tool Calling 阶段验收.md` | 7 | 任务书原文（文档） |
| `docs\temp_docs\D54\D54-taskbook-scan-facts.md` | 2 | 扫描底稿（文档） |
| `docs\temp_docs\D54\D54DbProbe2.java` | 5 | **本代只读探针（本轮所写）** |

关键判定：**`D54\**\src` 下的 java/xml/yml 对 `d43_admin_audit` 命中 0**——本线源码不引用该表，
因此本代不可能成为写入方。`d43` 族表实际存在 5 张（`SHOW TABLES LIKE 'd43%'` → 
`d43_admin_audit`、`d43_auth_principal`、`d43_document_sync`、`d43_table_extract`、`d43_table_row`），
而 `d53%` 与 `d54%` 族均为 **0 张**（与 D100 的虚表引用面一致）。

**结论（三选一判定）**：命中 D111 的解释 **②**——D53 任务书编制之后、D53 执行期间，
指向 `d43` 的测试（即上述 A2 用例）再次运行并追加了 5 行。排除 ①（本线无该表引用点，且时间戳不落在本轮）
与 ③（116 与 121 都真实，只是测量时点不同）。

**因此 D53 的「审计臂恒指虚表、写失败静默丢失」表述必须收窄**：至少存在一条仍在写入 d43 的路径。
本件即为该修正的证据件，**不再沿用「审计全部静默丢失」的断言**（D111 的明文要求）。

## 3. 与本轮审计面的职责切分

本代真正产生写入的是 **`one_ticket_approval_audit`**（审批链留痕），实测：

| 项 | 值 | 来源 |
|---|---|---|
| 全表行数 | 15 | Q05 |
| 其中本代夹具 `draft_id LIKE 'D54E2E%'` | 14 | Q06 |
| `id` 区间 | 78~87（演示态 24 次真 HTTP）、124 / 162 / 200（R05 / R05b / R05c 三轮 NEG-09）、202 / 203（默认态反证） | Q06 逐行 |
| 结果分布 | `DENIED` 11 / `ALLOWED` 3 | Q07 |
| 原因码分布 | `ALREADY_DECIDED` 4、`null`(ALLOWED) 3、`DRAFT_NOT_FOUND` 3、`ADMIN_REQUIRED` 2、`CONTEXT_MISSING` 2 | Q08 |
| `audit_id` 形态 | `AA-` + 32 位 hex = **35 字符**（min=max，长度种类 = 1） | Q17 |

审计行的 id 递增分布本身就是「多轮测试各自留痕、无回写覆盖」的证据：
同一 NEG-09 用例在三轮运行中各产生一行（124/162/200），说明测试**只追加不修改**历史留痕。

## 4. `AdminAuditService` 的门禁语义（为什么 d 系表本轮零增长）

`application.yml` L392-393 注释：审计面随 `app.access.enabled` 门禁（`AdminAuditService` 同条件装配），
**无独立开关**，disabled 开发态零审计写入。本轮演示态虽设 `ACCESS_ENABLED=true`，但：

- 端到端用例走的是 `one_ticket_approval_audit`（`TicketApprovalService` 自有写入），
- 未调用任何管理端点（`documents/import`、`vector-index/index`、`sync/retry` 等），
  故 `d*_admin_audit` 无新行，属**预期零增长**而非「写入失败」。

零增长同样入册，不因「没变化」而省掉取证。

## 5. 跨线表存在性与引用纪律

| 表 | 行数 | 本代处置 |
|---|---|---|
| `two_ticket_draft` | 0 | 存在但属禁引用面（跨仓禁词 L0 红线），本轮未读写 |
| `order_info` | 4 | 同上 |
| `two_ticket_approval` | 存在 | 同上；**禁用名称相似但语义不符的表代替真实业务对象**（项目规则 §3.2） |
| `maintenance_ticket` | **不存在**（`SHOW TABLES LIKE '%maintenance_ticket%'` → 0 张；实调 42S02） | 工具 `query_maintenance_ticket` 的数据源只能是夹具/corpus，不可能真触该表 |
| `d43_*` 族 | **5 张**（`d43_admin_audit`、`d43_auth_principal`、`d43_document_sync`、`d43_table_extract`、`d43_table_row`） | 他线资产，本代只读；`d43_admin_audit` 列面实测 11 列（`actor_user_id`/`tenant_id`/`role`/`action`/`target_document_id`/`version`/`result`/`reason_code`/`request_id`/`created_at` + `id`） |
| `d53_*` 族 | **0 张** | `SHOW TABLES LIKE 'd53%'` → 0 行，佐证 D100 的虚表引用面判断 |
| `d54_*` 族 | **0 张** | 四张代际表在本库不存在（D100 虚表引用点待裁，见 Q2） |

## 6. 建议（Q6，须用户拍板）

| 选项 | 内容 | 评估 |
|---|---|---|
| **A（建议）** | 保持现状：d 系表视为他线历史资产，本线只读不写、不清理 | 符合「未授权不得改动他线数据」；本代证据已足以否定跨线写入嫌疑 |
| B | 为 d43/d44 追加写入方标记列 | 需 ALTER 他线表 → 属硬熔断（L1），且非本代需求 |
| C | 清理 d43/d44 历史行 | 数据删除，风险不可逆，无需求支撑 |

---
产物：`D54-s31-db-readback.ps1`（只读）。本件不构成对任何表的变更。
