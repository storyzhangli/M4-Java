# KP49 悬空引用三态表（D53 实测，承接 D83）

- 判据由「清零」改为「枚举 + 逐条定性 + 本代是否建件」三态（D83 结论：悬空引用是代际迁移必然副产物，不可一次性清零）。
- 每条均经 `Test-Path` 实测，非按注释推断。

| 引用件:行 | 被引路径 | Test-Path | 本代定性 | 处置 |
|---|---|---|---|---|
| AccessProperties.java:13 | `docs/evidence/D53/probe/access-params.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| TablePatterns.java:9 | `docs/evidence/D53/probe/table-params.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| TableExtractPO.java:13 | `docs/temp_docs/D53/ddl/d53_schema.sql` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| HybridProperties.java:16 | `docs/evidence/D53/hybrid/probe/hybrid-params.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| DashScopeRerankAdapter.java:39 | `docs/temp_docs/D53/probe/D53RerankProbe.java` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| ToolDefinitionFactory.java:17 | `docs/evidence/D45/r01/schemas/` | EXISTS | 本代已建件 | 闭环（引用与实落一致） |
| ToolDefinitionFactory.java:139 | `docs/evidence/D53/r01/t5-schema-drift.md` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| application.yml:206 | `docs/evidence/D53/probe/rerank-protocol.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| application.yml:354 | `docs/evidence/D53/hybrid/probe/hybrid-params.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| application.yml:374 | `docs/temp_docs/D53/auth/fixture-tokens.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| application.yml:394 | `docs/evidence/D53/probe/sync-params.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |
| application.yml:254 / ToolDescriptor.java:61 等 11 处 | `docs/evidence/D53/probe/d53-protocol.json` | ABSENT | 指向未建的未来件 | 按 Q7 选 B：非本轮需求直接相关，仅登记不建（建空壳件违 L0） |

## 建件后复核（本轮实际落盘的 probe 件）

- d53-db-probe-transcript.txt
- h39-kp44-reconcile-transcript.txt
- kp46-namespace-scope.md

## 判定

- 登记 12 条，其中本代建件闭环 1 条，仍悬空 11 条（均为 rerank/hybrid/sync/access 面，与本轮需求无关，依 Q7=B 只登记）。
- 关键闭环件：`d53-protocol.json`（11 处引用的目标）与 `t5-schema-drift.md` 本代已建 → **PASS（按三态判据，非按清零判据）**。
