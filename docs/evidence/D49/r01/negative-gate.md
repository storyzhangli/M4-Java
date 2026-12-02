# D49-R01 负向门禁件（negative-gate，NEG 十项映射）

| # | 门禁 | 载体 | 结果 |
|---|---|---|---|
| NEG-01 | T4 代码体零库存字段名 | D49NegativeGateTest#sparePartSourceCarriesNoStockSemantics（strip-comments 语义面） | 通过 |
| NEG-02 | EMPTY=手册未记载语义，禁表述无货/缺货/库存 0 | SparePartToolTest#emptyMeansManualSilenceNotStockConclusion + note 负向锚点 | 通过 |
| NEG-03 | T4 出参键面零库存键 | SparePartToolTest#corpusHitsCarryZeroStockSemantics（递归 key 收集） | 通过 |
| NEG-04 | 别名变体（availableStatus/freshnessTtl/isStale 等）禁入 T4 | NEG-01 词表 + C-06 校验 | 通过 |
| NEG-05 | DISABLED 显式回断，禁伪装 EMPTY | SparePartToolTest#disabledPrecedesEverything（TOOL_DISABLED+payload 零 EMPTY） | 通过 |
| NEG-06 | 源异常禁折叠 EMPTY | SparePartToolTest#backendFailureNeverFoldsToEmpty（BACKEND_FAIL+5000） | 通过 |
| NEG-07 | T4 Schema 键面无库存词 | D49NegativeGateTest#t4SchemaCarriesNoStockKeys | 通过 |
| NEG-08 | T4_DESCRIPTION 逐字=catalog（L5 防幻觉第一闸） | D49NegativeGateTest#t4DescriptionVerbatim | 通过 |
| NEG-09 | 5030 不进拒绝判定域/矩阵 | denyCode5030NotInMatrix + 144 格 csv 零 5030 | 通过 |
| NEG-10 | 诱饵表 java_demo.ai_m1_stock 零引用 | decoyTableNeverReferenced（main 树 walk） | 通过 |

## 语料侧反幻觉实证（D49-P0 实扫，本轮保持）

- corpus 3388B 内「库存/数量/价格/stock/price」=0 命中 → 任何「有货」结论必为幻觉；T4 的 REJECT 语义获实测背书。
- 笔记件（2548 行）通篇教真库存（"库存"405 次、T4=0 次）不知契约——本轮仅吸收四态分离/缓存新鲜度/模型不越过 Tool Result 三点，其 §五§七（真库存建模章节）禁照搬已登记。

## 元规则落地

- 注释与契约冲突以契约原文为准：ToolNames L9/L22 放大表述「T4 执行体禁止出现」已纠偏（Y-04 断言「T4（D49 实装」在册 + 「T3 不实装」清除）；若下轮再据此拒做 T4 即失败——本轮 T4/T5 双实装即为该门禁的运行证明。
- 串仓禁词自命中问题（D48 遗留）：本轮门禁词表改语义描述后，定义行不再计入违例（首跑误报 L42 javadoc 即此先例，已立 strip-comments 裁决）。
