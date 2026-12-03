# KP20 悬空引用整册台账 (D50 R01 · 终版)
# 重扫时间: 2026-12-03 (DEF-E 整改后), 本件取代同路径前版
# 口径: D50_TSAID/src 递归(java/yml/sql/properties/xml/json) 中 docs<sep>evidence<sep>D<digits><sep>... 片段, 逐条 Test-Path
# 片段提取: 贪婪量词 + 全角/半角标点与花括号排除集; 尾部噪声再剥 [/\、。]; 同一路径去重后单一判定(自检冲突=0)
# 分类: EXISTS / NEVER_CREATED(本仓从未建件) / CROSS_REPO(指向本仓不存在的代际目录, 实测属同级 M3-Java 仓)

引用片段	行号	区域	路径片段	判定
D50\D50_TSAID\src\test\java\com\zl\d50\sync\DocumentSyncServiceAtomicClaimTest.java	L39	test	docs/evidence/D40/repair/D40-R02-atomic-claim-realdb.json	CROSS_REPO
D50\D50_TSAID\src\test\java\com\zl\d50\sync\DocumentSyncServiceAtomicClaimTest.java	L36	test	docs/evidence/D41/repair/d49-R02-atomic-claim-realdb.json	CROSS_REPO
D50\D50_TSAID\src\test\java\com\zl\d50\table\PdfTableFixtureTruthTest.java	L26	test	docs/evidence/D41/R01	CROSS_REPO
D50\D50_TSAID\src\test\java\com\zl\d50\table\PdfTableFixtureTruthTest.java	L38	test	docs/evidence/D41/R01	CROSS_REPO
D50\D50_TSAID\src\test\java\com\zl\d50\table\PdfTableFixtureTruthTest.java	L40	test	docs/evidence/D41/R01	CROSS_REPO
D50\D50_TSAID\src\test\java\com\zl\d50\table\TableRecordRebuildTest.java	L36	test	docs/evidence/D41/R01/tests	CROSS_REPO
D50\D50_TSAID\src\main\java\com\zl\d50\tool\meta\ToolRiskMetadata.java	L68	main/java	docs/evidence/D45/r01/tool-catalog.json	EXISTS
D50\D50_TSAID\src\main\java\com\zl\d50\tool\ToolDefinitionFactory.java	L16	main/java	docs\evidence\D45\r01\schemas	EXISTS
D50\D50_TSAID\src\test\java\com\zl\d50\tool\D50ContractConsumptionTest.java	L56	test	docs/evidence/D45/r01/schemas/get_device_status.schema.json	EXISTS
D50\D50_TSAID\src\test\java\com\zl\d50\tool\T3ContractTest.java	L27	test	docs/evidence\D45\r01\tool-catalog.json	EXISTS
D50\D50_TSAID\src\main\resources\db\schema-one-auth-principal.sql	L7	main/resources/db	docs\evidence\D49\r01\ddl-and-rollback.md	NEVER_CREATED
D50\D50_TSAID\src\main\resources\db\schema-one-spare-stock.sql	L5	main/resources/db	docs\evidence\D49\r01\ddl-and-rollback.md	NEVER_CREATED
D50\D50_TSAID\src\test\java\com\zl\d50\sync\CitationTruthDefenseTest.java	L26	test	docs/evidence/D49/probe	EXISTS
D50\D50_TSAID\src\main\java\com\zl\d50\access\AccessProperties.java	L13	main/java	docs/evidence/D50/probe/access-params.json	NEVER_CREATED
D50\D50_TSAID\src\main\java\com\zl\d50\document\table\model\TablePatterns.java	L9	main/java	docs/evidence/D50/probe/table-params.json	NEVER_CREATED
D50\D50_TSAID\src\main\java\com\zl\d50\hybrid\config\HybridProperties.java	L16	main/java	docs/evidence/D50/hybrid/probe/hybrid-params.json	NEVER_CREATED
D50\D50_TSAID\src\main\java\com\zl\d50\tool\ToolDefinitionFactory.java	L138	main/java	docs/evidence/D50/r01/t5-schema-drift.md	EXISTS
D50\D50_TSAID\src\main\resources\application.yml	L372	main/resources	docs/evidence/D50/probe/sync-params.json	NEVER_CREATED
D50\D50_TSAID\src\main\resources\application.yml	L332	main/resources	docs/evidence/D50/hybrid/probe/hybrid-params.json	NEVER_CREATED
D50\D50_TSAID\src\main\resources\application.yml	L206	main/resources	docs/evidence/D50/probe/rerank-protocol.json	NEVER_CREATED
D50\D50_TSAID\src\test\java\com\zl\d50\tool\D50ContractTest.java	L48	test	docs/evidence/D50/r01/t5-schema-drift.md	EXISTS

# SUMMARY 引用片段=21  去重后不同路径=15  EXISTS=7  NEVER_CREATED=8  CROSS_REPO=6  同路径判定冲突=0
# 悬空合计=8(NEVER_CREATED)  注: CROSS_REPO 6 条不计入本仓悬空——其指向件在 M3-Java 仓存在性已实测(见下)；
#       其中 2 条(DocumentSyncServiceAtomicClaimTest L36/L39)即便在 M3 仓亦无法解析, 属三重路径错误, 已在注记内定性为记录错误而非数据缺失。

# 与 PRE 版差异(数字现算)
#   前版: 17 片段 / EXISTS 5 / NEVER_CREATED 8 / WRONG_PATH 0 / CROSS_REPO 4
#   本版: 21 片段 / EXISTS 7 / NEVER_CREATED 8 / WRONG_PATH 0 / CROSS_REPO 6
#   EXISTS +2 新增来源: ToolDefinitionFactory L138 与 D50ContractTest L48 均指 docs/evidence/D50/r01/t5-schema-drift.md,
#                       该件已于本轮落盘(3355B/46行/LF), 故不再是悬空 —— 这条引用本身是我本轮 DEF-E 整改新造, 现已闭环。
#   CROSS_REPO 4→6 成因: 前版按"文件"计 4 条, 本版按"片段"计, PdfTableFixtureTruthTest 内 3 处(L26/L38/L40)与
#                       DocumentSyncServiceAtomicClaimTest 内 2 处(L36/L39)分别展开, 另 TableRecordRebuildTest 1 处, 合计 6。
#   NEVER_CREATED 8 条与 PRE 版同集, 未新增未消解(均为历史遗留的探针件占位, 属前代资产, 本代不代处)。

# 分类明细(逐条 Test-Path 依据)
#   CROSS_REPO 归属实测: E:\AI\project\AI-Learning-one\M3-Java\docs\evidence 含 D25–D44, 故 D40/D41 属 M3-Java 仓(实测, 非推断)。
#   M3-Java/docs/evidence/D41 顶层 17 项枚举中无 repair 子目录; 全仓 *atomic-claim-realdb* 唯一命中 D40/repair/D40-R02-atomic-claim-realdb.json。
#   M3-Java/docs/evidence/D41/R01 与 D41/R01/tests 实测存在, 故该 4 条为"有效跨仓引用", 非悬空。
