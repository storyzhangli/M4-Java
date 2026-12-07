# 夹具处置声明（r01/fixture-disposition）

对应任务书 §4 **KP68**（H60）：演示后 `one_auth_principal` 夹具行的处置**必须由用户决定**，
且须核对 `fixture-tokens.json` 位置并实测其 git 忽略状态。凭据入库即 L0 违例——本件即为「未违例」的证据链。

## 1. 入库了什么（现算回读，来源 `r01\verify\db-readback-transcript.txt`）

| 对象 | 行数 | 内容性质 | 是否含明文凭据 |
|---|---|---|---|
| `one_auth_principal` | **4**（全表即 4 行） | 仅存 **SHA-256 十六进制摘要**（`token_sha256 char(64)`，PRIMARY） | **否**——列面无明文列 |
| `one_ticket_draft` | **3**（全表即 3 行） | 夹具草稿 `D54E2EDRAFT0001/2/3`，`key_source=FIXTURE` | 否 |
| `one_ticket_approval_audit` | **15**，其中本代 `D54E2E%` **14** | 裁决留痕（ALLOWED 3 / DENIED 11） | 否 |

4 个主体逐行实测（`user_id | role | enabled | expires_at | tok16`）：

```text
d54e2eAdmin | ADMIN | 1 | 2099-12-31 23:59:59 | de6ae9d05f4a869e
d54e2eDis   | USER  | 0 | 2099-12-31 23:59:59 | a674ae37ce7a39db
d54e2eExp   | USER  | 1 | 2020-01-01 00:00:00 | 3013a9fcea49be5c
d54e2eUser  | USER  | 1 | 2099-12-31 23:59:59 | bb16c4006e42b8b6
```

四行分别覆盖鉴权五态的四个正向形态：管理员（放行）、禁用（`enabled=0`）、过期（`expires_at` 已过）、普通用户（越权拒绝）。
明文 token 只在 `docs\temp_docs\D54\auth\fixture-tokens.json`，库内永远只有其摘要
（`AccessTokenHasher` = SHA-256 UTF-8 → 64 位小写 hex，实测长度 64，见 `D54EndToEndIdempotencyTest:215`）。

## 2. `git check-ignore` 实测（不是推测）

```powershell
cd E:\AI\project\AI-Learning-one\M4-Java
git check-ignore -v docs/temp_docs/D54/auth/fixture-tokens.json
git check-ignore -v docs/temp_docs/D54/auth/seed-fixtures.sql
git check-ignore -v logs/D54
```

实跑输出（原样）：

```text
.gitignore:40:/docs/temp_docs/      docs/temp_docs/D54/auth/fixture-tokens.json
.gitignore:40:/docs/temp_docs/      docs/temp_docs/D54/auth/seed-fixtures.sql
.gitignore:41:/logs/*               logs/D54
```

判定：**明文凭据件与夹具 SQL 均被 `.gitignore:40` 命中**，不会进入版本库；日志目录由 `:41` 覆盖。
这是 `application.yml` L374 注释（「明文仅在 `docs/temp_docs/D54/auth/fixture-tokens.json`，禁提交」）的**实测复核**，而非引用其声明。

## 3. 夹具件台账（现算）

| 件 | 路径 | 字节 | SHA-256 前 16 位 |
|---|---|---|---|
| 夹具 SQL（唯一真源） | `docs\temp_docs\D54\auth\seed-fixtures.sql` | 3,023 | `f656b0c33e966b34` |
| 明文令牌（仅本地） | `docs\temp_docs\D54\auth\fixture-tokens.json` | 2,008 | `91d532f8c4a1d7e6` |
| 测试资产清单 | `D54\D54_ToolCalling_SA\src\test\resources\d54-table-fixtures\FIXTURE-SHA256.txt` | 870 | 10 条逐项摘要，末条 `fixture-truth.json = ff5c8022aa1c7d8d…` |

> 同名 `target\test-classes\d54-table-fixtures\FIXTURE-SHA256.txt` 为构建副本（870B），非真值源。

**夹具清单的自纠**：`FIXTURE-SHA256.txt` 曾因我的脚本缺陷（单元素配对数组被 PowerShell 展平 → 按字符全局替换）而污染，
未猜测恢复，而是**按盘上实算重建**（`D54-s12`）：10 行全部现算 + 回读自证 + 与 D53 逐行对照 →
9/10 与 D53 逐字相同（夹具本体从未损坏），仅 `fixture-truth.json` 为本代真漂移（`9a00bc72…` → `ff5c8022…`）。

## 4. 幂等性实测（同一份 SQL 复跑）

`seed-fixtures.sql` 原样二次执行被 `one_auth_principal` 的主键拒绝：

```text
sqlState = 23000  （违反主键/唯一约束，PRIMARY on token_sha256）
```

即夹具插入是**幂等可验证**的：重复灌入不会产生第二份主体，也不会静默更新既有行。
留痕：`probe\fixture-seed-transcript.txt`（2,295B）。

## 5. 处置建议（须用户拍板，Agent 不代决）

| 选项 | 内容 | 影响 | 我的建议 |
|---|---|---|---|
| **A** | **保留**全部夹具行（4 主体 + 3 草稿 + 15 审计） | 复跑端到端测试可直接复用，不需重新灌夹具；`mvn clean test` 在真库上仍绿 | **建议 A**——本代测试的 `ensurePrincipals` 只在缺失时插入，保留不冲突 |
| B | 清理主体与草稿，保留审计 | 下代须重新 seed；审计历史断裂，`ALREADY_DECIDED` 类用例的首轮基线消失 | 不建议 |
| C | 全部清理（含审计） | 彻底还原，但丢失本轮 14 行留痕，与「证据只追加」取向冲突 | 不建议 |

补充说明（数据面无残留）：端到端用例创建的草稿由 `D54E2eSupport#cleanupOwnDrafts` 自行清理，
故 `one_ticket_draft` 现值 3 行 = **恰好等于夹具行数**，说明测试运行后无额外草稿留存。

## 6. 用户既有裁决的衔接

- `one_ticket_draft` 表：用户已裁决**保留**（前轮），本代未做结构变更。
- 「改表必做结构对账」：用户已裁决**升为下代门禁**（G-1/G-2 同族锚见 CHN-11）。
  本代未建表、未 ALTER，故不触发该门禁；但本代的表结构对账以
  `SHOW COLUMNS` 实测形式留痕（`db-snapshots.md` §2/§3/§4），并据此**推翻了先前的两处错误记载**：

| 先前记载 | 本轮实测 | 处置 |
|---|---|---|
| `one_auth_principal.expires_at` 为 NOTNULL | `Null = YES`（可空） | 以实测为准，登记 D112 |
| 主体表「14 列」（任务书 §8.2） | 实测 **9 列** | 任务书该节按实测作废 |

## 7. 判定

| 判据 | 判定 |
|---|---|
| 明文凭据未入版本库 | **PASS**（`git check-ignore` 三条实测命中） |
| 库内只存摘要 | **PASS**（列面 `char(64)` + 无明文列） |
| 夹具幂等 | **PASS**（23000 拒绝二次插入） |
| 处置决定 | **待用户拍板**（A/B/C 已列，Agent 未执行任何清理） |

---
本件不改动任何数据；所有回读均为 `SELECT/SHOW`（执行器 `D54Sql.java` 只放行只读语句）。
