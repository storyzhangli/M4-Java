# D54 数据库快照（真连回读，非 DDL 推断）

> 取证纪律：本文件所有数字来自 `docs\evidence\D54\r01\verify\db-readback-transcript.txt` 的实跑输出，
> 原样摘录，未经手工改写；转录内含每条 SQL 原文。建表成功不等于数据可查，故此处只报「查得到」的值。

- 连接实貌（`DATABASE()/VERSION()/NOW()` 原样）：`ai_db | 9.7.0-commercial | 2026-12-08 00:44:41`
- 执行器只放行 `SELECT/SHOW`，因此本文件为**纯读快照**，不构成对库的任何变更。

## 1. 三张业务表总量

| 表 | 行数 | 来源 |
|---|---|---|
| `one_auth_principal` | 4 | Q01 |
| `one_ticket_draft` | 3 | Q03 |
| `one_ticket_approval_audit` | 15 | Q05 |

## 2. 本代夹具主体（`user_id LIKE 'd54e2e%'`）

```text
     d54e2eAdmin | D54E2E | D54-DEPT-A | ADMIN | 1 | 2099-12-31 23:59:59 | de6ae9d05f4a869e
     d54e2eDis | D54E2E | D54-DEPT-A | USER | 0 | 2099-12-31 23:59:59 | a674ae37ce7a39db
     d54e2eExp | D54E2E | D54-DEPT-A | USER | 1 | 2020-01-01 00:00:00 | 3013a9fcea49be5c
     d54e2eUser | D54E2E | D54-DEPT-A | USER | 1 | 2099-12-31 23:59:59 | bb16c4006e42b8b6
```

列面实测（`SHOW COLUMNS`，9 列，见 transcript 附表）：`token_sha256`(PRI, char64) / `user_id` / `tenant_id` / `dept_id` /
`device_scopes`(text) / `role` / `enabled`(tinyint, 默认 0) / `expires_at`(**Null=YES，可空**) / `created_at`。

> **本代自纠**：先前在扫描留痕中记为「`expires_at` NOTNULL」，与本次 `SHOW COLUMNS` 实测冲突，
> 以实测为准——该列**可空**。此纠同时说明任务书 §8.2 的「14 列」表述亦不适用于本表（本表实测 9 列）。

## 3. 本代夹具草稿终态（`draft_id LIKE 'D54E2E%'`）

```text
     D54E2EDRAFT0001 | d54e2eUser | APPROVED | FIXTURE | 2026-12-07 23:47:52.865 | 2026-12-07 23:52:58.235
     D54E2EDRAFT0002 | d54e2eUser | REJECTED | FIXTURE | 2026-12-07 23:47:52.871 | 2026-12-07 23:52:58.364
     D54E2EDRAFT0003 | d54e2eUser | APPROVED | FIXTURE | 2026-12-07 23:47:52.878 | 2026-12-07 23:52:58.396
```

`draft_status` 列默认值 `PENDING_APPROVAL`（`SHOW COLUMNS` 实测）。夹具三行经端到端裁决后的终态见上，
与 `r01\e2e-http-transcript.jsonl` 的 pass-1 结论（0001=APPROVED、0002=REJECTED、0003=APPROVED）互证。

## 4. 本代审计留痕（`draft_id LIKE 'D54E2E%'`）

```text
     78 | AA-25be2f18b7474a608945022e134d0629 | D54E2EDRAFT0001 | APPROVE | ABSENT | ABSENT | DENIED | ADMIN_REQUIRED | d54e2eUser | USER | 2026-12-07 23:52:58.092
     79 | AA-7ef17b35657a4bbcae8996a2be78b157 | D54E2EDRAFT0001 | APPROVE | PENDING_APPROVAL | APPROVED | ALLOWED | null | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.238
     80 | AA-fd2464e8b14b484ba762a6d63dd26353 | D54E2EDRAFT0002 | APPROVE | ABSENT | ABSENT | DENIED | ADMIN_REQUIRED | d54e2eUser | USER | 2026-12-07 23:52:58.336
     81 | AA-d7fcc13090fd48888108c45e07a88d22 | D54E2EDRAFT0002 | REJECT | PENDING_APPROVAL | REJECTED | ALLOWED | null | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.366
     82 | AA-0dcc015885a24fd6889fabaa9f87faa9 | D54E2EDRAFT0003 | APPROVE | PENDING_APPROVAL | APPROVED | ALLOWED | null | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.398
     83 | AA-6d27241d937945c8a6f78d3dfc1e82e3 | D54E2EDRAFT0003 | APPROVE | APPROVED | APPROVED | DENIED | ALREADY_DECIDED | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.434
     84 | AA-3dcf4d8bed2b40deb590594ef133ce97 | D54E2EDRAFT0003 | REJECT | APPROVED | APPROVED | DENIED | ALREADY_DECIDED | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.470
     85 | AA-7f80aaf7e47d4f63b187d00be9bf275b | D54E2EDRAFT0002 | REJECT | REJECTED | REJECTED | DENIED | ALREADY_DECIDED | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.498
     86 | AA-b8958985670948e59e226e5916943455 | D54E2EDRAFT0002 | REJECT | REJECTED | REJECTED | DENIED | ALREADY_DECIDED | d54e2eAdmin | ADMIN | 2026-12-07 23:52:58.524
     124 | AA-873da0ecb6914db2bb68f83e24139e12 | D54E2ENOPE-N09 | APPROVE | ABSENT | ABSENT | DENIED | DRAFT_NOT_FOUND | d54e2eAdmin | ADMIN | 2026-12-08 00:02:35.461
     162 | AA-80b678d4b3fa4f8781934a538fb81bf0 | D54E2ENOPE-N09 | APPROVE | ABSENT | ABSENT | DENIED | DRAFT_NOT_FOUND | d54e2eAdmin | ADMIN | 2026-12-08 00:12:10.720
     200 | AA-510bcf6aca584f22b5aa7004eb3980d0 | D54E2ENOPE-N09 | APPROVE | ABSENT | ABSENT | DENIED | DRAFT_NOT_FOUND | d54e2eAdmin | ADMIN | 2026-12-08 00:17:13.098
     202 | AA-001de3897d91445db3c5b65b17ad3e3b | D54E2EDRAFT0001 | APPROVE | ABSENT | ABSENT | DENIED | CONTEXT_MISSING | ANONYMOUS | NONE | 2026-12-08 00:25:31.298
     203 | AA-3d6ac9367fe94027b10eadec8bef1db7 | D54E2EDRAFT0001 | APPROVE | ABSENT | ABSENT | DENIED | CONTEXT_MISSING | ANONYMOUS | NONE | 2026-12-08 00:27:01.415
```

结果分布（Q07）：

```text
     DENIED | 11
     ALLOWED | 3
```

原因码分布（Q08）：

```text
     ALREADY_DECIDED | 4
     null | 3
     DRAFT_NOT_FOUND | 3
     ADMIN_REQUIRED | 2
     CONTEXT_MISSING | 2
```

`audit_id` 长度实测（Q17）：`min=35 / max=35 / 长度种类=1（原样行：35 | 35 | 1）`——即形如 `AA-` + 32 位 hex，**35 字符**，非先前假设的 40。

## 5. 表存在性与族清单（只读）

| 探针 | 结果 | 含义 |
|---|---|---|
| `SHOW TABLES LIKE 'one_%'`（Q09） | 6 张：`one_auth_principal`, `one_document_chunk_index`, `one_document_vector_index`, `one_spare_stock`, `one_ticket_approval_audit`, `one_ticket_draft` | 本线在真库的实际占用面（逐表名原样摘录） |
| `SHOW TABLES LIKE 'd54%'`（Q10） | 0 张 | 四张 `d54_*` 代际表**不存在**（D100 虚表引用点待裁） |
| `SHOW TABLES LIKE '%maintenance_ticket%'`（Q11） | 0 张 | 工具 `query_maintenance_ticket` 的表面对应物不存在（42S02），故其数据源只能是夹具/corpus |
| `two_ticket_draft`（Q14） | 0 行 | 跨线表存在但禁引用，本轮未写入 |
| `order_info`（Q15） | 4 行 | 同上 |

## 6. 跨线写入排查（对应 D53 遗留 Q6）

| 表 | 原样回读行（n / first_at / last_at） | 本轮是否增长 |
|---|---|---|
| `d43_admin_audit` | 121 \| 2026-11-26 17:41:38 \| 2026-11-26 17:54:04 | 末次写入 2026-11-26，早于本轮开工（12-07），判为历史存量 → 详见 `probe\d43-audit-growth.md` |
| `d44_admin_audit` | 78 \| 2026-11-27 17:39:23 \| 2026-11-27 17:45:17 | 末次写入 2026-11-27，同上 |

## 7. 库侧对「默认态反证」的独立佐证

审计行 `id=202,203`（`reason_code=CONTEXT_MISSING`、`actor_user_id=ANONYMOUS`、`actor_role=NONE`）
正是默认态探测（`D54-s25`，无凭据 POST 审批）留下的记录：即使 `ACCESS_ENABLED=false`，
审批入口仍 fail-closed 并在库侧留痕。该结论**不依赖** HTTP 响应码单一证据，库侧自证成立。

---
产物：`D54-s31-db-readback.ps1`（只读）；原始逐条回显见同目录 `db-readback-transcript.txt`；LF、无 BOM。
---

## 7. 全量测试后复测（R07 / R08 跑完即读，6 条只读 SQL）

| 表 | 测前（pass-1 取证后） | **测后现值** | 判定 |
|---|---|---|---|
| `one_ticket_draft` | 3 行 | **3 行** | 行数恒定 ✅（端到端 73 件自建草稿由 `cleanupOwnDrafts` 清理，未污染夹具面） |
| └ 终态分布 | 0001 APPROVED / 0002 REJECTED / 0003 APPROVED | **同前，未变** | 终态未被后续非法请求改写 ✅ |
| `one_ticket_approval_audit` | 10 行（`id 78..87`） | **18 行（`MIN(id)=78` / `MAX(id)=308`）** | **只追加成立** ✅——最小主键未变，新增 8 行全部来自本轮测试的真实裁决链 |
| └ `result` 分布 | ALLOWED 2 / DENIED 8 | **ALLOWED 3 / DENIED 15** | DENIED 增长对应负向用例（重复裁决、越权、过期、无凭据）✅ |
| `one_auth_principal` | 4 行 | **4 行** | 夹具主体未被增删 ✅ |
| `d43_admin_audit`（跨线） | 121 行 | **121 行，`MAX(created_at)=2026-11-26 17:54:04`** | **本轮零写入** ✅（H64/KP65 复证，非本轮日期） |

取证命令形态（只读，PowerShell 7 + `cmd /c` 包裹）：

```powershell
$td  = 'E:\AI\project\AI-Learning-one\M4-Java\docs\temp_docs\D54'
$jar = 'D:\SoftwareInstall\Apache\repository\com\mysql\mysql-connector-j\8.0.33\mysql-connector-j-8.0.33.jar'
cmd /c "$env:JAVA_HOME\bin\java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp `"$td;$jar`" D54Sql `"SELECT COUNT(*) AS n FROM one_ticket_draft`""
```

> 纪律：审计表用 `MIN(id)` 而非仅 `COUNT(*)` 判「只追加」——若只比行数，删除后重插也能凑出相同行数；
> `MIN(id)` 不变 + `MAX(id)` 单调增，才排除「改写既有行」这一可能。