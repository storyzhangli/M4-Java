# FI-DUPLICATE-RESPONSE　重复响应 / 幂等面（KP44）

判定：**PASS（含一处手法替代登记 D85）**　执行轮次：R18 + 探针 `823ms`

本件覆盖三个互不替代的层次，任一层单独成立都不能推定其他层成立。

## 1. 执行层：重复响应不放大成本

注入 `when(ticketTool.query(any(),any())).thenReturn(failTicket(), failTicket())`（两枪同失败）：

- `FI-03` / `RP-22`：终态 `attempts == 2` 即止，**禁第三枪**；
- `FI-11`：每次注入恰好 `emit` 一行审计——**禁双记亦禁漏记**（重试两枪只落一条记录，`attempt=2`/`retryCount=1` 在同一行内表达）。

审计样例 `tool-call-d53-duplicate-response.jsonl`（traceId `trace-fi-arch-1`）：

```
toolName = query_maintenance_ticket  outcome = BACKEND_FAIL  errorCode = 5000
attempt = 2        retryCount = 1    durationMs = 1   deadlineMs = 8000
resultBytes = 21   resultCount = null  argKeys = ["faultCode"]  argsDigest = cba47942c0e0
```

`resultBytes = 21` 取执行体自报值（替身载荷 `{"error":"BACKEND_FAIL"}` 恰 21 字节），印证 `ToolExecutionService:975-977` 的取值优先级：**执行体声明值 > 载荷实际字节 > null**。

## 2. 应用层：幂等键三层短路（`TicketDraftService`）

| 层 | 实现位 | 语义 | 是否参与去重裁决 |
|---|---|---|---|
| L1 显式键 | `:99-101`（`requireExplicitKey`，`keySource=EXPLICIT`） | 调用方供键原样作 `draft_key`，跨窗口也去重 | ✅ |
| L2 派生键 | `:103`（`deriveDraftKey`，三段键 H24，`keySource=DERIVED`） | 缺省路径，窗口桶参与 | ✅ |
| L3 会话投影 | `:23-25` 注释明示 | 只补 `symptomSummary`/`faultCode` **内容** | ❌ 明确不参与 |

写入动作为单一原语：`:122` `return store.putIfAbsent(proposal);`——「重复即复用」在服务端由原语保证，不靠先查后写的竞态组合。

L3 为何不作锚，件内已给理由（会话身份刷新即变，用其去重会造出「同一用户重复建单」，与需求 R2 冲突）；纯业务键在窗口边界必然两行（KP23 既定语义）。

## 3. 库层：`uk_draft_key` 双面实测（`probe\h39-kp44-reconcile-transcript.txt`）

真连 MySQL **9.7.0-commercial** / `ai_db`，事务内完成后 `ROLLBACK`，全表零残留：

```
rowCountBefore = 0
sameKey.firstInsertRows = 1
sameKey.secondInsertRejected = true
   sqlState = 23000   errorCode = 1062
   msg = Duplicate entry 'KEY-PROBE-SAME' for key 'one_ticket_draft.uk_draft_key'
SIDE_A = PASSED（同键二写被 uk_draft_key 拒绝）
diffKey.insertRows = 1
SIDE_B = PASSED（异键照常写入，证明拒绝源于键冲突而非全面禁写）
rowCountInTx = 2   rolledBack = true   rowCountAfter = 0   NO_RESIDUE = true
elapsed_ms = 823
```

索引形态现读自 `DatabaseMetaData.getIndexInfo`（非 `information_schema` 估算值）：

| 索引名 | 唯一性 | 列 | 与 DDL 声明一致 |
|---|---|---|---|
| PRIMARY | UNIQUE | id | ✅ |
| `uk_draft_key` | UNIQUE | draft_key | ✅ |
| `uk_draft_id` | UNIQUE | draft_id | ✅ |
| `idx_user_status_created` | NON_UNIQUE | user_id, draft_status, created_at | ✅ |

列面 `declaredColumns=14 / actualColumns=14`，缺列集与多列集皆空，`RESULT=RECONCILE_OK`。

## 4. 手法替代（D85，须由用户知悉）

任务书 KP44 原要求「同键 1 行」并附「与**无唯一索引时 2 行**的对照」。做该对照需要建一张无唯一索引的表（或 `ALTER` 现表）——属 **L1 硬熔断**，本轮未获授权，故**未执行**。

替代手法：以「异键照常写入 1 行」（SIDE_B）作为反面。它证明的是「写入路径本身通畅、拒绝只源于键冲突」，而**不能**证明「若索引缺失则会落 2 行」这一因果命题。二者信息量不等价，特此登记：

- 已证：同键被拒 + 异键可写 + 回滚无残留；
- 未证（NOT RUN）：去掉 `uk_draft_key` 后同键是否真会产生 2 行。

若需补证，须授权建一张带同构列但无该唯一键的探针表（建议表名 `one_ticket_draft_nouk_probe`，用后即 `DROP`），或授权 `SHOW CREATE TABLE` 级别的只读复述——本轮两者均未做。

## 5. 指针

用例 `FI-03 / FI-11 / RP-22 / D52 迁移的 `D52SchemaReconcileGuardTest`（声明面）`；探针 `docs\temp_docs\D53\D53StructureReconcileProbe.java`、`probe\h39-kp44-reconcile-transcript.txt`；结构化载荷 `r01\fi-duplicate-response.json`。
