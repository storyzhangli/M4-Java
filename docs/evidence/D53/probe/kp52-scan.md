# KP52 跨线禁表与占位符兜底扫描（D53 实测）

- 作用域口径：**SQL / DDL / 夹具面**（H52 只约束这三面）；主源码内既有的同名标识符属骨架既有物，不在本尺范围，另列。
- 读取方式：按字节 + ISO-8859-1 解码（夹具目录混有 PDF 二进制，严格 UTF-8 会抛 MalformedInputException）。

## 1. 禁表命中矩阵（三面）

| 禁词 | db/*.sql（11 件） | d53-table-fixtures（11 件） | 合计 |
|---|---|---|---|
| `two_ticket_draft` | 0 | 0 | 0 |
| `order_info` | 0 | 0 | 0 |
| `maintenance_ticket` | 0 | 0 | 0 |
| `ai_m1_stock` | 0 | 0 | 0 |

- 四面合计命中 = **0**（要求恒 0）。

## 2. 第二把尺：主源码面（仅登记，不参与 0 判定）
- `order_info`：2 次 / 2 件（骨架既有标识符与注释，非本代引入）
- `maintenance_ticket`：11 次 / 9 件（骨架既有标识符与注释，非本代引入）
- `two_ticket_draft`：0 次 / 0 件（骨架既有标识符与注释，非本代引入）

## 3. 无默认值占位符（fail-fast 面）

| 命中 |
|---|
| `ToolGuardConfigurer.java :: ${app.tool.chain.max-wall-ms}` |
| `VectorIndexSchedulingConfiguration.java :: ${app.vector-index.reconcile-cron}` |
| `TicketDraftService.java :: ${app.ticket.draft.window-seconds}` |

- Java 侧无默认值占位符共 3 处，全部在册白名单（`ToolGuardConfigurer` 链级预算 / `VectorIndexSchedulingConfiguration` cron / `TicketDraftService` 去重窗口）。
- 字符类必须含连字符：键名 `max-wall-ms`、`window-seconds`、`reconcile-cron` 皆带 `-`。本代首版漏写 `-` 导致恒 0 命中，是一次真实的尺子失效（已登记）。

## 4. 判定

- 禁表三面合计 0 → **PASS**；主源码面命中均为骨架既有物且零新增（RG-12 同步锁定）。
- 占位符兜底白名单 3 处未扩未缩 → **PASS**（H53）。
