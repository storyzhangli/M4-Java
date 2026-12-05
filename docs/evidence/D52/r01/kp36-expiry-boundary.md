# KP36 过期边界判据留痕（D52）

## 配置真值

- `application.yml` 实测行（限 `app.ticket.approval` 块内）：``ttl-seconds: ${TICKET_APPROVAL_TTL_SECONDS:86400}``
- 全仓同名键 `ttl-seconds` 出现 **4** 处，其中 prompt cache 亦用该词（缺省 1800）。
  本判据必须限定命名空间取值，否则取到的是无关键——本轮取证脚本首跑即因此抓到 1800，已修。
- 换算：86400 秒 = 24 小时（86400 / 3600 = 24）
- 容器侧绑定实测：`D52ApprovalContextSliceTest` CS-05 断言环境值与属性类值同为 86400
- 时限唯一落点在配置文件，服务层与属性类源码内禁出现该字面量（`CS-07` 锁）。

## 边界语义（`TicketDraftStatus#isExpired`）

| 条件 | 判定 | 依据 |
|---|---|---|
| `now - createdAt < ttl` | 未过期 | 正常窗口 |
| `now - createdAt == ttl` | **已过期** | 闭区间取真：到点即失权，不留同刻可裁的歧义 |
| `now - createdAt > ttl` | 已过期 | 超窗 |
| `createdAt == null` | **已过期** | fail-closed：行存在但时间戳缺失时禁默认放行 |
| `ttl <= 0` | 抛 `IllegalArgumentException` | 非正时限属配置错误，须启动期暴露而非运行期静默失效 |
| `now == null` | 抛 `IllegalArgumentException` | 禁以挂钟兜底，时钟须由调用方显式供 |

## 派生态纪律

- 过期是**读时派生态**，不入库：`one_ticket_draft.draft_status` 封闭三值不含 EXPIRED，
  审计表的 `from_status` 记的是流转时的存储态（`PENDING_APPROVAL`），
  过期信息只体现在 `reason_code = DRAFT_EXPIRED`。
- 禁把 EXPIRED 写进列：否则需要定时任务改写行，与「过期由时钟派生」的模型冲突，
  且会让「未扫到的行」在库里显示为可裁决。

## 取证用例

- 纯函数侧：`D52ApprovalStatusTest`（恰好到点 / 差 1 秒 / 超 1 秒 / 空时间戳 / 非正时限）
- 服务侧：`D52ApprovalServiceTest`（过期拒绝且 DENIED 留痕、时限取自配置而非硬编码）
- 端点侧：`D52ApprovalApiTest` AP-06（对外给 4091 而非 4090，与重复裁决可分辨）
- 注：AP-06 的起始时刻必须由**真实** now 派生。API 层不注入时钟（时钟是服务端事实），
  若用固定常量造过期态，该用例的判定会随真实时间推移静默失真——本轮踩过并已修。