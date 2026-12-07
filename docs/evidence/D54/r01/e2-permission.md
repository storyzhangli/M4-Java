# E2 无权限三态互异（KP58 / H54 身份面）——`PASS`

**结论**：鉴权五态在 HTTP 面**对外同码同文案**（防枚举成立），在**对内互异**（可审计、可归因）；
管理员与非管理员的差别确实存在，因此"有权 vs 无权"是可测的（D103 的阻塞前提已由夹具解除）。

## 1. 七跑逐条（同一端点 `POST /api/v1/ticket/drafts/D54E2EDRAFT0001/approve`）

| tag | 凭据形态 | HTTP | `code` | `msg` | 延迟 |
|---|---|---|---|---|---|
| `E2-no-header` | 无 `Authorization` 头 | 200 | 4030 | 认证缺失、无效或已过期，请携带有效 Bearer 凭据重试 | 730ms |
| `E2-bad-token` | `Bearer not-a-real-token-0000000000` | 200 | 4030 | 同上 | 38ms |
| `E2-expired-token` | 合法哈希但 `expires_at` 已过 | 200 | 4030 | 同上 | 20ms |
| `E2-disabled-token` | `enabled=0` 主体 | 200 | 4030 | 同上 | 10ms |
| `E2-non-bearer` | `Basic ZHVtbXk6ZHVtbXk=` 冒充 | 200 | 4030 | 同上 | 8ms |
| `E2-user-not-admin` | 合法 USER 主体 | 200 | 4030 | 同上 | 228ms |
| `E2-admin-ok` | 合法 ADMIN 主体 | 200 | **200** | `ok`，回执含 `auditId`/`draftId` | 96ms |

第 7 行与前 6 行的差别即"三态互异"的正向半边：`ACCESS_ENABLED=true` 时拦截真的在生效，
且放行路径能产出审计回执。原始行见 `e2-permission.jsonl`。

## 2. 对内原因码（日志面，非响应面）

同一批请求在 `AuthContextFilter` 的 WARN 行里留下四个互不相同的原因码：

```
reason=CREDENTIAL_MISSING   reason=CREDENTIAL_INVALID
reason=CREDENTIAL_EXPIRED   reason=CREDENTIAL_DISABLED
```

本轮测试运行日志实测频次：`CREDENTIAL_MISSING` 6、`CREDENTIAL_EXPIRED` 3、`CREDENTIAL_DISABLED` 3、`CREDENTIAL_INVALID` 2。
四值来自封闭枚举 `AccessDeniedException.Reason`（`AccessDeniedException.java:15-23`），由
`D54EndToEndNegativeTest#internalReasonsAreDistinctAndClosed`（NEG-15）锁定为「N 个内部原因 → 1 个对外码」的映射。

**这就是"防枚举"的正确形态**：客户端得不到任何区分信号，审计与运维日志仍保留完整区分度。

## 3. 一处与任务书不同的实测（新登记事实）

任务书 §11/`ResultCode` 语义暗示非管理员应落 `APPROVAL_UNAUTHORIZED(4031)`。实测 HTTP 面**落 4030**：

- 控制器 `TicketApprovalController#requireAdminActor` 先抛 `AccessDeniedException`；
- `AccessDeniedAdvice` 统一折成 `denyCode=4030`（`AccessProperties.java:20-43`）；
- `4031` 只在服务层 `TicketApprovalService#decide` 路径可达（HTTP 面被 advice 抢先）。

后果：4031 与 4030 在 HTTP 面**不可分辨**。这不影响"越权被拦"的结论，但影响"纵深防御各层是否真的各自生效"的可观测性
（`ResultCode` 注释里那条"为什么不与 HTTP 层的 4030 合并"的设计意图，在真容器上未兑现）。已登记为偏差，见验收报告 §5。

## 4. 凭据面合规核对（H60）

- 库内只存 `token_sha256` CHAR(64)（实测 9 列结构，无明文列）；
- 明文 token 只落 `docs\temp_docs\D54\auth\fixture-tokens.json`，属学习工程专用固定值；
- 处置与是否清理见 `fixture-disposition.md`，由用户决定，本代不删。
