# T5 Schema 代际漂移留痕（D49 件 vs D53 件，逐行实测）

- 动因：`ToolDefinitionFactory.java:139` 注释指向本件，但该件在 D53 骨架内不存在（D83 悬空引用之一）。建本件即闭环该引用。
- 取证方式：两侧文件 `Get-FileHash` 现算 + 逐行 diff，非按注释推断。

| 侧 | 路径 | 字节 | SHA-256（现算） | 注释声称值 | 是否相等 |
|---|---|---|---|---|---|
| D53 | `D53/D53_TTLAFR/src/main/resources/tools/query_spare_stock.schema.json` | 1306 | `9124da3018e3e16cacbf431831329822460fd78bea03a3fadc07106e4900e4e2` | `FF26FBF2…95481`（L138） | **不等** |
| D49 | `D49/D49_ROQOSPI/src/main/resources/tools/query_spare_stock.schema.json` | 1310 | `d78d384dc821171050bf1c3b608752b04e0821263b567bae7d56720d28cb6e8d` | `D78D384D…CB6E8D`（L135-136） | **EQUAL** |

## 逐行差异（Compare-Object，SyncWindow 默认）

- D49 行数=26，D53 行数=26，字节差=-4
| 侧 | 行内容 |
|---|---|
| D53 | `"$id": "https://zl.d53/tools/query_spare_stock.schema.json",` |
| D53 | `"description": "T5 R2（授权②建模）：备件库存台账只读查询。partCode 与 deviceModel 二者必居其一（防全表枚举，LLM06 过度代理同闸）；数据源=one_spare_stock（H12 前缀令建表，KP9 快照实证）。availability 四态封闭 IN_STOCK/OUT_OF_STOCK/UNKNOWN/ST…` |
| D49 | `"$id": "https://zl.d49/tools/query_spare_stock.schema.json",` |
| D49 | `"description": "T5 R2（D49 授权②建模）：备件库存台账只读查询。partCode 与 deviceModel 二者必居其一（防全表枚举，LLM06 过度代理同闸）；数据源=one_spare_stock（H12 前缀令建表，KP9 快照实证）。availability 四态封闭 IN_STOCK/OUT_OF_STOCK/UNKNOW…` |

## 反证：把 D53 件的代际 token 回退后再算哈希
- 回退件（仅 `$id` 代际 token 还原）字节=1306，SHA-256=`86c717106101a6e0586f7a8fc8cd85b2903c8fc95f5833ffea6228cb94589927`
- 与 D49 实际哈希相等：**否 → 差异不止 `$id`，须继续逐行定位**
- 回退件与 D53 件字节差=0（`zl.d53`→`zl.d49` 为等长替换，故字节差应为 0）


## 2b. 双行回退全等验证（把「仅两行不同」这句注释证到底）

单行回退只能证差异不止 `$id`；须把注释点名的第二处（description 内代际 token）一并回退，
再看是否与 D49 件**逐字节全等**。全等即证明注释的「仅两行不同、删 4 字节 ASCII」是准确描述，
而不等则说明还有第三处未登记的差异。

| 回退层级 | 动作 | 字节 | SHA-256（现算） | 与 D49 件相等 |
|---|---|---|---|---|
| 0 | 未回退（D53 原件） | 1306 | `9124da3018e3e16cacbf431831329822460fd78bea03a3fadc07106e4900e4e2` | 否 |
| 1 | 仅 `$id`：`zl.d53` → `zl.d49` | 1306 | `86c717106101a6e0586f7a8fc8cd85b2903c8fc95f5833ffea6228cb94589927` | 否 |
| 2 | 再回退 description：`（授权②建模）` → `（D49 授权②建模）` | 1310 | `d78d384dc821171050bf1c3b608752b04e0821263b567bae7d56720d28cb6e8d` | **是 → 两行即全部差异，注释描述准确** |

- D49 件字节=1310，D53 件字节=1306，净差=4 字节（`D49 ` 含尾随空格共 4 个 ASCII，与注释所称「删 4 字节」一致）。
- 结论：注释 L141-143 关于**差异构成**的描述**成立**；注释 L138 关于 **D53 侧哈希值**的描述**不成立**（`FF26FBF2…95481` ≠ 实测）。
  即「差异是什么」写对了，「值是多少」写错了——本件据此把 D53 基线锁为现算值，注释值一律不用（KP53）。
## 3. 结论（本代只登记，不改注释）

- 注释 L138 的 SHA 前缀与盘上件不等 → 该注释**不可作为基线**；本代基线一律取本件现算值（KP53）。
- 修复动作落在 Q6 / A-31（H51 冻结面内），本代未执行，**未越界**。
