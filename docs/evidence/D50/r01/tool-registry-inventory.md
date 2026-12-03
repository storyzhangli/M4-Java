# 工具登记面台账（D50 R01 / H16）

## 三处同源的实际位点

| 面 | 载体 | 项数 | 实测说明 |
|---|---|---|---|
| 名字 | `com.zl.d50.tool.ToolNames` | 5 | 无 `all()` 方法（本代实测），故不可枚举，靠 `ToolDescriptor` 登记表提供 `names()` |
| Schema | `src/main/resources/tools/*.schema.json` | 5 | sha256 见下 |
| function-calling 描述 | `ToolDefinitionFactory.T{1..5}_DESCRIPTION` | 5 | 与 Schema 同文件系 `ToolDescriptor` 聚合，非第二真值源 |

`ToolDescriptor`（`meta/ToolDescriptor.java`，135 行）为 **record 聚合视图**，六组件：
`name / schemaResource / description / meta / enabledKey / argsType`。静态登记表 `BY_NAME` 在
构造期查重（L110 重复即 `IllegalStateException`），`all()` 保序 T1→T5，`of(未登记名)` 返回
**`null`**（L122–124，调用方须显式处理，禁静默兜底）。

## 五工具冻结实值（`ToolRiskMetadata` 位点与 deadline）

| 工具 | 元数据位点 | riskTier | deadlineMs |
|---|---|---|---|
| `get_device_status` | L33 | R1 | 5000 |
| `search_fault_manual` | L55 | R1 | 5000 |
| `query_maintenance_ticket` | L73 | R2 | 8000 |
| `query_spare_part` | L94 | R2 | 8000 |
| `query_spare_stock` | L111 | R2 | 8000 |
| `UNKNOWN_METADATA` | L127 | UNKNOWN | 5000 |

`of(String)` 分派在 L143–158，未注册名回落 `UNKNOWN_METADATA`（占位 `toolName="unknown"`）。
**注意两种回落语义不同**：描述符侧 `null`，元数据侧 `UNKNOWN` 实例——已由
`D50ConvergenceGuardTest#d12` 分别锁定。

## Schema 指纹（现算）

| 文件 | 字节 | sha256 |
|---|---|---|
| `get_device_status.schema.json` | 1020B | 06d3024fe1b6ce43233e6f770bd5da31fa5e9ff86cce4ee4a80f53d7c1004e28 |
| `query_maintenance_ticket.schema.json` | 1186B | 82eac28fbb2243656ecf4aacf869b8bba9cfcae42cdb8d5e28be3b65d7d9e8ff |
| `query_spare_part.schema.json` | 1017B | ab7ae9f37c497cc1c9b6e29ceb6375be282c0458e1b74b493a1e7966f4364ea2 |
| `query_spare_stock.schema.json` | 1306B | ff26fbf2c42d6efa474c8e94b1183f49924362d5698d1860691564f423b95481 |
| `search_fault_manual.schema.json` | 1403B | fd51cb5a84afce85f4734d822f74e300032974bebad567acac40d1c086246c27 |

## 装配面

`ToolRegistry`（116 行）暴露 5 个 `ToolCallback` Bean：`deviceStatusToolCallback`(L36)、
`faultManualSearchToolCallback`(L52)、`maintenanceTicketToolCallback`(L70)、
`sparePartToolCallback`(L87)、`spareStockToolCallback`(L106)。三态开关仅 T3/T4/T5 具备
（`ToolDescriptor.hasEnabledKey()`，T1/T2 用显式占位串 `ENABLED_KEY_NONE=""` 而非 null）。

## 机器锁

本件全部结论由 `D50ConvergenceGuardTest` 的 D-08～D-12 常驻断言锁定（回归即失效可见），
不再是一次性 grep 留痕。
