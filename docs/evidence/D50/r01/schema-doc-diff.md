# Schema 与描述文档差异（D50 R01）

三处同源中的「Schema ↔ function-calling 描述」一致性取证。既有常驻断言在
`D50SchemaDescriptorGuardTest`（53 个测试类之一，30 件）。

## 五份 Schema 指纹（现算 sha256）

| 文件 | 字节 | sha256 |
|---|---|---|
| `get_device_status.schema.json` | 1020B | 06d3024fe1b6ce43233e6f770bd5da31fa5e9ff86cce4ee4a80f53d7c1004e28 |
| `query_maintenance_ticket.schema.json` | 1186B | 82eac28fbb2243656ecf4aacf869b8bba9cfcae42cdb8d5e28be3b65d7d9e8ff |
| `query_spare_part.schema.json` | 1017B | ab7ae9f37c497cc1c9b6e29ceb6375be282c0458e1b74b493a1e7966f4364ea2 |
| `query_spare_stock.schema.json` | 1306B | ff26fbf2c42d6efa474c8e94b1183f49924362d5698d1860691564f423b95481 |
| `search_fault_manual.schema.json` | 1403B | fd51cb5a84afce85f4734d822f74e300032974bebad567acac40d1c086246c27 |

## 与 D49 的漂移（T5 专项，结案）

`query_spare_stock.schema.json` 系自 D49 复制，逐行 diff 仅 **2 处**：L3 `$id`
（`zl.d49` → `zl.d50`）与 L5 `description`（删去前缀 `D49 `，4 字节）。canonical 哈希
`b578f5db…` vs 本代 `5e1d05c0…` 差异完全由这两行解释。全文见
`docs/evidence/D50/r01/t5-schema-drift.md`。

补充口径：D45 的 `schemas/` 目录只有 4 件（无 T5），故对 T5 的 `d45ByteCompare=ABSENT`
属**正常缺失**，不得记为 FAIL。

## 描述侧差异的结构性来源

`ToolDefinitionFactory` 内 5 个 `T*_SCHEMA_RESOURCE` 常量直指 `tools/<name>.schema.json`
（实测值逐字：`tools/get_device_status.schema.json` 等），`ToolDescriptor` 聚合该常量而非
复制路径串——因此「描述文档写的 Schema」与「运行时加载的 Schema」不存在第二书写位。
本代将执行侧的 `volatile Schema` 缓存字段清零（`d05` 锁定），双真值源风险已消除。

## 一致性由测试锁定的范围

| 断言 | 载体 | 状态 |
|---|---|---|
| Schema 资源在类路径真实存在 | `d09` | PASS |
| 描述符名与元数据 `toolName` 同源 | `d10` | PASS |
| 描述符名集与 `ToolNames` 全等且保序 | `d08` | PASS |
| Schema 内容等值（跨代） | `C04`（`verify/c04-schema-equality.json`） | PASS |
| 描述文本语义等价 | 人工复核 | **NOT PROVEN**（无机器锁，本代未造） |
