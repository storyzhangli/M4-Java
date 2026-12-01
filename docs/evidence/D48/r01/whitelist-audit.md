# D48 字段白名单审计（§8 硬交付，D5 裁决落码）

> 基准：D45 `tool-catalog.json` T3 条目 `allowedFields` **11 项**（本轮从证据件实读，非记忆值）。
> 定性三态：**DTO 支撑**（`FaultTicketCandidate` record 组件，9 项中 8 项）／**派生**／**双源缺省**。

| # | 字段 | 定性 | 符号支撑（实测） |
|---|---|---|---|
| 1 | symptomSummary | DTO 支撑 | record 组件，`@NotBlank @Size(500)` |
| 2 | ticketCategory | DTO 支撑 | `TicketCategory` 枚举 7 值（ELECTRICAL/MECHANICAL/COOLING/CONTROL/SENSOR/SAFETY/UNKNOWN） |
| 3 | deviceModel | DTO 支撑 | record 组件，`@Size(128)` |
| 4 | faultCode | DTO 支撑 | record 组件，`@Size(64)` |
| 5 | observedSymptoms | DTO 支撑 | `List<String>` |
| 6 | missingInformation | DTO 支撑（双角色） | `List<String>`；兼 D5 置信度缺省标注写入位 |
| 7 | uncertaintyNote | DTO 支撑 | `@Size(1000)`；Y-07 内容脱敏落点 |
| 8 | candidateStatus | DTO 支撑 | `CandidateStatus{CANDIDATE,NEEDS_CLARIFICATION}` |
| 9 | confidenceLevel | **双源派生** | 候选 DTO **无**该组件；源自 `ClarificationService.resolveLevel()`→`ConfidenceLevel`；不可得=显式缺省 + missingInformation 标注，**禁假 HIGH**（用例 Y-08/D5） |
| 10 | sourceType | DTO 支撑 | `InformationSource{USER_STATED,SESSION_INFERRED,MODEL_INFERRED}` |
| 11 | origin | **常量派生** | 恒 `CANDIDATE_PROJECTION`（H7 反冒充位） |

**候选 DTO 9 组件 vs 白名单 11 项落差结论**：9 组件全部在列（1–8,10）；缺口 2 项=confidenceLevel（双源）+origin（常量），**无凑数假字段**。

## 并置结构位（allowedFields 之外的契约允许声明位，D4 裁决）

| 键 | 值/语义 | 锚 |
|---|---|---|
| ticketRef | `CAND-`+sha256(symptomSummary\|deviceModel\|faultCode 规范化)前 12hex，仅本会话寻址 | 用例 D4（确定性/形态/碰撞三断言） |
| ticketRefType | 恒 `SESSION_PROJECTION`（禁称 ticketId） | 出参 L233/L243（R02 修后行号） |
| projectionType | `SESSION_CANDIDATES`（列表）/ `TICKET_REF`（详情） | 出参 L216/L231（R02 修后行号） |
| formalTicket | 恒 `false`（H7 反冒充声明位：候选投影非正式工单，随详情/列表条目双出） | 出参 L234/L244 |
| truncated | 列表视图显式截断位（命中数 > MAX_VIEW_ITEMS=20 时 `true`，保留最新 20 条，禁静默丢尾） | 计算 L206 / 出参 L217 |
| resultCount / reason / note | 信封位（EMPTY 四 reason 区分） | Y-01/Y-02 用例 |

## 出参禁出面（Y-09 用例锁）

`order_info` 列名、`tenantId`、`ownerId`、`sessionId`、联系方式类字段——投影 JSON **零命中**（用例断言负集合）。

## 口径漂移登记

1. 任务书 D5 文本称 `ConfidenceLevel{HIGH,MEDIUM,LOW}`；本轮实测枚举 **仅 {HIGH,MEDIUM}**（无 LOW）。裁决不变（缺省策略与枚举面值无关），差异如实登记。
2. Y-07 任务书措辞预设 `LogMaskingUtils` 具备身份证/手机号内容 pattern；实测该类为**字段名掩码**实例件，无此能力——脱敏由 `MaintenanceTicketTool.mask`（ID_CARD 先于 MOBILE 防交叉吞并）自持落地，口径漂移登记协议件。
