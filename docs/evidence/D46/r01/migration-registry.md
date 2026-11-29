# D46 R01 · P0b 测试迁移登记（20 类，实测基线确立）

日期：2026-11-29 ｜ 策略：KP1 定稿（case-sensitive `d45→d46`+`D45→D46` 双替换，源树只读）
工具：`docs/temp_docs/D46/d46_migrate-tests.ps1`（拒覆盖既有文件、逐类 @Test 计数）

## 逐类登记（迁移前 D45 @Test 数 → 迁移后 D46 实测 run 数，diff 全 0）

| # | 类（com.zl.d46.*） | @Test | 实测 run | 批 |
|---|---|---|---|---|
| 1 | sync.CitationDeletedClassificationTest | 5 | 5 | 1 |
| 2 | sync.CitationTruthDefenseTest | 5 | 5 | 1 |
| 3 | table.PdfTableFixtureTruthTest | 8 | 8 | 1 |
| 4 | table.TableCellTypingTest | 6 | 6 | 1 |
| 5 | table.TableRecordRebuildTest | 5 | 5 | 1 |
| 6 | table.TextTableExtractorTest | 6 | 6 | 1 |
| 7 | rag.orchestrator.RagOrchestratorRerankTest | 4 | 4 | 1 |
| 8 | rag.rerank.DashScopeRerankAdapterOfflineTest | 4 | 4 | 1 |
| 9 | rag.rerank.LocalLexicalRerankAdapterTest | 6 | 6 | 1 |
| 10 | rag.rerank.RerankExceptionClassifierTest | 4 | 4 | 1 |
| 11 | rag.rerank.RerankPortContractTest | 4 | 4 | 1 |
| 12 | sync.DocumentSyncServiceAtomicClaimTest | 6 | 6 | 1 |
| 13 | sync.DocumentSyncServiceStateMachineTest | 8 | 8 | 1 |
| 14 | sync.DxxSyncControllerConsistencyTest | 6 | 6 | 1 |
| 15 | sync.SyncOperationAndReasonCodeTest | 8 | 8 | 2 |
| 16 | sync.SyncRetryRunnerPipelineTest | 5 | 5 | 2 |
| 17 | service.RecoverStuckTasksScopeTest | 5 | 5 | 2 |
| 18 | sync.ReconciliationReportViewDriftSummaryTest | 3 | 3 | 2 |
| 19 | sync.FaultInjectingVectorStoreTest | 4 | 4 | 2 |
| 20 | sync.AdminAuditServiceTest | 3 | 3 | 2 |
| — | prompt.PromptTemplateControllerGuardTest（骨架已有） | 5 | 5 | — |
| — | web.OneVectorIndexControllerGuardTest（骨架已有） | 5 | 5 | — |

合计 22 类；批次小计：批1=77、批2=28、既有=10。

## 基线声明（实测，非沿用）

- 迁移前：10 run / 0 F / 0 E / 0 S（logs/D46/p0-baseline-10.log）
- test-compile：BUILD SUCCESS 一次通过（logs/D46/p0b-testcompile.log，零修复）
- 迁移后：**Tests run: 115, Failures: 0, Errors: 0, Skipped: 0, BUILD SUCCESS**
  （logs/D46/p0b-migrated-baseline.log，mvn 预算 2/5）
- 残留标识符：D46 src 全树 `d45|D45` case-sensitive = **0**（替换完整）
- D45 口径核对：任务书"全量 115"在本仓**恰好成立**——两 guard 骨架件已在树且计数并入。

## FIX-D46-001（O14 通道，迁移窗口内闭环）

- Verify 复现漂移：`fixture-truth.json` 清单行旧哈希 a5370ccf…（D45 代际值）vs 物理实值 40a021d0…（已 d46 化内容），DRIFT=1 条。
- `d46_gen-fixture-manifest.ps1 -Mode Write` 再生 → 复验 DRIFT=0，10 条目全对齐物理事实。
- 性质：清单修正（对物理哈希的如实登记），断言强度不减；运行侧证据=PdfTableFixtureTruthTest 8/8 绿。

## 未弱化声明

替换仅涉标识符代际（包名/类名/资源目录名/种子 ID 前缀/注释），断言表达式、数量、结构零改动（@Test 逐类等值 + 115/115 实证）；Javadoc 证据指针被机械改写为 D46 字样，**真实归档出处仍为 D45 代际文件**，映射以 probe/kp1-migration-audit.md 为准（防叙事歧义，非本次修改对象）。
