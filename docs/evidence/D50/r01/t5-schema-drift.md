# D50-R01 T5 Schema 跨代差异溯源（P-1 结案证据）

编制时间：2026-12-03（Asia/Shanghai）　作用域：D50/D50_TSAID　关联条款：H22 / §3.3 C-05 / D25

## 1 问题

`D50ContractTest.schemaShasIdentical` 的 T5 断言写作 `d49ByteCompare=true, sha="d78d384d..."`，
把 D49 代哈希直接搬进 D50，实测 FAIL。首轮处置曾误判为"D50 侧内容漂移破坏冻结契约"，拟请用户裁决回灌 D49 字节——**该判断错误**，本件给出实测依据。

## 2 实测对照

| 项 | D49 件 | D50 件 | 口径 |
|---|---|---|---|
| 路径 | `D49\D49_ROQOSPI\src\main\resources\tool-schemas\t5_spare_stock.schema.json` | `D50\D50_TSAID\src\main\resources\tools\t5_spare_stock.schema.json` | 目录名跨代由 `tool-schemas` 改为 `tools` |
| 字节数 | 1310 B | 1306 B | `ReadAllBytes().Length` |
| SHA-256 | `d78d384d163e041cbea7708c649e03169aeefb9a026179363a99d51218520e7e` | `ff26fbf2c42d6efa474c8e94b1183f49924362d5698d1860691564f423b95481` | Get-FileHash |
| 行数 | 27 | 27 | `Get-Content` 计数 |
| 同名其余 4 件 | — | 与 D49 逐字节相等 | T1/T2/T3/T4 均未变 |

## 3 逐行差异（仅 2 行）

| 行号 | 字段 | D49 | D50 |
|---|---|---|---|
| 3 | `$id` | `https://zl.d49/t5_spare_stock.schema.json` | `https://zl.d50/t5_spare_stock.schema.json` |
| 5 | `description` | `备件库存查询工具输入契约（D49 授权②建模）` | `备件库存查询工具输入契约（授权②建模）` |

- `$id` 的 `zl.d49 → zl.d50` 是**代际归属标识，属迁移应然**，非约束变化。
- `description` 删除的是代际注记 `D49 `（4 字节 ASCII，与字节差 1310-1306=4 完全吻合）。
- **二者均不参与语义校验**，`required` / `properties` / `additionalProperties` / `pattern` / `minLength` / `maxLength` / `enum` / `anyOf` / `oneOf` 逐项一致。
- canonical JSON 归一化后：D49 `b578f5db95f9b8ec1959ec35847375f4985e3456e035e212bc3044070664677f`，D50 `5e1d05c09d0c08684b5e553b40f58668c7b6b9529b11be69c78775fc26034377`——差异仅由上述两行引入。

## 4 结论（三态）

1. **PASS**：T5 的 D50 哈希 `ff26fbf2...` 为正确锚，D49 哈希在 D50 模块**永不可能成立**，因其 `$id` 含 `zl.d49`。
2. **PASS**：冻结契约未被破坏。新增断言 `D50SchemaDescriptorGuardTest` 的 T5 跨代深度相等校验（剥离 `$id` 与 `description` 后比较）已实测通过，机器化证明"只有注记关键字变了、无约束漂移"。
3. **PASS**：H22 代际纯净的违规点是**注记与断言**，不是 Schema 本体。已改 `ToolNames` 注记（补 D49 ×3）、`D50ContractTest` 注释与 T5 期望哈希、`ToolDefinitionFactory` 注释。
4. 同族坑记录：D45 代锚 `docs/evidence/D45/r01/schemas/` 目录**只有 4 件、无 T5**，故 T5 的 `d45ByteCompare=ABSENT` 属正常，不得据此判漂移。

## 5 命令留痕（PowerShell 7）

```powershell
$old = 'E:\AI\project\AI-Learning-one\M4-Java\D49\D49_ROQOSPI\src\main\resources\tool-schemas\t5_spare_stock.schema.json'
$new = 'E:\AI\project\AI-Learning-one\M4-Java\D50\D50_TSAID\src\main\resources\tools\t5_spare_stock.schema.json'
(Get-FileHash $old -Algorithm SHA256).Hash; (Get-FileHash $new -Algorithm SHA256).Hash
Compare-Object (Get-Content $old) (Get-Content $new)   # 输出恰 4 行 = 2 行差异 × SideIndicator 两侧
```