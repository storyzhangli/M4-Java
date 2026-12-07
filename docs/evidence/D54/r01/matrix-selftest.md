# D54 开关矩阵自证（matrix-selftest）

> 本代核心命题：**开关不开，端到端就是空话**。本文件用「同一份代码、不同开关取值」的真容器实测，
> 证明端到端结论只在演示态成立，并给出默认态的真实对外行为。所有数字来自实跑日志与 JSONL，未做推算。

## 1. 两轮容器实测

| 轮 | 脚本/驱动 | 开关来源 | 启动证据 | 留痕 |
|---|---|---|---|---|
| 演示态 R01 | `D54-s21-http-evidence.ps1` | 显式注入 7 项环境变量 | `Started D54SpringAiApplication in 8.566 seconds`、`Tomcat started on port 8080`、`Get-NetTCPConnection -LocalPort 8080 -State Listen` = 1 | `logs\D54\boot-r01.out.txt` 66,905B；`r01\e2e-http-transcript.jsonl` 9,416B / 24 次真 HTTP |
| 默认态第一轮 | `D54-s24-default-boot.ps1` | 全部清除（实测 7 项「本就未设」） | `Started D54SpringAiApplication in 9.552 seconds`，监听数 = 1 | `logs\D54\boot-r02-default.out.txt` 24,260B |
| 默认态第二轮（定版） | `D54-s25-default-boot2.ps1` | 同上 | `Started D54SpringAiApplication in 9.493 seconds`，监听数 = 1 | `logs\D54\boot-r03-default.out.txt` 36,543B；`r01\matrix-selftest.jsonl` 3,065B |

> **留痕说明（不掩盖）**：第一轮的 JSONL 被第二轮以 `WriteAllText` 覆盖（当前盘上 3,065B 即第二轮结果），
> 第一轮数据只存在于其启动日志中。原因：第二轮修正了第一轮的探测动词错误，判定以第二轮为准。已登记 D112。

## 2. 第一轮的两处夹具错（不是系统结论）

| 探测 | 现象 | 根因（取自第一轮日志的异常原文） | 处置 |
|---|---|---|---|
| `POST /api/v1/vector-store/stats` | `code=5000` | `HttpRequestMethodNotSupportedException: Request method 'POST' is not supported`——该端点是 **GET** | 第二轮改用 GET，得 200 |
| `POST /api/v1/vector-store/search` | `code=5000` | `HttpMediaTypeNotSupportedException: Content-Type 'application/x-www-form-urlencoded;charset=UTF-8' is not supported`——`Invoke-WebRequest` 无 body 时的默认内容类型 | 记为探测因素，不作系统判定 |
| `GET /api/v1/ticket/drafts/{id}/status` | `code=5000` | `NoResourceFoundException: No static resource api/v1/ticket/drafts/D54E2EDRAFT0001/status.`——该路径不存在（审批控制器只有 approve/reject 两端点） | 探测路径错 |
| `GET /api/v1/hybrid/keyword-index/stats` | `code=5000` | `NoResourceFoundException: No static resource api/v1/hybrid/keyword-index/stats.`——`HYBRID_ENABLED` 缺省 false，控制器未装配 | 属真实开关效应，保留为正向证据 |

**顺带的系统结论（第 5 个实例）**：`HttpRequestMethodNotSupportedException` / `NoResourceFoundException` / `HttpMediaTypeNotSupportedException`
三类框架异常一律被兜底 advice 折成 `5000 系统繁忙`，对外失去 405/404/415 的可辨识性。登记 D112 候选。

## 3. 默认态（全开关取 yml 缺省）逐条实测

| # | 探测 | 期望（任务书 §0.4/D102） | 实测 | 判定 |
|---|---|---|---|---|
| 1 | `GET /api/v1/ai/health` 无凭据 | 无拦截 | `http=200 code=200`，body 含 `"application":"D17_DHSA_MTDCA"`、`"mode":"mock"` | 与 D102 一致 |
| 2 | `GET /api/v1/documents` 无凭据 | 无拦截 | `http=200 code=200`，**直接带出真实文档数据**（`DOC-CNC-COOLING-001`…） | 与 D102 一致，且是敏感面裸奔的实证 |
| 3 | `GET /api/v1/vector-store/stats` 无凭据（受守卫端点） | 未明写 | `http=200 code=200`，返回真实表统计 | **推翻 D102 的笼统前提**：默认态「无拦截」蔓延到管理面 |
| 4 | `POST /api/v1/ticket/drafts/D54E2EDRAFT0001/approve` 无凭据 | 无拦截（D102 原文） | `http=200 code=4030`，文案「认证缺失、无效或已过期，请携带有效 Bearer 凭据重试」 | **推翻 D102**：审批入口不因开关关闭而裸奔 |
| 5 | `POST /api/v1/vector-store/search` 无凭据 | — | `code=5000`（探测内容类型错，见 §2） | NOT RUN，不作判定 |
| 6 | `GET /api/v1/ticket/drafts/{id}/status` | — | `code=5000`（路径不存在） | 探测错，不作判定 |
| 7 | `GET /api/v1/hybrid/keyword-index/stats` | 开关关则端点不存在 | `code=5000` + `NoResourceFoundException` | 与开关缺省一致（正向证据） |

## 4. 机制根因（代码位，非推断）

```java
// PgVectorController.java:40-46  —— 读面/表面：未启用即跳过（fail-open）
/** enabled 时要求服务端 ADMIN 身份；disabled 零差异跳过（无上下文 fail-closed 抛 4030）。 */
private void requireAdmin() {
    AccessPolicyService policy = accessPolicyProvider.getIfAvailable();
    if (policy != null) {
        policy.requireAdmin(policy.requireCurrent());
    }
}
```

```java
// TicketApprovalController.java:107-114 —— 审批面：刻意反向分支（fail-closed）
private AuthContext requireAdminActor(String draftId, ApprovalAction action) {
    AccessPolicyService policy = accessPolicyProvider.getIfAvailable();
    if (policy == null) {
        // 与本仓读面/表面「未启用即跳过」相反的刻意分支：无权限体系即无认证主体，禁放行
        approvalService.recordAuthDenied(draftId, action, null,
                TicketApprovalService.REASON_CONTEXT_MISSING);
        throw new AccessDeniedException(AccessDeniedException.Reason.CONTEXT_MISSING);
    }
```

开关缺省值锚：`application.yml:377` → `enabled: ${ACCESS_ENABLED:false}`。

**库侧独立佐证**（不依赖 HTTP 码）：`one_ticket_approval_audit` 中 `id=202,203` 两行
`reason_code=CONTEXT_MISSING`、`actor_user_id=ANONYMOUS`、`actor_role=NONE`，即默认态无凭据审批留下的留痕
（回读见 `r01\verify\db-snapshots.md` §7）。

## 5. 受守卫面的真实宽度（v3 尺子定版，见 `verify/catalog-reconcile.md` §2）

| 项 | 值 |
|---|---|
| 受管理守卫端点 | **24 / 59**（端点体直调 4，经私有守卫方法 20；其中含路径变量 9） |
| 默认态行为 | 除审批 2 端点 fail-closed 外，其余 **22 个管理面在 `ACCESS_ENABLED=false` 下一律放行** |
| 部署含义 | 「默认安全」不成立：默认态 = 管理面无守卫 + 业务读面无鉴权；唯审批链自带 fail-closed |

## 6. 演示态 24 次真 HTTP 的六项结论（`e2e-http-transcript.jsonl`）

| 结论 | 证据形态 |
|---|---|
| 鉴权五态对外同码同文案（防枚举成立） | 缺失/无效/过期/禁用/越权均 `200 + 4030 + 同一文案` |
| 非管理员批准对外是 4030 而非 4031 | 控制器 `requireAdminActor` 先抛 `AccessDeniedException`，advice 折成 4030；`APPROVAL_UNAUTHORIZED(4031)` 仅服务层 `decide()` 可达 → HTTP 面不可达 |
| 客户端自报身份被构造性忽略 | 请求体塞 `{"role":"ADMIN","actorUserId":"someoneElse"}`，审计行仍记 `actor_user_id=d54e2eUser / actor_role=USER / DENIED / ADMIN_REQUIRED`（端点零 `@RequestBody`） |
| 重复裁决终态不被改写 | 草稿 0003 连发 approve/approve/reject → 1 个 ALLOWED + 2 个 ALREADY_DECIDED，行数恒定，终态未变 |
| 幂等键唯一 | `one_ticket_draft` 的 `uk_draft_key` + 同键复跑行数不增 |
| 审计 id 形态 | `AA-` + 32 位 hex = **35 字符**（先前假设 40 作废） |

## 7. 判定汇总

| 项 | 判定 |
|---|---|
| 开关矩阵自证（KP63） | **PASS**（真容器、真监听、真回读三要素齐；含对任务书前提的两处推翻） |
| 默认态「无拦截」的完整刻画 | **PASS**（管理面 fail-open 与审批面 fail-closed 分层，代码位 + 库侧双向证据） |
| 三类框架异常的可辨识性 | **FAIL（缺陷）**，已入报告缺陷节，本代不改行为（越界），仅登记 |

---
产物：`D54-s24` / `D54-s25` 实跑留痕 + `D54-s31` 库侧回读；行尾 LF、无 BOM。
