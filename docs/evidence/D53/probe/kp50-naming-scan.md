# KP50 记录件代际命名扫描（D53 实测）

## 1. `r01\audit-samples\` 件名分代统计

| 件名 | 字节 | 代际标识 | 归属 |
|---|---|---|---|
| d53-fi-arch-backend-fail-retried.json | 676 | d53 | 本代产出 |
| d53-fi-arch-chain-budget.json | 695 | d53 | 本代产出 |
| d53-fi-arch-double-fail.json | 709 | d53 | 本代产出 |
| d53-fi-arch-thrown.json | 704 | d53 | 本代产出 |
| d53-fi-archived-backend-fail.json | 709 | d53 | 本代产出 |
| d53-fi-backend-fail-retried.json | 698 | d53 | 本代产出 |
| d53-fi-chain-budget.json | 694 | d53 | 本代产出 |
| d53-fi-concurrency-denied.json | 695 | d53 | 本代产出 |
| d53-fi-double-fail.json | 707 | d53 | 本代产出 |
| d53-fi-thrown-exception.json | 712 | d53 | 本代产出 |
| d53-fi-timeout.json | 706 | d53 | 本代产出 |
| index.json | 210 | 无代际字样 | 迁移件历史产物（豁免并登记） |
| tool-call-d50-audit-denied.jsonl | 511 | d50 | 迁移件历史产物（豁免并登记） |
| tool-call-d50-audit-disabled.jsonl | 521 | d50 | 迁移件历史产物（豁免并登记） |
| tool-call-d50-audit-empty.jsonl | 510 | d50 | 迁移件历史产物（豁免并登记） |
| tool-call-d50-audit-invalid.jsonl | 518 | d50 | 迁移件历史产物（豁免并登记） |
| tool-call-d50-audit-success.jsonl | 509 | d50 | 迁移件历史产物（豁免并登记） |
| tool-call-d53-chain-budget.jsonl | 492 | d53 | 本代产出 |
| tool-call-d53-duplicate-response.jsonl | 505 | d53 | 本代产出 |
| tool-call-d53-offline.jsonl | 500 | d53 | 本代产出 |
| tool-call-d53-retry-sideeffect.jsonl | 472 | d53 | 本代产出 |
| tool-call-d53-throttle.jsonl | 484 | d53 | 本代产出 |
| tool-call-d53-timeout.jsonl | 500 | d53 | 本代产出 |

- 目录总件数 = 23；本代 `tool-call-d53-*.jsonl` = 6 件（任务书下限 4）。
- 非 d53 代际字样件 = 5 件，全部由**迁移自 D52 的测试**写入。

## 2. 本代新写六类内的前代字面量命中

- 命中 0 处（尺子：`d5[0-2]` 单引号与双引号两种字面量形态，扫六类全文）。

## 3. 判定与偏差

- 本代侧 **PASS**：样例件名含 `d53` 且由常量 `D53FaultInjectionTest.GEN` 拼装；键序回读断言与 `ToolAuditRecord.toOrderedMap()` 同源（22 键）。
- **偏差（本代新证）**：`tool-call-d50-audit-*.jsonl` 5 件落在 D53 目录内，代际字样仍为 `d50`。根因是前代把代际 token 写死在产件调用点，本代迁移替换面只覆盖包名/`$id`/证据目录，未覆盖该字面量 → 已登记（见状态件 §7），依 L0 **禁回写补造**，也不删（删等于抹证据）。
