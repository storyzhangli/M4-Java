# D48 迁移登记表（KP1 产物，本轮实扫）

> 基线：D48 骨架 `src/test .java` = **0**（测试连坐第四次复发：D45=115 → D46=148 → D47=194 均未随骨架迁移）。
> 迁移源=D47 R03 交付态（`docs\evidence\D47\iteration_records\` 终账口径，仅语境引用，非 D48 基线断言——H8）。

## 1. 迁移文件清单（41 件，目录 `src\test\java\com\zl\d48\`）

| 包 | 文件 | 类型 |
|---|---|---|
| prompt | PromptTemplateControllerGuardTest | 迁移 |
| rag.orchestrator | RagOrchestratorRerankTest | 迁移 |
| rag.rerank | DashScopeRerankAdapterOfflineTest / LocalLexicalRerankAdapterTest / RerankExceptionClassifierTest / RerankPortContractTest | 迁移×4 |
| service | RecoverStuckTasksScopeTest | 迁移 |
| sync | AdminAuditServiceTest / CitationDeletedClassificationTest / CitationTruthDefenseTest / DocumentSyncServiceAtomicClaimTest / DocumentSyncServiceStateMachineTest / DxxSyncControllerConsistencyTest / FaultInjectingVectorStoreTest / ReconciliationReportViewDriftSummaryTest / SyncOperationAndReasonCodeTest / SyncRetryRunnerPipelineTest | 迁移×10 |
| table | PdfTableFixtureTruthTest / TableCellTypingTest / TableRecordRebuildTest / TextTableExtractorTest | 迁移×4 |
| tool | D48ContractConsumptionTest（由 D47ContractConsumptionTest 更名迁入）/ DeviceStatusSessionOwnershipTest / PermissionMatrixM1M10Test / R03FixVerificationTest / RagAuthContextPropagationTest / ToolAuditSamplesTest / ToolCallbackBoundaryGuardTest / ToolTestSupport / X1DeviceEmptyTest / X2InvalidArgsTest / X3PermissionMatrixReplayTest / X4NoToolCallTest / X5ExecutionFailureTest / X6LoopGuardTest / Z1FaultManualReuseTest / Z2FaultManualContractTest / Z3FaultManualAuthzSemanticsTest / Z4ChainRecordTest / Z5InjectionDefenseTest | 迁移×19 |
| web | OneVectorIndexControllerGuardTest | 迁移 |

测试资源：`application-test.yml`、`d48-*` PDF/MD 夹具 8 件、`d48-table-fixtures\FIXTURE-SHA256.txt` + `fixture-truth.json`。

## 2. 本轮新增（4 件）

`T3ContractTest`（C-01~06+EXT-3+装配面，7 例）｜`T3ExecutionTest`（D1/D4/H2/A-01~03/Y-01~03/06~09+store 容量，15 例）｜`T3BoundaryTest`（D9×2/D10/Y-04/05/05b/A-04/Y-10，8 例）｜`T3MatrixReplayTest`（72 格重放+DENY 真臂，2 例）。

合计 **45 个 .java**（test 目录实数），surefire 用例 **226**（run4 终验全绿，见 state §6）。

## 3. 替换面与保留面

1. 包名 `com.zl.d47` → `com.zl.d48`。
2. 路径：evidence `docs\evidence\D47` → `D48`；logs `logs\D47` → `D48`；模块目录 `D47\d47_ROFKRT` → `D48\D48_WOQADT`（Z1/Z3/Z5 源码自检路径逐文件核对）。
3. 夹具字面量 `d47-` 前缀 → `d48-`（含 PDF 名与 truth json 内容引用）。
4. **保留**：历史归因注释（D45/D46/D47 R01/R03 等字样）不替换——H4 冻结溯源；终态 NONCOMMENT `d47` 残留=0，注释归因 4 处合法保留。

## 4. 事故与修复留痕

- **PS 展平事故**：修复脚本用「嵌套 hashtable+数组」存替换对，迭代被展平致 `$p[0]`=字符串首字符，`Replace('r','e')` 级联毁损 ToolTestSupport/Z1/Z3/Z5 四文件。恢复=自 D47 源树重拷 + 替换管道字面量化。教训入 `D48-02 §6`。
- **X6 签名适配**：主码 execute 6 参化后 stub/verify 4 行加 `anyInt()`（合法签名演化，非断言弱化，登记于此）。
- **manifest 继承缺陷**：D48 骨架代际改名时 `FIXTURE-SHA256.txt` 的 fixture-truth 行漏同步（仍钉 D47 值）；本轮复算真值 `afc8299e0e247dca159eccf302a2b70f4ea256f562835ccada6454e9641ac07d` 修正。
