# D49-R01 时效三元组报告（staleness-report）

## 1. 证据侧载体盘点（T4 手册摘录时效）

- document_chunk_index：updated_at / version / chunk_content_hash 列在册；knowledge_document.lifecycle_status=DEPRECATED 现存 14/18 行（chunk 32 / vector 7 行分布，D49-P0 实扫）。
- 裁决：T4 出参三元组 docVersion/docUpdatedAt/excerptStaleness 全部取自 DB 真值——fillStalenessFromDb 按 chunkId orderByDesc(version) LIMIT 1 + lifecycle 映射 ACTIVE/DEPRECATED/UNKNOWN；**禁写入时刻顶替**（C-08，SparePartToolTest stalenessTripleFromDbRows 以 2020-01-02 旧行断言原值透传）。
- corpus classpath 路无 DB 行：三元组如实 UNKNOWN（禁伪造 ACTIVE）；过期场景复用既有 CORPUS_DRIFT 语义（InvertedIndex:209），属证据侧非库存侧。

## 2. 库存侧新鲜度（T5）

- 判定式：STALE ⇔ Duration(stockUpdatedAt, now) > freshnessTtlMs；缺时间戳（missingTs）保守判 stale=true（S 系用例 S-03）。
- STALE 行为=覆盖 availability 展示位 + isStale=true，**outcome 仍 TOOL_OK**——ToolReasonCode 12 值无 freshness 位，禁为过期加码新码（两线实扫结论，one 线沿用）。
- 样本实证：seed 中「10 天前」行 → S-02 用例断言 isStale=true；TTL 86400000ms 样本 S-01 非过期。

## 3. 单位与类型权威

- 仓内单位权威=UnitTyping.NUMBER_UNIT + DIMENSION_SUFFIX（two 线实测口径沿用）：25x52x15 类值判 string/unit=null，库存 quantity 列型 int，unit 列可空。
- updated_at 仅存在于 d49_table_extract 列，未进任何既有视图——故 T5 新鲜度直接取 one_spare_stock.stock_updated_at，不经表格轨。

## 4. 风险与边界声明

- excerptStaleness 语义=「摘录对应的文档版本状态」，不是备件时效；T5 isStale=「台账记录新鲜度」——两侧禁混用（L5 反证臂 ARM-C 实证模型未混用：查不到如实回答）。
