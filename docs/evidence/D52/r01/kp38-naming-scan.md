# KP38 证据件与样例的代际命名扫描（D52）

- `audit-samples` 目录实测件数：6
- 件名仍含前代字面量（`d5x`）的件数：5

| 件名 | 判定 |
|---|---|
| tool-call-d50-audit-denied.jsonl | 沿用前代件名，属本代待推进项 |
| tool-call-d50-audit-disabled.jsonl | 沿用前代件名，属本代待推进项 |
| tool-call-d50-audit-empty.jsonl | 沿用前代件名，属本代待推进项 |
| tool-call-d50-audit-invalid.jsonl | 沿用前代件名，属本代待推进项 |
| tool-call-d50-audit-success.jsonl | 沿用前代件名，属本代待推进项 |

## JSON 内代际字面量

- 本代**新生成**的证据件内一律写 `d52`；上表所列件为前代留痕，按「证据只追加、禁覆盖前代件」纪律保留原名。
- 判据：新增样例件必须自带当代代际字面量，且与本仓当代代号一致。

## 本代自证

- 本代裁决留痕的可执行样例由 `D52ApprovalConcurrencyTest` CN-08 与 `D51NegativeGateTest` 审计面用例产生，
  写入 `one_ticket_approval_audit` 后即清理，不留业务数据；留痕转录见 `concurrency-approval.md`。