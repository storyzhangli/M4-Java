# Human-in-the-Loop 人工审批与审计

## 1. 技术基线与设计目标

### 1.1 技术基线

| 组件            | 指定版本                                   |
| --------------- | ------------------------------------------ |
| JDK             | 21                                         |
| Spring Boot     | 3.5.16                                     |
| Spring Security | 使用 Spring Boot 3.5.16 依赖管理的兼容版本 |
| Spring AI       | 1.1.8                                      |
| PostgreSQL      | 18.7                                       |
| pgvector        | 0.8.7                                      |
| Maven           | 3.9.16                                     |
| MyBatis-Plus    | 3.5.17                                     |

本文以 Servlet + Spring MVC 为应用架构，审批 API 由 Spring Security 保护，数据库使用 PostgreSQL，持久化访问使用 MyBatis-Plus。

### 1.2 核心设计原则

HITL（Human-in-the-Loop）是指在自动化流程中，为特定高风险决策或操作引入真实的人类确认、审批或接管。

核心原则：

1. 模型只能提出操作意图，不能赋予自己执行权限。
2. 审批人必须通过真实身份认证。
3. 审批权限由服务端根据用户、组织、租户、资源和操作类型判断。
4. 审批通过的对象是不可随意修改的一份具体操作快照。
5. 执行时必须再次检查审批状态、有效期、执行权限和资源状态。
6. 审批、执行和审计必须能够通过持久化记录关联追溯。
7. 已批准不等于已经执行，已执行也不能通过修改审批状态实现业务回滚。

**模型提出请求 ≠ 用户确认 ≠ 审批通过 ≠ 业务执行成功。**

### 1.3 自动化与人工介入的区别

| 模式       | 含义                                         | 是否需要人工参与 |
| ---------- | -------------------------------------------- | ---------------- |
| 自动化执行 | 系统根据规则直接执行低风险操作               | 不一定           |
| 人工确认   | 用户确认本次具体操作是否继续                 | 需要确认         |
| 人工审批   | 具备审批权限的人员审核并作出批准或拒绝决定   | 必须             |
| 人工接管   | 自动化流程暂停，由人工直接处理异常或复杂业务 | 必须             |

人工确认和人工审批并不完全相同：

- 人工确认主要表达用户是否同意某次操作。
- 人工审批还需要校验审批人的身份、权限、审批范围、职责分离和审批规则。

例如，普通用户确认自己要删除设备，不代表他有权删除该设备。最终仍然需要服务端权限检查。

### 1.4 操作风险分级

| 风险等级     | 操作示例                                 | 建议控制                               |
| ------------ | ---------------------------------------- | -------------------------------------- |
| 只读         | 查询工单、查询设备状态                   | 身份认证、资源权限                     |
| 低风险写入   | 保存个人草稿、修改非关键备注             | 身份认证、权限、幂等                   |
| 高风险写入   | 修改设备配置、删除设备、扣减库存         | 人工审批、权限复核、内容绑定、审计     |
| 特别高风险   | 大额资金操作、关键生产设备停机、批量删除 | 强身份验证、双人审批、审批链、风险规则 |
| 禁止自动执行 | 法律或组织制度明确要求人工处理的操作     | 不向模型开放可直接执行的工具           |

风险等级应由业务策略决定，而不是由模型自行判断。

---

## 2. Spring AI 1.1.8 中的 HITL 边界

### 2.1 Spring AI 能做什么

Spring AI 1.1.8 提供 Tool Calling 能力，包括：

- 使用 `@Tool` 声明工具。
- 使用 `@ToolParam` 描述参数。
- 通过 `ToolContext` 向工具传递非模型上下文。
- 通过 ToolCallback 等机制注册和执行工具。

`ToolContext` 可以携带用户 ID、租户 ID 等应用上下文，并且这些数据不会作为模型生成的工具参数发送给模型。它适合传递由服务端建立的可信上下文。

官方 API：

- `ToolContext` | 工具上下文 API：[完整 URL](https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html)
- `org.springframework.ai.tool.annotation` | Spring AI 工具注解包：[完整 URL](https://docs.spring.io/spring-ai/docs/1.1.x/api/org/springframework/ai/tool/annotation/package-summary.html)

### 2.2 Spring AI 1.1.8 不应被误认为具有原生审批工作流

需要特别区分版本：

Spring AI 当前文档中的 `@Tool(requiresConfirmation = true)`、`ToolCallConfirmationPolicy`、`ToolCallConfirmationRequiredException` 等原生工具确认机制，官方标注为 **Spring AI 2.1.0 才提供**。

不能在 Spring AI 1.1.8 项目中直接照搬这些 API。

参考：

- Tool Call Confirmation | 工具调用人工确认机制：[完整 URL](https://docs.spring.io/spring-ai/reference/api/tools/tool-call-confirmation.html)

因此，Spring AI 1.1.8 项目需要自行实现：

1. 模型提出工具调用。
2. 应用执行参数、身份和权限校验。
3. 应用创建持久化审批记录。
4. 向真实用户展示审批内容。
5. 用户通过独立审批 API 批准或拒绝。
6. 应用执行服务读取审批记录并执行。
7. 应用持久化执行结果和审计记录。

这套流程属于**业务应用自行实现的审批机制**，不是 Spring AI 1.1.8 自动提供的能力。

### 2.3 推荐工具边界

不建议向模型暴露以下工具：

```java
@Tool(description = "批准某条审批")
public String approve(String approvalId) {
    // 不应该允许模型直接批准
}
```

模型可能根据上下文构造 `approvalId`，但它不是审批主体，也没有审批权限。

推荐只向模型暴露申请入口：

```java
@Component
public class TicketDraftTools {

    private final TicketDraftApplicationService draftService;

    public TicketDraftTools(TicketDraftApplicationService draftService) {
        this.draftService = draftService;
    }

    @Tool(description = """
        根据用户提供的设备故障信息创建工单草稿。
        该操作只创建待审批申请，不会批准或执行高风险操作。
        """)
    public CreateDraftResult createTicketDraft(
            @ToolParam(description = "设备编号") String deviceId,
            @ToolParam(description = "故障描述") String faultDescription,
            ToolContext toolContext) {

        // actor 必须来自服务端建立的可信上下文。
        // 不能从模型参数中接收 requesterId、role、tenantId。
        TrustedActor actor = TrustedActor.from(toolContext);

        return draftService.createDraft(
                actor,
                new CreateDraftCommand(deviceId, faultDescription)
        );
    }
}
```

注意：

- `TrustedActor.from(...)` 是业务应用自行实现的辅助方法，不是 Spring AI API。
- `CreateDraftResult`、`CreateDraftCommand` 也是业务应用 DTO。
- 工具只能申请创建草稿，不能直接批准或执行。
- ToolContext 中的身份数据必须由服务端生成，不能把模型输入复制进去作为可信身份。

---

## 3. 完整 HITL 执行时序

### 3.1 角色职责

| 参与方      | 职责                                 | 禁止事项                         |
| ----------- | ------------------------------------ | -------------------------------- |
| 模型        | 分析需求、提出工具调用               | 不能伪造审批身份、批准审批       |
| Tool 适配层 | 参数校验、提取可信上下文、创建申请   | 不直接执行未经审批的高风险操作   |
| 业务服务    | 业务校验、生成审批快照、执行状态控制 | 不信任模型提供的权限信息         |
| 请求人      | 发起操作申请                         | 不能通过修改请求参数冒充审批人   |
| 审批人      | 审查具体操作并批准或拒绝             | 不能超越自己的审批范围           |
| 执行服务    | 再次检查审批并执行                   | 不能跳过审批状态和有效期检查     |
| 审计服务    | 记录申请、审批、撤销、执行等事件     | 不能允许普通业务请求覆盖审计历史 |

### 3.2 完整时序图

```mermaid
sequenceDiagram
    autonumber
    participant U as 请求人
    participant AI as Spring AI 1.1.8
    participant T as Tool 适配层
    participant S as 业务服务
    participant DB as PostgreSQL
    participant A as 审批人
    participant SEC as Spring Security
    participant E as 执行服务
    participant AUD as 审计服务

    U->>AI: 提出设备维修需求
    AI->>T: createTicketDraft Tool Call
    T->>T: 参数校验
    T->>S: 携带可信请求人身份
    S->>S: 业务权限与资源校验
    S->>DB: 创建审批快照及 PENDING 记录
    DB-->>S: 提交成功
    S->>AUD: 记录申请事件
    S-->>AI: 返回 approvalId 和待审批状态
    AI-->>U: 提示等待人工审批

    A->>SEC: 登录并访问审批 API
    SEC->>SEC: 认证身份
    SEC->>S: approve(approvalId)
    S->>S: 检查审批权限、职责分离
    S->>DB: 条件更新 PENDING -> APPROVED
    DB-->>S: 更新成功
    S->>AUD: 记录审批事件
    S-->>A: 返回审批结果

    E->>DB: 获取待执行审批
    E->>E: 检查有效期、摘要、权限、资源状态
    E->>DB: APPROVED -> EXECUTING
    DB-->>E: 更新成功
    E->>S: 执行业务操作
    S->>DB: 提交业务结果和执行状态
    DB-->>S: 提交成功
    S->>AUD: 记录执行结果
    S-->>E: 返回执行结果
```

这张图展示了审批与执行分离的关键：**审批 API 不等于业务执行 API**。

生产实现中，审批状态变更、审计事件和待执行 Outbox 事件应根据事务设计一并提交，避免审批已经通过但执行任务丢失。

---

## 4. 审批请求与数据契约

### 4.1 审批数据字段

| 字段           | 含义          | 生成来源             | 是否允许模型指定 |
| -------------- | ------------- | -------------------- | ---------------- |
| approvalId     | 审批记录 ID   | 服务端               | 否               |
| requesterId    | 请求人 ID     | 可信认证上下文       | 否               |
| approverId     | 实际审批人 ID | 审批请求的认证上下文 | 否               |
| tenantId       | 租户 ID       | 服务端可信上下文     | 否               |
| toolName       | 工具名称      | 服务端工具定义       | 否               |
| operationType  | 操作类型      | 服务端业务规则       | 否               |
| targetResource | 操作目标      | 经校验的业务参数     | 只能提供业务标识 |
| requestPayload | 审批操作参数  | 服务端构建的快照     | 不允许审批后修改 |
| requestHash    | 操作内容摘要  | 服务端计算           | 否               |
| status         | 审批状态      | 服务端状态机         | 否               |
| createdAt      | 申请时间      | 数据库或服务端       | 否               |
| expiresAt      | 审批截止时间  | 服务端规则           | 否               |
| approvedAt     | 批准时间      | 服务端               | 否               |
| rejectedAt     | 拒绝时间      | 服务端               | 否               |
| executedAt     | 执行时间      | 服务端               | 否               |
| reason         | 审批意见      | 审批人提交           | 是，但需校验长度 |

### 4.2 请求 DTO

模型创建草稿时，只提交业务信息：

```java
public record CreateTicketDraftRequest(
        String deviceId,
        String faultDescription
) {
}
```

审批 API 请求：

```java
public record ApprovalDecisionRequest(
        String reason
) {
}
```

注意：请求 DTO 中不包含 `approverId`、`requesterId`、`tenantId`、`status`。

审批人身份必须从 Spring Security 获取，不能相信客户端传来的用户 ID。

### 4.3 响应 DTO

```java
public record ApprovalResponse(
        UUID approvalId,
        String toolName,
        String targetResource,
        String status,
        Instant createdAt,
        Instant expiresAt,
        String message
) {
}
```

执行结果 DTO：

```java
public record ExecutionResponse(
        UUID approvalId,
        String executionStatus,
        String businessReference,
        Instant executedAt,
        String traceId
) {
}
```

不要直接把数据库实体返回给前端或模型，否则可能泄露内部字段、审批人信息、租户信息或内部执行参数。

### 4.4 审批快照不可变

审批通过的不是一个可变的审批 ID，而是一个具体操作：

```json
{
  "toolName": "createMaintenanceTicket",
  "operationType": "CREATE_TICKET",
  "targetResource": "DEVICE-10086",
  "payload": {
    "deviceId": "DEVICE-10086",
    "faultDescription": "设备温度异常",
    "priority": 3
  }
}
```

审批时展示这份快照，执行时也必须使用同一份快照。

如果审批通过后有人修改了故障描述、设备编号、优先级或其他影响业务含义的字段，就不再是原来被批准的操作。

正确处理方式：

- 不允许直接修改已提交审批的操作内容。
- 修改业务参数时创建新的审批申请。
- 旧申请按业务规则撤销或保留历史。
- 执行前重新计算摘要并比较。
- 资源状态发生变化时重新进行业务校验，必要时要求重新审批。

---

## 5. 审批人身份与权限

### 5.1 Authentication 与 Authorization

Spring Security 中：

- Authentication：回答“当前用户是谁，是否已经通过身份认证”。
- Authorization：回答“当前用户是否有权执行当前操作”。

用户已经登录，不代表拥有审批权限。

例如：

用户 A 已登录，但他只有普通维修人员权限，没有设备配置审批权限，那么即使他知道 `approvalId`，也不能批准审批。

官方资料：

- Servlet Authentication Architecture | Servlet 身份认证架构：[完整 URL](https://docs.spring.io/spring-security/reference/6.5/servlet/authentication/architecture.html)
- Method Security | 方法级安全控制：[完整 URL](https://docs.spring.io/spring-security/reference/6.5/servlet/authorization/method-security.html)

### 5.2 从 SecurityContext 获取审批人

```java
@Component
public class CurrentActorProvider {

    public Actor currentActor() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("需要经过身份认证");
        }

        if (!(authentication.getPrincipal() instanceof LoginPrincipal principal)) {
            throw new AccessDeniedException("无法识别当前用户身份");
        }

        return new Actor(
                principal.userId(),
                principal.tenantId(),
                principal.organizationId()
        );
    }
}
```

`LoginPrincipal`、`Actor` 是应用自定义类型。

不要这样写：

```java
public void approve(
        UUID approvalId,
        String approverId
) {
    // 错误：相信请求参数中的 approverId
}
```

应当：

```java
public void approve(UUID approvalId, ApprovalDecisionRequest request) {
    Actor approver = currentActorProvider.currentActor();
    approvalService.approve(approver, approvalId, request);
}
```

### 5.3 权限矩阵

| 主体         |   创建申请 |     查看申请 |       批准 |       拒绝 |             撤销 |                 执行 |
| ------------ | ---------: | -----------: | ---------: | ---------: | ---------------: | -------------------: |
| 普通请求人   |         是 |   自己的申请 |         否 |         否 | 自己的待审批申请 |                   否 |
| 审批人       | 视业务而定 |     授权范围 |         是 |         是 |       视业务规则 |                   否 |
| 执行服务账号 |         否 |     必要范围 |         否 |         否 |               否 |                   是 |
| 租户管理员   | 视业务而定 |       本租户 | 按审批策略 | 按审批策略 |       按审批策略 | 不应默认拥有执行权限 |
| 审计人员     |         否 | 授权审计范围 |         否 |         否 |               否 |                   否 |

权限判断至少包含：

1. 当前用户是否经过认证。
2. 当前用户是否具有对应审批权限。
3. 当前用户是否属于审批记录所在租户。
4. 当前用户是否拥有目标资源的审批范围。
5. 当前用户是否满足组织、金额、风险等级等业务规则。
6. 当前用户是否可以审批自己发起的申请。

### 5.4 职责分离与双人控制

高风险场景通常要求请求人和审批人不能是同一个人。

```java
if (approval.requesterId().equals(approver.userId())) {
    throw new AccessDeniedException("不能审批自己发起的申请");
}
```

双人审批则需要进一步设计：

- 第一审批人批准后，进入等待第二审批状态。
- 第二审批人必须是不同的有效主体。
- 两个审批人都必须具备对应审批范围。
- 其中任一审批人拒绝，按业务策略终止审批。
- 只有全部必要审批完成，才进入可执行状态。

不能简单地把“审批人数达到 2”作为条件，还必须确保是两个不同的真实用户，并且两人的权限都有效。

### 5.5 方法级权限控制

```java
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfiguration {
}
```

示例：

```java
@Service
public class ApprovalApplicationService {

    @PreAuthorize("hasAuthority('APPROVAL_REVIEW')")
    public void approve(UUID approvalId, Actor approver) {
        // 业务服务中仍需执行资源级、租户级、职责分离校验
    }
}
```

注意：

- Spring Boot Starter Security 不会默认启用方法级安全注解，需要显式配置。
- `@PreAuthorize` 主要处理方法入口权限。
- 具体审批记录是否属于当前租户、目标资源是否在审批范围，仍然需要业务服务判断。
- 不应只依靠 Controller 的权限注解。

### 5.6 异步线程与身份上下文

Spring Security 默认使用 ThreadLocal 保存 SecurityContext。

如果审批执行被提交到线程池、异步任务或消息消费者，不能假设新线程自动拥有原请求的 SecurityContext。

正确做法：

- 审批请求中将可信的主体 ID、租户 ID 等必要信息持久化。
- 异步执行时根据持久化的执行记录加载操作主体。
- 执行服务使用独立的服务身份。
- 需要传递 SecurityContext 时，使用 Spring Security 提供的上下文传播机制，并明确其适用边界。

官方资料：

- Concurrency Support | 并发环境下的安全上下文传递：[完整 URL](https://docs.spring.io/spring-security/reference/6.5/features/integrations/concurrency.html)

---

## 6. 审批有效期与审批内容绑定

### 6.1 时间字段的区别

| 时间              | 含义                   |
| ----------------- | ---------------------- |
| createdAt         | 创建申请的时间         |
| expiresAt         | 审批申请失效时间       |
| approvedAt        | 审批人批准的时间       |
| rejectedAt        | 审批人拒绝的时间       |
| revokedAt         | 申请被撤销的时间       |
| executionDeadline | 允许开始执行的最后时间 |
| executedAt        | 实际执行完成时间       |

审批有效期与执行有效期应当区分。

例如：

- 申请创建后 30 分钟内必须完成审批。
- 审批通过后 10 分钟内必须开始执行。

即使审批在有效期内通过，如果执行任务延迟到执行截止时间之后，也不能直接执行。

### 6.2 服务端时间

不能相信浏览器或模型传入的时间。

推荐 PostgreSQL 使用 `TIMESTAMPTZ`，Java 使用 `Instant`。

例如：

```sql
expires_at TIMESTAMPTZ NOT NULL
```

执行前使用数据库时间检查：

```sql
UPDATE approval_record
SET status = 'EXECUTING',
    execution_started_at = CURRENT_TIMESTAMP
WHERE approval_id = #{approvalId}
  AND status = 'APPROVED'
  AND expires_at > CURRENT_TIMESTAMP
  AND execution_deadline > CURRENT_TIMESTAMP;
```

影响行数为 1 才表示本次状态抢占成功。

影响行数为 0 时，可能是：

- 审批不存在。
- 审批已过期。
- 审批已撤销。
- 审批已经执行。
- 审批状态不允许执行。

具体失败原因需要在服务端进一步判断。

### 6.3 请求摘要 requestHash

推荐对审批快照的规范化内容计算 SHA-256：

```java
public String calculateRequestHash(byte[] canonicalPayload) {
    try {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] result = digest.digest(canonicalPayload);

        return HexFormat.of().formatHex(result);
    } catch (NoSuchAlgorithmException ex) {
        throw new IllegalStateException("SHA-256 不可用", ex);
    }
}
```

注意：这段代码假设 `canonicalPayload` 已经完成确定性的规范化序列化。

实际工程需要明确：

- JSON 对象字段顺序。
- 数字格式。
- 空值与字段缺失的表达。
- 字符编码。
- 时间格式。
- 枚举值表达。
- 参与摘要的字段范围。

不能直接对任意 JSON 字符串计算摘要后，就认为业务语义完全相同。

建议摘要覆盖：

```text
tenantId
requesterId
toolName
operationType
targetResource
canonicalPayload
```

审批记录保存：

```text
request_payload
request_hash
hash_algorithm
payload_version
```

执行时从数据库读取审批快照，重新计算摘要并比较。

如果参数不一致，拒绝执行并记录安全事件。

### 6.4 摘要不是完整防篡改方案

SHA-256 能检测审批快照内容是否发生变化，但它不能独立证明数据一定由可信服务端生成。

如果攻击者能够同时修改 `request_payload` 和 `request_hash`，普通摘要校验不能阻止这种攻击。

因此还需要：

- 限制数据库账号权限。
- 审批快照只允许创建，不允许普通业务接口修改。
- 审计记录采用追加写入。
- 高安全场景可以对摘要进行服务端 HMAC 或数字签名。
- 密钥通过安全密钥管理机制保存，不写入数据库明文。

---

## 7. 审批状态机

### 7.1 状态定义

| 状态      | 含义               | 允许的下一步                         |
| --------- | ------------------ | ------------------------------------ |
| DRAFT     | 草稿，尚未提交审批 | PENDING、REVOKED                     |
| PENDING   | 等待审批           | APPROVED、REJECTED、EXPIRED、REVOKED |
| APPROVED  | 已批准，等待执行   | EXECUTING、REVOKED、EXPIRED          |
| REJECTED  | 已拒绝             | 终态；重新申请应创建新记录           |
| EXPIRED   | 已过期             | 终态；重新申请应创建新记录           |
| REVOKED   | 已撤销             | 终态                                 |
| EXECUTING | 执行中             | EXECUTED、FAILED                     |
| EXECUTED  | 执行成功           | 终态                                 |
| FAILED    | 执行失败           | 按失败类型恢复、重试或重新审批       |

状态是否允许从 `FAILED` 回到 `EXECUTING`，取决于失败类型和审批授权是否仍然有效。不能把所有失败都当成可重试。

### 7.2 状态机图

```mermaid
stateDiagram-v2
    [*] --> DRAFT

    DRAFT --> PENDING: 提交审批
    DRAFT --> REVOKED: 撤销草稿

    PENDING --> APPROVED: 审批通过
    PENDING --> REJECTED: 审批拒绝
    PENDING --> EXPIRED: 超过审批期限
    PENDING --> REVOKED: 请求人撤销

    APPROVED --> EXECUTING: 执行前校验通过
    APPROVED --> REVOKED: 执行前撤销
    APPROVED --> EXPIRED: 执行期限已过

    EXECUTING --> EXECUTED: 执行成功
    EXECUTING --> FAILED: 执行失败

    FAILED --> EXECUTING: 确认可安全重试
    FAILED --> [*]: 需要重新审批或人工处理

    REJECTED --> [*]
    EXPIRED --> [*]
    REVOKED --> [*]
    EXECUTED --> [*]
```

### 7.3 状态迁移权限

| 当前状态  | 事件    | 操作主体           | 前置条件                             | 目标状态  |
| --------- | ------- | ------------------ | ------------------------------------ | --------- |
| DRAFT     | submit  | 请求人             | 参数、权限和业务校验通过             | PENDING   |
| PENDING   | approve | 有审批权限的用户   | 未过期、审批人合法、职责分离通过     | APPROVED  |
| PENDING   | reject  | 有审批权限的用户   | 未过期、审批人合法                   | REJECTED  |
| PENDING   | expire  | 系统任务或执行入口 | 数据库时间已过期                     | EXPIRED   |
| PENDING   | revoke  | 请求人或授权管理员 | 仍处于待审批                         | REVOKED   |
| APPROVED  | revoke  | 授权主体           | 尚未进入执行                         | REVOKED   |
| APPROVED  | execute | 执行服务           | 审批有效、摘要正确、资源状态符合要求 | EXECUTING |
| EXECUTING | success | 执行服务           | 业务执行成功                         | EXECUTED  |
| EXECUTING | failure | 执行服务           | 失败结果已确定                       | FAILED    |

### 7.4 为什么不能只使用 Boolean 字段

错误设计：

```java
boolean approved;
boolean rejected;
boolean revoked;
boolean executed;
boolean expired;
```

可能出现：

```text
approved = true
rejected = true
revoked = true
executed = true
```

这些字段无法自然表达互斥状态及合法迁移。

使用单一状态字段，并由状态机约束迁移，更容易保证业务一致性。

### 7.5 重复审批

如果审批记录已经是 `APPROVED`：

- 再次批准不能重复触发业务执行。
- 再次拒绝不能覆盖已批准结果。
- 重复请求可以返回当前状态或原审批结果。
- 必须保留重复操作审计记录。

如果请求方重复提交同一个审批动作，不能简单地再次更新状态。

---

## 8. 拒绝、撤销、过期与失败路径

### 8.1 拒绝

拒绝表示审批人已经审查申请，并明确不允许执行。

建议：

- 拒绝原因必填，长度限制。
- 拒绝后状态进入 `REJECTED`。
- 保存审批人、拒绝时间和原因。
- 不允许修改原审批记录后重新提交。
- 需要重新申请时创建新的审批记录，并关联原申请 ID。

### 8.2 撤销

撤销与拒绝不同：

- 拒绝：审批人不同意申请。
- 撤销：申请人或有权限的管理人员取消申请。

撤销规则：

| 当前状态  | 是否允许撤销       | 处理                   |
| --------- | ------------------ | ---------------------- |
| DRAFT     | 允许               | 转为 REVOKED           |
| PENDING   | 允许               | 转为 REVOKED           |
| APPROVED  | 视执行状态允许     | 必须与执行抢占竞争     |
| EXECUTING | 通常不允许直接撤销 | 进入取消或补偿流程     |
| EXECUTED  | 不允许直接撤销     | 需要业务补偿或反向操作 |
| REJECTED  | 不需要             | 已终结                 |
| EXPIRED   | 不需要             | 已终结                 |

**撤销审批记录不等于撤销已经发生的业务副作用。**

例如设备配置已经修改，即使审批记录被改为撤销，也不能让设备配置自动恢复。

### 8.3 过期

过期不能只依赖定时任务。

原因：

定时任务可能延迟、停机或执行失败。

推荐双重保障：

1. 定时任务扫描过期记录，将 `PENDING` 或符合规则的 `APPROVED` 更新为 `EXPIRED`。
2. 审批和执行入口实时检查数据库时间。

因此，即使定时任务没有及时更新状态，执行入口仍然能够拒绝过期审批。

### 8.4 执行失败

需要区分：

| 失败类型               | 建议处理                               |
| ---------------------- | -------------------------------------- |
| 参数或审批快照校验失败 | 不执行，记录安全失败                   |
| 权限已撤销             | 拒绝执行，必要时重新审批               |
| 目标资源状态已变化     | 重新评估，必要时重新审批               |
| 数据库事务回滚         | 根据是否存在外部副作用决定是否可重试   |
| 外部服务明确拒绝       | 记录失败，根据业务规则决定重新申请     |
| 外部服务超时，结果未知 | 先查询外部执行状态，不盲目重试         |
| 应用进程崩溃           | 通过执行记录和任务恢复机制识别实际状态 |

审批通过后执行失败，不代表原审批永远有效。

是否允许重试，需要判断：

- 失败是否确定。
- 是否已经产生部分副作用。
- 操作参数是否改变。
- 目标资源状态是否改变。
- 审批是否仍在有效期内。
- 业务是否要求重新审批。

---

## 9. 审批状态与执行状态分离

不建议把审批和执行混在一个简单状态字段里。

| 审批状态 | 执行状态    | 含义                                       |
| -------- | ----------- | ------------------------------------------ |
| PENDING  | NOT_STARTED | 等待审批                                   |
| APPROVED | NOT_STARTED | 已批准，尚未执行                           |
| APPROVED | QUEUED      | 等待执行任务                               |
| APPROVED | RUNNING     | 执行任务已启动                             |
| APPROVED | SUCCEEDED   | 业务成功，审批记录尚待汇总更新时需谨慎处理 |
| APPROVED | FAILED      | 执行失败                                   |
| REJECTED | NOT_STARTED | 已拒绝                                     |
| REVOKED  | NOT_STARTED | 已撤销                                     |
| EXPIRED  | NOT_STARTED | 已过期                                     |

更推荐将审批记录和执行记录分表保存。

审批表负责回答：

> 谁申请了什么操作，谁批准或拒绝，审批是否有效？

执行表负责回答：

> 哪一次执行尝试，何时开始，执行结果如何，是否需要恢复？

两者通过 `approval_id` 关联。

---

## 10. PostgreSQL 数据库设计

### 10.1 审批记录表

```sql
CREATE TABLE approval_record (
    approval_id UUID PRIMARY KEY,

    tenant_id VARCHAR(64) NOT NULL,
    requester_id VARCHAR(64) NOT NULL,

    tool_name VARCHAR(128) NOT NULL,
    operation_type VARCHAR(64) NOT NULL,
    target_resource VARCHAR(128) NOT NULL,

    request_payload JSONB NOT NULL,
    request_hash CHAR(64) NOT NULL,
    hash_algorithm VARCHAR(32) NOT NULL DEFAULT 'SHA-256',
    payload_version INTEGER NOT NULL DEFAULT 1,

    status VARCHAR(24) NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,

    approved_at TIMESTAMPTZ,
    rejected_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,

    execution_deadline TIMESTAMPTZ,
    executed_at TIMESTAMPTZ,

    version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT ck_approval_status CHECK (
        status IN (
            'DRAFT',
            'PENDING',
            'APPROVED',
            'REJECTED',
            'EXPIRED',
            'REVOKED',
            'EXECUTING',
            'EXECUTED',
            'FAILED'
        )
    ),

    CONSTRAINT ck_approval_expiry CHECK (
        expires_at > created_at
    )
);

CREATE INDEX idx_approval_tenant_status
ON approval_record(tenant_id, status, created_at);

CREATE INDEX idx_approval_requester
ON approval_record(tenant_id, requester_id, created_at);

CREATE INDEX idx_approval_expiry
ON approval_record(status, expires_at);
```

说明：

- `request_payload` 保存审批快照。
- `request_hash` 保存规范化操作内容的摘要。
- `version` 用于乐观锁或版本控制。
- `expires_at` 和 `execution_deadline` 分别控制审批和执行时间。
- 状态约束限制字段取值，但不能替代状态迁移逻辑。

### 10.2 审批动作历史表

审批历史应当追加记录，不应只在审批主表中覆盖最后一次操作。

```sql
CREATE TABLE approval_action_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    approval_id UUID NOT NULL
        REFERENCES approval_record(approval_id),

    tenant_id VARCHAR(64) NOT NULL,
    actor_id VARCHAR(64) NOT NULL,

    action VARCHAR(32) NOT NULL,
    from_status VARCHAR(24),
    to_status VARCHAR(24),

    reason VARCHAR(1000),

    request_id VARCHAR(128),
    trace_id VARCHAR(128),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_approval_history
ON approval_action_history(approval_id, created_at);
```

该表用于记录：

- 谁提交审批。
- 谁批准或拒绝。
- 谁撤销。
- 谁触发执行。
- 状态如何变化。
- 对应的请求和链路追踪标识。

### 10.3 审批执行记录表

```sql
CREATE TABLE approval_execution (
    execution_id UUID PRIMARY KEY,

    approval_id UUID NOT NULL
        REFERENCES approval_record(approval_id),

    tenant_id VARCHAR(64) NOT NULL,

    idempotency_key VARCHAR(128) NOT NULL,

    status VARCHAR(24) NOT NULL,

    attempt_no INTEGER NOT NULL DEFAULT 1,

    started_at TIMESTAMPTZ,
    finished_at TIMESTAMPTZ,

    result_payload JSONB,
    error_code VARCHAR(64),
    error_message VARCHAR(1000),

    trace_id VARCHAR(128),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_approval_execution_key
        UNIQUE (tenant_id, approval_id, idempotency_key),

    CONSTRAINT ck_execution_status CHECK (
        status IN (
            'QUEUED',
            'RUNNING',
            'SUCCEEDED',
            'FAILED',
            'UNKNOWN'
        )
    )
);

CREATE INDEX idx_execution_approval
ON approval_execution(approval_id, created_at);
```

还需要明确同一个审批是否允许多个执行尝试：

- 如果业务只允许一次执行，增加 `UNIQUE(tenant_id, approval_id)`。
- 如果允许安全重试，保留执行尝试历史，并使用独立的尝试编号和幂等策略。
- 不能只依靠 `idempotency_key` 不同就允许同一审批产生多个有效业务结果。

### 10.4 审批人与审批范围

实际项目还需要审批授权数据，例如：

```text
approval_policy
approval_role_binding
approval_scope
approval_delegation
```

它们分别可以保存：

- 哪种操作需要什么审批策略。
- 哪些角色可以审批。
- 审批人可以审批哪些租户、组织或资源。
- 审批代理关系及有效期。

具体表结构应根据项目的组织模型设计，不应把所有权限硬编码为 `ROLE_ADMIN`。

---

## 11. 审批 API 与执行 API

### 11.1 API 职责划分

| API                                | 调用者                 | 作用             |
| ---------------------------------- | ---------------------- | ---------------- |
| `POST /api/approvals`              | 请求人或 Tool 业务服务 | 创建审批申请     |
| `GET /api/approvals/{id}`          | 有查看权限的用户       | 查询审批详情     |
| `POST /api/approvals/{id}/approve` | 审批人                 | 批准申请         |
| `POST /api/approvals/{id}/reject`  | 审批人                 | 拒绝申请         |
| `POST /api/approvals/{id}/revoke`  | 请求人或授权管理员     | 撤销申请         |
| `POST /api/approvals/{id}/execute` | 执行服务或受控任务     | 触发批准操作执行 |

模型不应拥有批准、拒绝、撤销或直接执行高风险操作的权限。

### 11.2 Controller 示例

```java
@RestController
@RequestMapping("/api/approvals")
public class ApprovalController {

    private final ApprovalApplicationService approvalService;
    private final CurrentActorProvider actorProvider;

    public ApprovalController(
            ApprovalApplicationService approvalService,
            CurrentActorProvider actorProvider) {
        this.approvalService = approvalService;
        this.actorProvider = actorProvider;
    }

    @PostMapping("/{approvalId}/approve")
    public ApprovalResponse approve(
            @PathVariable UUID approvalId,
            @RequestBody ApprovalDecisionRequest request) {

        Actor actor = actorProvider.currentActor();

        return approvalService.approve(
                actor,
                approvalId,
                request
        );
    }

    @PostMapping("/{approvalId}/reject")
    public ApprovalResponse reject(
            @PathVariable UUID approvalId,
            @RequestBody ApprovalDecisionRequest request) {

        Actor actor = actorProvider.currentActor();

        return approvalService.reject(
                actor,
                approvalId,
                request
        );
    }
}
```

Controller 负责接收请求和获取可信主体；核心权限、状态迁移和事务逻辑放在业务服务中。

---

## 12. 审批状态迁移与并发控制

### 12.1 条件更新

批准操作不能采用：

```text
查询状态
判断 PENDING
更新状态为 APPROVED
```

如果两个审批人同时操作，可能都读取到 `PENDING`。

推荐使用条件更新：

```sql
UPDATE approval_record
SET status = 'APPROVED',
    approved_at = CURRENT_TIMESTAMP,
    version = version + 1
WHERE approval_id = #{approvalId}
  AND tenant_id = #{tenantId}
  AND status = 'PENDING'
  AND expires_at > CURRENT_TIMESTAMP
  AND version = #{version};
```

只有一个事务能成功将状态从 `PENDING` 更新为 `APPROVED`。

如果影响行数为 0，说明本次迁移没有成功，必须重新查询当前状态并返回明确结果。

### 12.2 MyBatis-Plus 实现思路

```java
@Service
public class ApprovalTransitionService {

    private final ApprovalRecordMapper mapper;

    public ApprovalTransitionService(ApprovalRecordMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional
    public void approve(
            UUID approvalId,
            String tenantId,
            long version) {

        int rows = mapper.approveIfPending(
                approvalId,
                tenantId,
                version
        );

        if (rows != 1) {
            throw new ApprovalStateConflictException(
                    "审批状态已变化或申请已过期"
            );
        }
    }
}
```

Mapper：

```java
@Mapper
public interface ApprovalRecordMapper extends BaseMapper<ApprovalRecord> {

    @Update("""
        UPDATE approval_record
        SET status = 'APPROVED',
            approved_at = CURRENT_TIMESTAMP,
            version = version + 1
        WHERE approval_id = #{approvalId}
          AND tenant_id = #{tenantId}
          AND status = 'PENDING'
          AND expires_at > CURRENT_TIMESTAMP
          AND version = #{version}
        """)
    int approveIfPending(
            @Param("approvalId") UUID approvalId,
            @Param("tenantId") String tenantId,
            @Param("version") long version
    );
}
```

注意：`@Transactional` 只有在 Spring 事务代理正常生效、方法通过代理调用且事务管理器配置正确时，才能提供预期事务行为。不要通过同一个类内部的自调用绕过事务代理。

### 12.3 并发批准与拒绝

假设审批记录处于 `PENDING`：

- 请求 A 执行批准。
- 请求 B 执行拒绝。

两者都执行带 `status = 'PENDING'` 的条件更新。

数据库只允许其中一个更新成功。

另一个请求影响行数为 0，随后查询状态并返回冲突。

业务不变量：

**同一审批记录只能产生一个有效的最终审批决定。**

### 12.4 并发撤销与执行

批准后：

- 请求 A 尝试撤销 `APPROVED`。
- 请求 B 尝试将 `APPROVED` 更新为 `EXECUTING`。

两者竞争同一条审批记录。

推荐双方都使用条件更新：

```sql
-- 撤销
UPDATE approval_record
SET status = 'REVOKED',
    revoked_at = CURRENT_TIMESTAMP,
    version = version + 1
WHERE approval_id = #{approvalId}
  AND status = 'APPROVED'
  AND version = #{version};
```

```sql
-- 执行抢占
UPDATE approval_record
SET status = 'EXECUTING',
    version = version + 1
WHERE approval_id = #{approvalId}
  AND status = 'APPROVED'
  AND expires_at > CURRENT_TIMESTAMP
  AND execution_deadline > CURRENT_TIMESTAMP
  AND version = #{version};
```

谁先成功，谁取得状态迁移权。

如果执行已经进入 `EXECUTING`，撤销请求不能简单地把状态改回 `REVOKED`，而应进入取消或补偿流程。

PostgreSQL 行级锁与事务并发控制参考：

- Explicit Locking | 显式锁定：[完整 URL](https://www.postgresql.org/docs/18/explicit-locking.html)
- Transaction Isolation | 事务隔离：[完整 URL](https://www.postgresql.org/docs/18/transaction-iso.html)

---

## 13. 审批与执行的幂等保障

### 13.1 几种 ID 的区别

| 标识            | 生成方                             | 作用                   |
| --------------- | ---------------------------------- | ---------------------- |
| Tool Call ID    | 模型提供的工具调用结果或框架调用链 | 标识一次工具调用       |
| Request ID      | HTTP 网关或应用                    | 标识一次请求           |
| Approval ID     | 服务端                             | 标识一条审批申请       |
| Idempotency Key | 客户端或服务端                     | 标识一次逻辑执行请求   |
| Business Key    | 业务规则生成                       | 标识具体业务事件       |
| Execution ID    | 服务端                             | 标识一次执行记录或尝试 |
| Trace ID        | 链路追踪系统                       | 关联跨服务调用         |

不能将 Tool Call ID 当作审批 ID，也不能把它当成业务幂等键。

模型可能重新发起一次 Tool Call，产生新的 Tool Call ID，但它仍然可能对应同一份审批申请或同一个业务事件。

### 13.2 执行幂等规则

同一审批：

- 不能因为模型重复调用就重复执行。
- 不能因为 HTTP 请求重放就重复执行。
- 不能因为执行响应丢失就重新产生业务副作用。

建议：

1. 每个审批记录只能取得一次有效执行权。
2. 使用条件更新抢占 `APPROVED -> EXECUTING`。
3. 执行记录保存幂等键和执行结果。
4. 重复请求查询原执行记录。
5. 对未知执行结果进行状态查询或人工介入。

### 13.3 执行服务的关键流程

```text
接收 approvalId
    |
加载审批记录
    |
检查租户、操作主体和权限
    |
检查审批状态是否为 APPROVED
    |
检查 expiresAt / executionDeadline
    |
重新计算 requestHash
    |
检查目标资源当前状态
    |
条件更新 APPROVED -> EXECUTING
    |
创建或确认执行记录
    |
执行已批准的快照内容
    |
保存执行结果
    |
更新为 EXECUTED 或 FAILED
    |
记录审计事件
```

注意：执行时必须读取数据库中的审批快照，不能重新使用模型提供的参数。

---

## 14. 数据库事务与外部副作用

### 14.1 数据库事务可以保障什么

同一个 PostgreSQL 事务内可以保障：

- 审批状态迁移。
- 执行记录创建。
- 数据库内业务记录写入。
- 审计事件写入。
- Outbox 事件写入。

例如：

```java
@Transactional
public void completeDatabaseExecution(
        UUID approvalId,
        UUID executionId,
        TicketCommand command) {

    // 1. 执行数据库内业务变更
    ticketMapper.insert(...);

    // 2. 更新执行记录
    executionMapper.markSucceeded(executionId);

    // 3. 更新审批状态
    approvalMapper.markExecuted(approvalId);

    // 4. 写入审计历史
    auditMapper.insert(...);

    // 5. 写入 Outbox
    outboxMapper.insert(...);
}
```

只要这些操作使用同一个事务管理器和同一个 PostgreSQL 事务，提交或回滚可以保持数据库内的一致性。

### 14.2 数据库事务不能保证什么

假设审批执行过程中还需要：

- 调用设备厂商 HTTP API。
- 发送短信或邮件。
- 调用外部库存系统。
- 向第三方平台发送通知。

这些外部系统不属于 PostgreSQL 本地事务。

即使方法标注 `@Transactional`，也不能自动保证：

```text
PostgreSQL 回滚
=
第三方 HTTP 请求自动撤销
```

这是错误理解。

### 14.3 Outbox 模式

推荐：

```text
同一个数据库事务
    |
    +-- 更新审批状态
    |
    +-- 创建执行记录
    |
    +-- 写入 Outbox 事件
    |
    +-- 提交事务
             |
             v
       Outbox 发布任务
             |
             v
       外部消息或 HTTP 服务
```

Outbox 解决的是：

**业务数据库提交成功，但消息发布失败或进程崩溃导致事件丢失的问题。**

它不能自动保证第三方接口只执行一次。

消费者仍然需要幂等处理，外部服务支持幂等键时应传递稳定的业务执行标识。

### 14.4 补偿与对账

外部副作用失败时：

- 如果外部系统支持查询，先查询实际执行状态。
- 如果操作可以反向执行，设计明确的补偿操作。
- 如果外部系统不支持幂等，也不能查询结果，需要进入人工核查。
- 定期对比本地执行记录和外部系统状态。

补偿不是数据库回滚，而是执行一项新的业务操作，尽可能恢复业务目标。

参考：

- Transaction-bound Events | 事务绑定事件：[完整 URL](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html)

`@TransactionalEventListener(AFTER_COMMIT)` 可以用于在事务提交后触发后续处理，但它本身不是可靠消息队列。进程在提交成功、监听器尚未完成前崩溃，仍可能造成事件未被处理。需要可靠投递时应采用持久化 Outbox。

---

## 15. 审批生命周期时间线

```mermaid
flowchart TD
    A["创建申请 DRAFT"] --> B["提交审批 PENDING"]
    B --> C{"审批人处理"}
    C -->|"批准"| D["APPROVED"]
    C -->|"拒绝"| E["REJECTED"]
    C -->|"请求人撤销"| F["REVOKED"]
    C -->|"超过审批期限"| G["EXPIRED"]
    D --> H{"执行入口复核"}
    H -->|"审批有效、内容一致"| I["EXECUTING"]
    H -->|"过期、撤销或内容异常"| J["拒绝执行并审计"]
    I --> K{"执行结果"}
    K -->|"成功"| L["EXECUTED"]
    K -->|"失败"| M["FAILED"]
    M --> N{"是否可安全重试"}
    N -->|"可以"| I
    N -->|"不可以"| O["人工处理或重新审批"]
```

---

## 16. 审计与可观测性

### 16.1 审计必须记录什么

| 字段           | 用途                                             |
| -------------- | ------------------------------------------------ |
| auditId        | 审计记录 ID                                      |
| approvalId     | 关联审批                                         |
| executionId    | 关联执行                                         |
| tenantId       | 租户                                             |
| actorId        | 操作主体                                         |
| actorType      | 请求人、审批人、系统执行主体                     |
| action         | CREATE、SUBMIT、APPROVE、REJECT、REVOKE、EXECUTE |
| fromStatus     | 变更前状态                                       |
| toStatus       | 变更后状态                                       |
| toolName       | 工具名称                                         |
| operationType  | 操作类型                                         |
| targetResource | 目标资源                                         |
| requestHash    | 审批内容摘要                                     |
| reason         | 审批意见或操作原因                               |
| traceId        | 链路追踪 ID                                      |
| requestId      | 请求 ID                                          |
| toolCallId     | 工具调用关联标识                                 |
| createdAt      | 事件发生时间                                     |
| resultCode     | 执行结果                                         |

### 16.2 审计与普通日志的区别

| 普通应用日志             | 审计记录                       |
| ------------------------ | ------------------------------ |
| 主要用于排查技术问题     | 主要用于追溯业务责任           |
| 可能按日志策略滚动       | 按业务和合规要求保留           |
| 记录异常、耗时、调用信息 | 记录主体、动作、状态变化和结果 |
| 不一定具备业务完整性     | 必须能够关联完整审批生命周期   |
| 可能存在采样             | 关键审批和执行事件不应随意丢失 |

### 16.3 防止敏感数据泄露

不要把以下内容直接写入普通日志：

- 用户密码、访问令牌。
- 身份证号、手机号等敏感个人信息。
- 完整设备配置密钥。
- 完整审批请求中的敏感字段。
- 外部系统凭证。

建议记录：

- 参数摘要。
- 脱敏后的目标信息。
- 业务操作类型。
- 审批结果。
- 错误代码。
- 追踪标识。

审计数据本身也需要访问控制，不能因为是审计记录就允许所有员工查看。

### 16.4 审计记录不可随意覆盖

建议采用追加写入：

```text
CREATE
SUBMIT
APPROVE
EXECUTION_STARTED
EXECUTION_SUCCEEDED
```

而不是只在主表中不断覆盖：

```text
status = ...
approver_id = ...
executed_at = ...
```

主表保存当前状态，历史表保存发生过的事件。

对审计记录的修改、删除权限应独立控制，必要时采用独立存储、数据库权限隔离和完整性校验。

---

## 17. TOCTOU 与执行前再次校验

TOCTOU（Time of Check to Time of Use）是指检查条件和真正使用资源之间，资源状态发生了变化。

例如：

1. 审批人批准设备配置修改。
2. 审批时设备状态正常。
3. 其他操作已经修改了设备配置。
4. 原审批仍然被执行。

审批时检查通过，不代表执行时仍然成立。

推荐执行前再次校验：

- 审批状态。
- 审批有效期。
- 操作快照摘要。
- 目标资源是否存在。
- 当前租户和资源归属。
- 当前业务状态。
- 当前用户或执行主体权限。
- 资源版本号是否与审批时一致。

对于关键资源，可以在审批快照中保存：

```text
targetResourceVersion
```

执行时要求：

```sql
UPDATE device
SET config = #{newConfig},
    version = version + 1
WHERE device_id = #{deviceId}
  AND tenant_id = #{tenantId}
  AND version = #{expectedVersion};
```

如果影响行数为 0，说明资源版本已变化，应拒绝执行并重新评估。

这比单纯在执行前查询一次更加可靠，因为条件更新将版本检查与数据修改结合起来。

---

## 18. 通知失败与审批状态

审批通知不是审批状态本身。

例如：

- 审批记录已经创建成功。
- 邮件服务暂时不可用。
- 审批通知发送失败。

不能因为邮件失败，就把审批记录回滚成未创建。

正确做法：

1. 审批申请和通知 Outbox 事件在同一个数据库事务内提交。
2. 独立通知任务负责发送邮件、站内信或短信。
3. 通知失败记录重试次数和错误原因。
4. 通知成功后更新通知投递状态。
5. 审批人可以通过审批列表主动查询待办。

通知失败不能绕过审批，也不能自动批准。

---

## 19. 多实例部署与审批任务调度

在多实例环境中：

```text
实例 A：扫描待过期审批
实例 B：扫描待过期审批
实例 C：执行待处理审批
```

不能依赖 JVM 本地锁或内存标记保证全局唯一。

建议：

- 使用 PostgreSQL 条件更新控制状态迁移。
- 使用数据库行锁或 `FOR UPDATE SKIP LOCKED` 领取任务。
- 执行记录使用唯一约束避免重复创建。
- Outbox 事件采用稳定事件 ID。
- 消费者执行幂等处理。
- 定时任务支持多实例并发，但必须具备数据库级竞争控制。

示例任务领取：

```sql
SELECT approval_id
FROM approval_record
WHERE status = 'APPROVED'
  AND expires_at > CURRENT_TIMESTAMP
  AND execution_deadline > CURRENT_TIMESTAMP
ORDER BY created_at
FOR UPDATE SKIP LOCKED
LIMIT 20;
```

应在短事务内领取并标记任务，不要在持有数据库锁期间执行耗时 HTTP 请求。

---

## 20. 简单状态机与 BPM 工作流引擎

| 场景                           | 推荐方式                       |
| ------------------------------ | ------------------------------ |
| 单次审批、批准或拒绝           | 应用层状态机                   |
| 简单双人审批                   | 应用层状态机 + 审批记录        |
| 多部门固定审批链               | 应用层状态机或轻量工作流       |
| 动态审批路由、条件分支         | 工作流引擎                     |
| 会签、加签、转办、委托         | 工作流引擎更合适               |
| 长时间挂起、定时任务、复杂补偿 | 工作流引擎更合适               |
| 跨系统复杂业务流程             | 工作流引擎 + Outbox + 幂等执行 |

不要因为存在人工审批就立刻引入完整 BPM 平台。

但如果出现大量动态审批规则、复杂组织路由、多人会签、跨系统长事务和流程版本管理，继续手写大量状态判断会使业务复杂度迅速上升。

---

## 21. 风险攻击与防御

| 风险             | 攻击方式                           | 防御措施                              |
| ---------------- | ---------------------------------- | ------------------------------------- |
| Prompt Injection | 恶意内容诱导模型调用高风险工具     | 模型输出不可信，服务端审批和权限校验  |
| 伪造 approverId  | 请求参数中指定管理员 ID            | 只从可信 SecurityContext 获取审批人   |
| IDOR             | 修改 approvalId 查看或审批他人申请 | 租户、资源、审批范围校验              |
| 自我审批         | 请求人自己批准申请                 | 职责分离                              |
| 审批内容篡改     | 审批后修改 payload                 | 不可变快照、摘要校验、数据库权限      |
| 过期重放         | 重放历史批准请求                   | 服务端时间、状态条件更新、执行期限    |
| 重复执行         | 并发调用执行 API                   | 条件更新、执行记录唯一约束、幂等      |
| 权限撤销         | 审批通过后审批人权限被收回         | 执行前按策略重新校验审批资格          |
| TOCTOU           | 审批后目标资源变化                 | 执行前检查、版本号、条件更新          |
| 审计篡改         | 删除或覆盖审批历史                 | 追加写入、权限隔离、完整性校验        |
| 通知伪造         | 模型或请求直接触发审批通知         | 通知只能由服务端状态事件驱动          |
| 暴力尝试         | 反复猜测审批 ID                    | 高熵 ID、权限校验、速率限制、异常检测 |

参考：

- OWASP Authorization Cheat Sheet | OWASP 授权安全指南：[完整 URL](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
- OWASP Input Validation Cheat Sheet | OWASP 输入验证指南：[完整 URL](https://cheatsheetseries.owasp.org/cheatsheets/Input_Validation_Cheat_Sheet.html)

---

## 22. 完整工程实现建议

### 22.1 推荐模块划分

```text
approval
├── controller
│   └── ApprovalController
├── tool
│   └── TicketDraftTools
├── application
│   ├── ApprovalApplicationService
│   ├── TicketDraftApplicationService
│   └── ApprovedOperationExecutor
├── domain
│   ├── ApprovalStatus
│   ├── ApprovalTransition
│   ├── ApprovalPolicy
│   └── ApprovalSnapshot
├── security
│   ├── CurrentActorProvider
│   ├── ApprovalAuthorizationService
│   └── TrustedActor
├── persistence
│   ├── ApprovalRecordMapper
│   ├── ApprovalActionHistoryMapper
│   ├── ApprovalExecutionMapper
│   └── OutboxMapper
└── audit
    └── ApprovalAuditService
```

### 22.2 核心服务伪代码

```java
@Service
public class ApprovalApplicationService {

    private final ApprovalRecordMapper approvalMapper;
    private final ApprovalAuthorizationService authorizationService;
    private final ApprovalAuditService auditService;
    private final CurrentTimeProvider timeProvider;

    @Transactional
    public ApprovalResponse approve(
            Actor approver,
            UUID approvalId,
            ApprovalDecisionRequest request) {

        ApprovalRecord approval =
                approvalMapper.selectByIdAndTenant(
                        approvalId,
                        approver.tenantId()
                );

        if (approval == null) {
            throw new ApprovalNotFoundException();
        }

        // 1. 校验审批权限和资源范围
        authorizationService.requireCanApprove(
                approver,
                approval
        );

        // 2. 职责分离
        if (approval.getRequesterId().equals(approver.userId())) {
            throw new AccessDeniedException("不能审批自己的申请");
        }

        // 3. 检查审批状态
        if (!ApprovalStatus.PENDING.name().equals(approval.getStatus())) {
            throw new ApprovalStateConflictException();
        }

        // 4. 检查有效期
        if (!approval.getExpiresAt().isAfter(timeProvider.now())) {
            throw new ApprovalExpiredException();
        }

        // 5. 条件更新，防止并发批准或拒绝
        int rows = approvalMapper.approveIfPending(
                approvalId,
                approver.tenantId(),
                approval.getVersion()
        );

        if (rows != 1) {
            throw new ApprovalStateConflictException();
        }

        // 6. 记录审计事件
        auditService.recordApproved(
                approval,
                approver,
                request.reason()
        );

        return new ApprovalResponse(
                approvalId,
                approval.getToolName(),
                approval.getTargetResource(),
                "APPROVED",
                approval.getCreatedAt(),
                approval.getExpiresAt(),
                "审批通过，等待执行"
        );
    }
}
```

说明：

- `CurrentTimeProvider` 是业务应用自定义的时间抽象。
- 实际高并发实现建议将有效期判断放进 SQL 条件，避免 Java 判断与数据库更新之间出现时间窗口。
- `selectByIdAndTenant`、`approveIfPending` 均为自定义 Mapper 方法。
- 审计写入应与审批状态更新处于同一数据库事务。
- 示例没有实现双人审批、审批代理等复杂策略，需要按业务增加审批策略层。

### 22.3 执行服务关键逻辑

```java
@Service
public class ApprovedOperationExecutor {

    private final ApprovalRecordMapper approvalMapper;
    private final ApprovalExecutionMapper executionMapper;
    private final ApprovalSnapshotVerifier snapshotVerifier;
    private final TicketBusinessService ticketBusinessService;

    @Transactional
    public ExecutionResponse execute(UUID approvalId) {

        ApprovalRecord approval =
                approvalMapper.selectForExecution(approvalId);

        if (approval == null) {
            throw new ApprovalNotFoundException();
        }

        if (!"APPROVED".equals(approval.getStatus())) {
            throw new ApprovalStateConflictException();
        }

        // 必须使用数据库中的不可变审批快照
        snapshotVerifier.verify(approval);

        // 通过条件更新争夺唯一执行权
        int rows = approvalMapper.markExecutingIfApproved(
                approvalId
        );

        if (rows != 1) {
            throw new ApprovalStateConflictException();
        }

        // 只允许执行已审批的具体业务内容
        TicketCommand command =
                snapshotVerifier.toTicketCommand(approval);

        TicketResult result =
                ticketBusinessService.createTicket(command);

        executionMapper.markSucceeded(
                approvalId,
                result.businessReference()
        );

        approvalMapper.markExecuted(approvalId);

        return new ExecutionResponse(
                approvalId,
                "SUCCEEDED",
                result.businessReference(),
                Instant.now(),
                result.traceId()
        );
    }
}
```

**重要工程限制：** 上述代码只适合业务副作用完全位于同一数据库事务中的简化场景。若 `ticketBusinessService.createTicket()` 会调用外部 HTTP、消息或设备接口，就不能依赖该事务实现跨系统原子性。应改为事务内创建执行任务和 Outbox，再由独立执行器完成外部操作，并记录 UNKNOWN、重试和对账状态。

另外，`Instant.now()` 只是示例。生产系统应统一使用注入的时钟或数据库时间，并明确执行时间的权威来源。

---

## 23. 测试与验收

测试不能只验证 HTTP 返回码，必须验证状态、权限、副作用和审计记录。

### 23.1 功能与安全测试矩阵

| 测试场景           | 预期结果                 | 验证的不变量             |
| ------------------ | ------------------------ | ------------------------ |
| 正常提交审批       | PENDING                  | 申请必须持久化           |
| 有权限审批人批准   | APPROVED                 | 只有授权主体能批准       |
| 有权限审批人拒绝   | REJECTED                 | 拒绝原因及主体被记录     |
| 无权用户审批       | 拒绝访问                 | 不允许越权审批           |
| 请求人审批自己申请 | 拒绝访问                 | 职责分离                 |
| 伪造 approverId    | 伪造字段无效             | 审批人来自可信认证上下文 |
| 跨租户审批         | 拒绝访问或不可见         | 租户边界不能被绕过       |
| 重复批准           | 返回当前状态或冲突       | 不重复产生审批决定       |
| 已拒绝申请再次批准 | 拒绝                     | 终态不可逆向迁移         |
| 已撤销申请执行     | 拒绝                     | 撤销后不能执行           |
| 已过期申请执行     | 拒绝                     | 过期审批不能重放         |
| 审批后修改参数     | 摘要校验失败             | 审批快照不可篡改         |
| 审批后资源版本变化 | 拒绝执行或重新审批       | 防止 TOCTOU              |
| 并发批准与拒绝     | 仅一个迁移成功           | 单一审批决定             |
| 并发撤销与执行     | 仅一个状态迁移成功       | 撤销和执行不能同时获胜   |
| 同一审批重复执行   | 复用原结果或拒绝重复执行 | 不产生重复副作用         |
| 审批成功但执行超时 | 状态待确认或 UNKNOWN     | 超时不等于失败           |
| 审批通知发送失败   | 审批仍然存在             | 通知不决定审批状态       |
| 审批人权限被撤销   | 按策略拒绝后续操作       | 权限变化必须被考虑       |

### 23.2 状态机单元测试

```java
@Test
void shouldRejectApprovalFromRejectedState() {
    ApprovalStatus status = ApprovalStatus.REJECTED;

    assertThatThrownBy(() ->
            ApprovalTransition.approve(status)
    ).isInstanceOf(IllegalStateException.class);
}
```

该测试验证：

- `REJECTED` 是终态。
- 不允许通过再次调用批准操作覆盖拒绝结果。

### 23.3 并发审批集成测试

应使用真实 PostgreSQL 测试环境，而不是仅使用 Mockito 模拟数据库更新。

测试思路：

```java
@Test
void concurrentApproveAndRejectOnlyOneCanWin() throws Exception {
    UUID approvalId = createPendingApproval();

    ExecutorService executor = Executors.newFixedThreadPool(2);

    CountDownLatch start = new CountDownLatch(1);

    Future<Boolean> approve = executor.submit(() -> {
        start.await();
        return tryApprove(approvalId);
    });

    Future<Boolean> reject = executor.submit(() -> {
        start.await();
        return tryReject(approvalId);
    });

    start.countDown();

    boolean approveWon = approve.get();
    boolean rejectWon = reject.get();

    assertThat((approveWon ? 1 : 0) + (rejectWon ? 1 : 0))
            .isEqualTo(1);

    assertThat(loadApproval(approvalId).getStatus())
            .isIn("APPROVED", "REJECTED");

    executor.shutdown();
}
```

该测试验证：

- 两个事务竞争同一条待审批记录。
- 只能有一个合法状态迁移成功。
- 不能同时批准和拒绝。
- 测试需要确保两个请求使用独立事务和真实数据库连接。

### 23.4 并发撤销与执行测试

准备 `APPROVED` 记录，让两个线程同时执行：

```text
线程 A：APPROVED -> REVOKED
线程 B：APPROVED -> EXECUTING
```

预期：

- 只能有一个条件更新成功。
- 如果撤销成功，执行服务不能产生业务副作用。
- 如果执行抢占成功，撤销不能直接修改状态。
- 执行已开始后，取消应走独立业务流程。

### 23.5 审批快照篡改测试

步骤：

1. 创建审批申请。
2. 保存 `requestPayload` 和 `requestHash`。
3. 模拟数据被修改或使用不同参数构造执行请求。
4. 调用执行入口。
5. 验证摘要不一致时拒绝执行。
6. 验证业务服务没有被调用。
7. 验证安全审计记录存在。

该测试验证：

**最终执行参数必须与审批通过的快照一致。**

### 23.6 执行超时测试

步骤：

1. 创建并批准审批。
2. 执行服务成功调用外部接口。
3. 模拟外部接口已经成功，但本地响应超时。
4. 重放执行请求。
5. 执行服务先查询外部执行状态或本地执行记录。
6. 不直接重新创建业务结果。

预期：

- 本地状态不能仅根据 HTTP 超时推断失败。
- 未确认执行结果前不能盲目重复调用。
- 外部系统支持幂等时复用稳定业务执行标识。
- 不支持幂等和查询的外部系统必须有人工核查或对账策略。

### 23.7 测试环境要求

建议：

- 单元测试：验证状态迁移、审批规则和摘要计算。
- Spring 集成测试：验证 SecurityContext、Controller、Service 和事务。
- PostgreSQL 集成测试：验证条件更新、唯一约束和并发竞争。
- 多实例测试：验证不同实例竞争同一审批记录。
- 故障注入测试：验证数据库提交后响应丢失、外部调用超时、消息重复投递。
- 安全测试：验证 IDOR、伪造审批人、跨租户、越权和过期重放。

不能用 H2 的测试结果替代 PostgreSQL 并发行为的验证。

---

## 24. 最终知识总结

### 24.1 HITL 的核心链路

```text
模型提出操作意图
    |
服务端验证请求
    |
创建不可变审批快照
    |
持久化 PENDING 审批记录
    |
真实审批人通过认证并审批
    |
服务端校验审批权限和状态
    |
进入 APPROVED
    |
执行入口再次检查有效期、摘要和资源状态
    |
幂等执行
    |
持久化执行结果
    |
追加审计记录
```

### 24.2 必须牢记的十条原则

1. 模型不是审批人。
2. Prompt 不能代替服务端授权。
3. 登录不代表拥有审批权限。
4. 审批人身份必须来自可信认证上下文。
5. 审批通过的是一份明确、不可随意修改的操作快照。
6. 审批有效期和执行有效期需要分别控制。
7. 审批 API 和执行 API 必须分离。
8. 状态迁移必须由服务端和数据库并发控制保障。
9. `@Transactional` 不能保证外部系统副作用原子性。
10. 审批记录、执行记录和审计历史必须可以关联追溯。

### 24.3 框架能力与业务能力边界

| 能力                  | 提供方                              |
| --------------------- | ----------------------------------- |
| `@Tool`、`@ToolParam` | Spring AI 1.1.8                     |
| `ToolContext`         | Spring AI 1.1.8                     |
| 用户身份认证          | Spring Security                     |
| 方法级权限            | Spring Security，需启用             |
| 审批人权限范围        | 业务应用                            |
| 审批状态机            | 业务应用                            |
| 审批有效期            | 业务应用 + 数据库                   |
| 审批内容摘要          | 业务应用                            |
| 数据库事务            | Spring 事务管理 + PostgreSQL        |
| 并发状态迁移          | PostgreSQL 条件更新、行锁、版本控制 |
| 执行幂等              | 业务应用 + 数据库约束               |
| 外部副作用可靠性      | Outbox、消费者幂等、补偿、对账      |
| 审计历史              | 业务应用 + 数据库及审计存储策略     |

---

## 25. 核心面试题及参考答案

### Q1：为什么模型不能自行批准自己提出的工具调用？

**参考答案：**

模型只能生成操作意图，它不是经过认证的业务主体，也不具备独立授权能力。如果允许模型调用 approve 工具，就相当于让提出申请的一方同时拥有审批权，破坏职责分离。

正确做法是模型只负责创建审批申请，审批必须由真实用户通过受保护的审批 API 完成，服务端再校验身份、权限、租户和审批范围。

### Q2：审批人身份如何由 Spring Security 可信地确认？

**参考答案：**

通过 Spring Security 的 `SecurityContextHolder` 获取当前 `Authentication`，从可信 `Principal` 中解析用户 ID 和租户信息。

不能信任前端传入的 `approverId`，也不能信任模型参数中的审批人 ID。身份认证只解决用户是谁，是否有权审批还需要业务授权校验。

### Q3：如何保证审批通过的参数与最终执行参数完全一致？

**参考答案：**

创建审批申请时，由服务端生成不可变审批快照，并对规范化后的操作内容计算 SHA-256 摘要。审批人看到的就是这份快照。

执行时重新计算摘要并比较，同时直接读取数据库中保存的审批快照作为执行输入，不再使用模型重新生成的参数。如果摘要不一致，拒绝执行。

### Q4：审批有效期如何防止过期请求重放？

**参考答案：**

服务端保存 `expiresAt`，并在审批和执行入口使用服务端或数据库时间校验。执行时使用带有有效期条件的数据库状态更新，要求记录仍处于 APPROVED 且没有过期。

定时任务只负责及时清理和更新过期状态，不能作为唯一的安全保障。

### Q5：为什么重复审批必须由服务端状态机控制？

**参考答案：**

模型、浏览器或网络可能重复发送审批请求。如果只依赖前端禁用按钮，无法防止请求重放和并发竞争。

服务端需要通过合法状态迁移和数据库条件更新控制，例如只有 `PENDING` 才能批准或拒绝。更新影响行数为零就说明本次迁移没有成功。

### Q6：已批准、已撤销和已执行的操作分别如何处理？

**参考答案：**

已批准但未执行的操作可以按业务规则撤销；已经撤销的操作不能再执行；已经执行的操作不能通过修改审批状态回滚。

如果执行后需要恢复业务状态，必须执行独立的补偿操作，并留下新的执行和审计记录。

### Q7：如何解决审批与执行之间的 TOCTOU 风险？

**参考答案：**

审批时检查通过，并不代表执行时目标资源状态没有变化。

执行前需要重新检查资源状态、租户、权限、审批有效期和快照摘要。对于关键资源，可以将审批时的资源版本号保存到快照中，执行时使用带版本条件的更新，防止资源被其他操作修改后仍执行旧审批。

### Q8：如何防止并发审批、并发撤销和重复执行？

**参考答案：**

使用 PostgreSQL 条件更新、行级锁、版本号和唯一约束。

批准和拒绝都要求当前状态是 PENDING；撤销和执行都要求当前状态是 APPROVED。多个请求竞争同一记录时，只有一个合法状态迁移能够成功。

执行还需要独立执行记录和幂等键，避免重复产生业务副作用。

### Q9：审批通过后执行失败，是否需要重新审批？

**参考答案：**

不能一概而论。

如果是明确的临时技术故障，且操作参数、目标资源状态、权限和审批有效期都没有变化，可以在原审批授权范围内安全重试。

如果参数发生变化、目标资源状态变化、权限被撤销、审批过期，或者外部执行结果未知，就不能盲目重试。需要查询执行状态，必要时重新审批或人工处理。

### Q10：如何保证审批记录、执行记录和审计记录可以追溯？

**参考答案：**

审批记录、执行记录和审计历史分别保存，通过 `approvalId`、`executionId`、`requestId` 和 `traceId` 关联。

审批状态更新、审计事件和 Outbox 事件可以在同一个数据库事务中提交。审计历史采用追加写入，限制修改和删除权限，并对敏感字段脱敏。

这样才能追踪谁申请、谁审批、谁执行、执行了什么，以及最终结果。

---

## 26. 学习验收清单

- [ ] 能够解释 Spring AI 1.1.8 与 Spring AI 2.1.0 原生 Tool Confirmation 的版本区别。
- [ ] 能够区分模型操作意图、用户确认、人工审批和业务执行。
- [ ] 能够从 SecurityContext 获取真实请求人和审批人身份。
- [ ] 能够设计请求人、审批人、执行主体的权限边界。
- [ ] 能够实现审批快照、requestHash 和参数绑定。
- [ ] 能够设计完整审批状态机及合法迁移。
- [ ] 能够实现拒绝、撤销、过期和重新申请路径。
- [ ] 能够通过 PostgreSQL 条件更新解决并发审批。
- [ ] 能够处理并发撤销与执行竞争。
- [ ] 能够将审批记录和执行记录分离。
- [ ] 能够结合幂等键防止重复执行。
- [ ] 能够解释 TOCTOU 风险及执行前复核。
- [ ] 能够解释事务、Outbox、补偿和对账的边界。
- [ ] 能够设计追加式审计历史。
- [ ] 能够编写真实 PostgreSQL 并发、超时和重放测试。

**最终目标：** 独立设计一套具备真实身份认证、审批权限隔离、不可变审批快照、有效期控制、状态机、撤销机制、幂等执行和完整审计能力的 Spring AI 高风险 Tool 审批系统。