# E5 重复请求与幂等（KP61 / H58）——`PASS`（库侧）+ `NOT RUN`（`idempotentHit` 字段位）

**结论**：幂等的**库侧一半**在真 MySQL + 真 HTTP 上成立——同键不增行、重复裁决只有一个生效、
并发四线程仍只落一条 `ALLOWED`。H58 的**响应字段位一半**（第二次返回 `idempotentHit=true`）在 HTTP 面取不到，
因为该字段属建单工具 `create_ticket_draft` 的回执，而建单只能由模型发起（同 E1/E4 的机制阻塞）。

## 1. 真库前后各查一次（原始 SQL 留档见 `e5-idempotency.jsonl` 与 `verify\db-snapshots.md`）

取证前基线：`one_ticket_draft` 由夹具建 3 行（`D54E2EDRAFT0001/2/3`），全部 `PENDING_APPROVAL`。

| tag | 请求 | `code` | 该 `draft_id` 行数 | 审计新增 | 库侧终态 |
|---|---|---|---|---|---|
| `E5-approve-1st` | `POST .../D54E2EDRAFT0003/approve` | 200 | 1（恒） | 1（`ALLOWED`） | `APPROVED` |
| `E5-approve-2nd` | 同一请求原样重发 | 4090 | 1（恒） | 1（`DENIED/ALREADY_DECIDED`） | `APPROVED`（未被改写） |
| `E5-then-reject` | 再发 `reject` | 4090 | 1（恒） | 1（`DENIED/ALREADY_DECIDED`） | `APPROVED`（终态单向） |

三次调用后 `one_ticket_draft` 全表行数恒为 3，`created_at` 未被任何一次请求覆盖 ✓（H58 的"未改写"要素成立）。

## 2. 唯一约束的机器证明（不是"看起来没重复"）

| 用例 | 断言 | 实测 |
|---|---|---|
| IDM-01 | 同 `draft_key` 二次 INSERT 被拒 | 抛 `DuplicateKeyException`，该键行数仍 1，索引 `uk_draft_key` |
| IDM-02 | 同 `draft_id` 二次 INSERT 被拒 | 同上，索引 `uk_draft_id` |
| IDM-06 | `audit_id` 全局唯一 | `uk_approval_audit_id` 生效，本代各行互不相同，形态 `AA-` + 32 位 hex（长 35） |
| IDM-10 | 四线程并发批准同一草稿 | `ALLOWED` 恰 1 次，其余 3 次为 `ALREADY_DECIDED`/`4090`，走真库 CAS 而非内存计数 |

夹具 `.sql` 原样复跑也被 `one_auth_principal.PRIMARY` 以 `sqlState 23000` 拒绝（见 `probe\fixture-seed-transcript.txt`），
库级唯一约束由此二次独立证明。

## 3. 与 H58 原文的差异（必须写明，不得含糊）

H58 要求「同键两次请求后 `one_ticket_draft` 该 `draft_key` 行数恒 1……**第二次响应须带 `idempotentHit=true`**
（`TicketDraftRecord.java:22` 字段位）」。本代实测：

- 前半句 **PASS**（§1 §2，真库 SQL 现算）；
- 后半句 **NOT RUN**：HTTP 面上没有任何端点会返回 `idempotentHit`。
  该字段由 T6 建单工具产出，而工具在 mock 态不被选择、在 HTTP 面无直调入口（同 `e4-tool-fail.md` §1 的三项探测）。

所以本件整体记 `PASS`（库侧）与 `NOT RUN`（字段位）两条并列，禁合并成一条 PASS 冒充完整覆盖。

## 4. 遗留

`draft_key` 的**窗口桶**语义（`windowBucket` 参与键计算）在本代未被端到端触碰——它同样位于 T6 内部。
若要端到端验证窗口去重，需要 A-35 授权，或你解禁"仅测试 profile 的工具直调入口"。
