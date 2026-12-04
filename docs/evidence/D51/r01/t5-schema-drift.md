# D51 T5 Schema 跨代漂移留痕（query_spare_stock）

生成时刻：2026-12-04 11:47:49｜作用域：`tools/query_spare_stock.schema.json` 单件｜HEAD `53c3036`

本件同时闭环两件事：任务书 §9.2 协议登记件里 T5 的 `anchorCheck=MISMATCH` 归因，以及骨架注释
`ToolDefinitionFactory.java:139` 指向本文件却长期不存在的悬空引用（实测 7 处悬空证据路径之一，本处有真实数据故落件，其余 6 处本代无实测对象不补）。

## 1. 三件（D49 / D50 / D51）实测台账

| 世代 | 路径 | 字节 | 行数 | SHA-256 | 来源 |
|---|---|---|---|---|---|
| D50 | `D50/D50_TSAID/src/main/resources/tools/query_spare_stock.schema.json` | 1306 | 27 | `FF26FBF2C42D6EFA474C8E94B1183F49924362D5698D1860691564F423B95481` | `Get-FileHash` 现算 |
| D51 | `D51/D51_WODAIK/src/main/resources/tools/query_spare_stock.schema.json` | 1306 | 27 | `65CFC068229BB095AB915809BAF92FA5146845BE6D4ADCAEFC83CC7CC08F7826` | `Get-FileHash` 现算 |
| D49 | 不在盘上（D45 冻结目录 `docs/evidence/D45/r01/schemas/` 实测仅 4 件，无本件） | 1310（注释记载） | 未测 | `D78D384D…CB6E8D`（注释记载，未现算） | 前代留痕，**不可作本代结论依据** |

统计口径：SHA 由 `Get-FileHash -Algorithm SHA256` 现算，行数按 LF 计数，字节按 `Get-Item.Length`。D49 行数值系转录前代注释，本代**无法确认**。

## 2. D50 ↔ D51 逐行比对（实测，按数组下标对齐）

27 行中**仅 1 行不同**，且为等长替换（净字节差 0）：

```
L3
  D50: "$id": "https://zl.d50/tools/query_spare_stock.schema.json",
  D51: "$id": "https://zl.d51/tools/query_spare_stock.schema.json",
```

`zl.d50` → `zl.d51` 两串同为 6 字符，替换后总长不变——这正是「字节恒等而 SHA 漂移」的成因。

## 3. 结论（偏差 D47）

1. **T5 在本代发生了内容漂移**，非"冻结面未动"。骨架提交 `53c3036` 的代际扁平化脚本把 `$id` 里的代际 token 改写，导致 SHA 变化而字节数不变。
2. 因此扫描件与交接档案里「五件字节恒等 ⇒ 冻结契约未漂移」这条推断**只在字节层成立**，SHA 层已被击穿。字节恒等不能作为内容未变的证据，反之亦然。
3. 另四件（T1/T2/T3/T4）的 `$id` 含 `zl.d45`，未被 `zl.d50 → zl.d51` 形态的替换规则命中，三方 SHA 逐字恒等（见 `probe/d51-protocol.json` 的 `d45ByteCompare=IDENTICAL`）。
4. 注释锚的三次错位史：原记 `D78D384D`（= D49 件哈希，代际迁移原样带入，对本件恒不成立）→ D50 期更正为 `FF26FBF2`（= D50 件哈希）→ **D51 权威值 `65CFC068`**。锚随世代漂移，但注释只在被点名时才改，故「注释锚」本身不可作为跨代常量。

## 4. 机器锁（不是靠本文件说明，而是靠断言锁死）

`D51ContractTest#schemaShasIdentical` 对 T5 采**双断言**，把「漂移性质」做成可复算证明：

```java
assertEquals("65cfc068229bb095ab915809baf92fa5146845be6d4adcaeffc83cc7cc08f7826",
        sha256Of(ToolDefinitionFactory.T5_SCHEMA_RESOURCE),
        "T5 本代件 SHA 与 D51 实测锚不符（本行只在件内容变动时红）");

assertEquals(
        "ff26fbf2c42d6efa474c8e94b1183f49924362d5698d1860691564f423b95481",
        sha256OfWithTokenRevert(ToolDefinitionFactory.T5_SCHEMA_RESOURCE, "zl.d51", "zl.d50"),
        "T5 反向还原代际 token 后必须恰等于 D50 基准");
```

`sha256OfWithTokenRevert` 内还断言 token 命中数 `> 0`——否则"还原"这个前提本身不成立，断言会退化成恒真。

判别力对比：裸比一个哈希只能说"变了"；双断言能说清"**只因代际 token 改写而变，且变前变后可互相复算**"。后者才排除掉"内容被误改"这一更危险的解释。

## 5. 校验语义影响面

`$id` 在 JSON Schema 中是 annotation 关键字，不参与任何 validation 判定；本件除 `$id` 外零差异，故**结构契约与校验行为零变化**。结构恒等另由 `D51SchemaDescriptorGuardTest` 的「忽略 `$id`/`description` 后深度相等」断言持续锁定。

## 6. 遗留

- 未把 T5 补进 D45 冻结目录（那是前代冻结件，补件即改前代留痕，属 L1 熔断，未授权）。
- D49 原件不在盘上，本文第 1 节的 D49 行是转录值而非实测值，已标注。
