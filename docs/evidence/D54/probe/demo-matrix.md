# D54 演示开关矩阵（probe/demo-matrix）

任务书 §7.1 要求「演示必须显式注入开关」，本文件把每个开关的 yml 行号锚、缺省值、演示态取值、
不注入时会发生什么，逐项落定。**所有行号与缺省值取自 `application.yml` 实读，非记忆**。

## 1. 七项开关与派生参数

| 配置键 | yml 行号 | 环境变量 | 缺省值 | 演示态取值 | 不注入的后果（实测/机制） |
|---|---|---|---|---|---|
| `app.access.enabled` | L377 | `ACCESS_ENABLED` | `false` | `true` | 全套 access Bean 不装配 → 鉴权五态无法形成，端到端退化为「无鉴权调用」 |
| `app.ai.mode` | （`MockAiChatService` 条件装配） | `AI_MODE` | 以 yml 为准 | `mock` | `real` 需真模型密钥与费用，本代未授权 A-35 |
| `app.tool.kb-source` | L117 | `D54_TOOL_KB_SOURCE` | `corpus` | `corpus`（演示）/`rag_vector_store`（正式 RAG 链） | 取 `corpus` 时检索面 200 但**不等于 RAG 验收通过**；演示态 `ACCESS_ENABLED=true` + `corpus` 会打出显式 WARN |
| `app.tool.t3.enabled` | L259 | `D54_TOOL_T3_ENABLED` | `false` | `true` | 执行体判关 → `ToolOutcome.DISABLED`，链上该环不产生真实工具行为 |
| `app.tool.t4.enabled` | L261 | `TOOL_T4_ENABLED` | `false` | `true` | 同上（T4 键名无代际号，系 H12 命名令切换期结果，见 L253-255 注释，禁回改） |
| `app.tool.t5.enabled` | L263 | `TOOL_T5_ENABLED` | `false` | `true` | 同上 |
| `app.ticket.draft.enabled` | L285 | `TICKET_DRAFT_ENABLED` | `false` | `true` | 写面工具 `create_ticket_draft` 不生效，幂等链（D51 净新增）无法端到端复现 |

## 2. 参与但不需要演示注入的派生参数

| 配置键 | yml 行号 | 环境变量 | 缺省值 | 推导 |
|---|---|---|---|---|
| `app.tool.concurrency.max-inflight` | L274 | `TOOL_CONCURRENCY_MAX_IN_FLIGHT` | `4` | 与 `ToolExecutionService.MAX_TOOL_CALLS_PER_TURN` 同源；代码侧 `ToolConcurrencyGate.java:40` 的 `DEFAULT_MAX_IN_FLIGHT` 是**派生**而非法字面 4 |
| `app.tool.chain.max-wall-ms` | L276 | `TOOL_CHAIN_MAX_WALL_MS` | `29000` | `totalDeadline 60000 − modelTurnReservedMs 30000 = 30000` 可用，最坏可达组合 `3×R2(8000) + 1×R1(5000) = 29000`（L268-270 注释），账目继承 D45 冻结参数 |
| `app.ticket.approval.ttl-seconds` | L296 | `TICKET_APPROVAL_TTL_SECONDS` | `86400` | 过期为读时派生态，不落库（L289 注释） |
| `app.ticket.approval.audit-required` | L297 | `TICKET_APPROVAL_AUDIT_REQUIRED` | `true` | `true`=审计写失败即回滚裁决；`false`=显式降级仅 WARN（L290-291 注释，生产禁置 false） |
| `app.pgvector.enabled` | L304 | `PGVECTOR_ENABLED` | `true` | PG 面本代实测可达（见 `pg-password-key-audit.md`） |
| `app.hybrid.enabled` | L358 | `HYBRID_ENABLED` | `false`（**无 matchIfMissing**） | 关闭时 hybrid 全套 Bean 不装配 → 默认态探测 `keyword-index/stats` 得 `NoResourceFoundException` |

## 3. 三条硬提醒（任务书 §7.1 原文口径的实测印证）

1. **装配 ≠ 启用**：`ToolRegistry` 恒常装配 T3 Bean，开关唯一裁决在执行体（L252 注释）。
   故「Bean 存在」不能作为功能生效证据——本代据此拒绝以上下文切片冒充端到端。
2. **`max-wall-ms=0` 的语义是「闸不启用」**，不是「预算 0 全拒」（L271 注释）。反证此点须构造运行期取值，
   而 `static final int` 常量无法运行期反证 → 该类断言只能走配置注入路径。
3. **access 关闭时管理端点是放行而非拒绝**：`PgVectorController.java:41-46` 与
   `logback` 无关的 `L393` 注释「disabled 开发态零审计写入」指的是 `AdminAuditService`（d 系审计表），
   而 `one_ticket_approval_audit` 由 `TicketApprovalService` 自行写入，**不受该门禁**——
   实测默认态仍留下 `CONTEXT_MISSING` 两行（`db-snapshots.md` §7）。两套审计面职责不同，禁混用。

## 4. 演示起停命令（PowerShell）

```powershell
# 演示态（七开关显式注入）
$env:JAVA_HOME = 'D:\SoftwareInstall\JDK\JDK21'
$env:ACCESS_ENABLED = 'true'; $env:AI_MODE = 'mock'
$env:D54_TOOL_KB_SOURCE = 'corpus'
$env:D54_TOOL_T3_ENABLED = 'true'; $env:TOOL_T4_ENABLED = 'true'; $env:TOOL_T5_ENABLED = 'true'
$env:TICKET_DRAFT_ENABLED = 'true'
& 'D:\SoftwareInstall\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' -f 'E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml' `
  -pl 'D54_ToolCalling_SA' spring-boot:run --no-transfer-progress
```

```powershell
# 默认态反证（清开关，全部回落 yml 冒号后缺省值）
foreach ($k in 'ACCESS_ENABLED','AI_MODE','D54_TOOL_KB_SOURCE','D54_TOOL_T3_ENABLED',
        'TOOL_T4_ENABLED','TOOL_T5_ENABLED','TICKET_DRAFT_ENABLED') { Remove-Item "Env:$k" -ErrorAction SilentlyContinue }
```

```powershell
# 四要素验收（KP56）：日志锚 + 端口监听 + 响应码 + 库侧回读
Select-String -Path 'E:\AI\project\AI-Learning-one\M4-Java\logs\D54\boot-r01.out.txt' -Pattern 'Started D54SpringAiApplication|Tomcat started on port'
@(Get-NetTCPConnection -LocalPort 8080 -State Listen).Count
```

## 5. 现场状态

本轮取证结束时两个容器均已停止，`Get-NetTCPConnection -LocalPort 8080 -State Listen` = **0**。
演示态与默认态各留一份完整 stdout 日志（66,905B / 36,543B），不存在「只有结论没有日志」的环节。

---
产物依据：`application.yml` 实读（409 行 / 24,776B）、`D54-s21`（演示态）、`D54-s24/s25`（默认态）。
