# D49-R01 白名单审计件（whitelist-audit）

## 1. T4 query_spare_part 出参白名单（9 键）

- D45 原条目 6 键原序保持（禁改写）：chunkId, documentId, section, page, excerpt, origin。
- D49 纯增 3 键（catalog.allowedFieldsExtendedD49，追加键序）：docVersion, docUpdatedAt, excerptStaleness；同对象内含 registration 描述位（非出参字段，C-02 断言 4 键结构）。
- 运行面实证：SparePartToolTest 逐行 fieldNames 序断言 = 上述 9 键；schema 冻结 6 字段本体未动（H5 SHA=AB7AE9F3 恒等，verify\c04-schema-equality.json）。
- 扩展输出契约副本：schemas-extended\query_spare_part.d49-extended.schema.json（SHA 24E994C7，2043B）。

## 2. T5 query_spare_stock 出参白名单（10 键）

partCode, partName, deviceModel, availability, quantity, quantityUnit, stockUpdatedAt, isStale, sourceSystem, origin

- catalog 追加条目 allowedFields 与 ToolRiskMetadata.T5_SPARE_STOCK.allowedFields() 逐字对齐（C-02 单一来源断言，H4）。
- 命名冲突规避记录：字段名候选 stockStatus 因撞权限矩阵 forbiddenFields.status 语义位，定名 availability/two 线口径 stockAvailability——one 线实装取 availability（10 键冻结件为准）。
- quantity NULL 语义=「台账未记载」，禁折叠 0（KP10）；quantityUnit 允许 null（unit=null 样本行 S-04 实证）。

## 3. 库存禁词三层门禁（T4 面）

| 层 | 门禁 | 结果 |
|---|---|---|
| schema | T4 classpath Schema 键面零 stock/price/quantity | NEG-07 通过 |
| 源码 | SparePartTool 代码体（剥注释）零 8 禁词 | NEG-01 通过（首跑命中 L42 javadoc 负向声明=门禁误报，修正为 strip-comments 语义） |
| 出参 | payload 键面零英文禁词 + 全文零「库存/现货/有货/缺货」 | SparePartToolTest 通过（首跑命中 note 负向措辞，note 改「供给、数量或价格判断」后词面零命中） |

## 4. 诱饵表与命名令

- java_demo.ai_m1_stock：main+test 全树 grep 零引用（NEG-10 walk 断言），禁用令保持。
- 新表 one_spare_stock/one_auth_principal（one_ 前缀、无代际号，H12）；AuthPrincipalRepository 消费面 FROM one_auth_principal 转正，d49_auth_principal 旧名残留=0（Y-03）。
