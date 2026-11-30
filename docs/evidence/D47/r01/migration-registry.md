# D47 R01 测试迁移登记（D46→D47，32 类，逐类 @Test diff=0）

- 方法：`docs\temp_docs\D47\d47_migrate-tests.ps1`——前置映射 D46_RODQT→D47_ROFKRT，其后 d46→d47 / D46→D47 双大小写全替换（D46 迁移法继承）；dst 存在即拒写；产物内 d46/D46 残留断言=0（脚本内置 throw 级自检）。
- d45/D45 引用不参与替换（H4 契约溯源保留，如 D45 evidence 路径与 ``）。
- 弱化处理：**无**。断言、@Test 数、DisplayName 零删改。

| 类 | @Test | 类 | @Test |
|---|---|---|---|
| PromptTemplateControllerGuardTest | 5 | SyncOperationAndReasonCodeTest | 8 |
| RagOrchestratorRagRank(Rerank)Test | 4 | SyncRetryRunnerPipelineTest | 5 |
| DashScopeRerankAdapterOfflineTest | 4 | PdfTableFixtureTruthTest | 8 |
| LocalLexicalRerankAdapterTest | 6 | TableCellTypingTest | 6 |
| RerankExceptionClassifierTest | 4 | TableRecordRebuildTest | 5 |
| RerankPortContractTest | 4 | TextTableExtractorTest | 6 |
| RecoverStuckTasksScopeTest | 5 | D47ContractConsumptionTest | 5 |
| AdminAuditServiceTest | 3 | R03FixVerificationTest | 4 |
| CitationDeletedClassificationTest | 5 | ToolAuditSamplesTest | 1 |
| CitationTruthDefenseTest | 5 | ToolTestSupport(非测试) | 0 |
| DocumentSyncServiceAtomicClaimTest | 6 | X1DeviceEmptyTest | 3 |
| DocumentSyncServiceStateMachineTest | 8 | X2InvalidArgsTest | 7 |
| DxxSyncControllerConsistencyTest | 6 | X3PermissionMatrixReplayTest | 2 |
| FaultInjectingVectorStoreTest | 4 | X4NoToolCallTest | 1 |
| ReconciliationReportViewDriftSummaryTest | 3 | X5ExecutionFailureTest | 7 |
| （合计 31 测试类） | **148** | X6LoopGuardTest + web guard | 3+5 |

> 计数口径：31 个含 @Test 类合计 148，与 D46 终态逐类恒等；ToolTestSupport 为支撑类。

## FIX-D47-001（KP1 三清单断裂，授权通道修复）
- 现象：骨架期 `d47-table-fixtures\FIXTURE-SHA256.txt` 的 fixture-truth.json 行仍记 D46 时代哈希 40a021d0…，而 D47 truth 实际哈希 2c138b6a…（骨架生成时 truth 改名 d47-* 未回刷 manifest）。
- 影响：迁移后 `fixtureManifestIntegrity` 遍历 manifest **全部条目** 做 classpath 哈希比对，必然红灯。
- 处置：程序化重算该单一行（非手编、非弱化断言），复验 manifestEntries=10 / hashMismatch=0 / 物理名清单恒等。
- .gitattributes 同步补行：`D47/D47_ROFKRT/src/test/resources/d47-table-fixtures/** -text`（KP1 授权项）。
