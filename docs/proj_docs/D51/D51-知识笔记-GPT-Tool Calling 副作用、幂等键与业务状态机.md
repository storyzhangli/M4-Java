# Tool Calling 副作用、幂等键与业务状态机

> 技术基线：JDK 21 / Spring Boot 3.5.16 / Spring Security / Spring AI 1.1.8 / PostgreSQL 18.7 / pgvector 0.8.7 / Maven 3.9.16 / MyBatis-Plus 3.5.17  
>
> 适用场景：设备维修系统中的工单草稿创建、审批、状态变更及其他具有副作用的 Tool。  
>
> 核心原则：**模型可能重复提出工具调用，客户端可能重复提交请求，网络可能丢失响应，应用可能在执行中崩溃。服务端必须独立保障业务幂等性，不能依赖 Prompt、Tool Call ID 或模型自觉避免重复操作。**

---

## 一、副作用工具及风险分级

### 1.1 只读工具与副作用工具

Tool 是否具有副作用，关键不是方法名称，而是执行是否改变了系统状态或外部世界。

| 类型     | 典型操作                           | 是否改变状态 | 主要风险                           |
| -------- | ---------------------------------- | -----------: | ---------------------------------- |
| 只读查询 | 查询工单、查询库存                 |           否 | 越权读取、数据泄露、资源消耗       |
| 创建操作 | 创建工单草稿、创建维修申请         |           是 | 重复创建                           |
| 修改操作 | 修改工单描述、更新维修状态         |           是 | 覆盖更新、并发冲突                 |
| 删除操作 | 删除草稿、删除附件                 |           是 | 误删除、重复删除                   |
| 审批操作 | 批准、拒绝维修申请                 |           是 | 越权审批、重复审批                 |
| 资源操作 | 扣减库存、预留配件                 |           是 | 重复扣减、超卖                     |
| 外部操作 | 发送短信、发送邮件、调用第三方接口 |           是 | 重复通知、重复收费、外部状态不一致 |

只读工具通常可以重复执行，但也需要权限控制、限流和资源保护。

副作用工具必须额外考虑：

- 重复调用是否会产生重复业务记录。
- 同一个业务事件是否可能通过不同请求重复提交。
- 操作失败后是否允许重新执行。
- 执行结果不确定时如何查询原执行状态。
- 并发请求是否可能同时通过应用层检查。
- 外部系统是否支持幂等键。

### 1.2 Tool Call 不等于业务授权

必须区分三个概念：

1. 模型提出 Tool Call：模型表达了执行某个操作的意图。
2. 服务端接受 Tool Call：应用完成参数解析、身份验证、权限检查和业务规则检查。
3. 业务操作真正执行：数据库事务提交，或外部系统成功完成操作。

模型提出创建工单，不代表用户已经授权创建工单。

模型提出审批工单，也不代表模型拥有审批权限。

因此，副作用工具不能把模型生成的参数当成用户授权凭证。

例如，以下参数都不能由模型决定：

- `userId`
- `tenantId`
- `operatorId`
- `role`
- `approvedBy`
- `isAdmin`

这些值应当从服务端可信认证上下文获取。

Spring AI 1.1.8 提供 `ToolContext`，可以传递不暴露给模型的工具执行上下文。可以通过它传递服务端构造的用户、租户和请求范围信息，但必须确保这些数据来自可信认证流程，而不是用户可控的 Prompt。

官方资料：

Spring AI 1.1.8 ToolContext API | Spring AI 1.1.8 工具上下文 API：[完整 API 文档](https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html)

### 1.3 副作用风险分级

| 风险级别 | 操作示例                       | 建议控制                                           |
| -------- | ------------------------------ | -------------------------------------------------- |
| 低       | 创建待审批草稿                 | 身份验证、权限检查、幂等键、业务唯一约束           |
| 中       | 修改工单、撤销草稿             | 幂等控制、状态机、版本检查、审计                   |
| 高       | 批准工单、扣减库存             | 强权限检查、业务确认、状态机、审计、并发控制       |
| 极高     | 付款、批量删除、不可逆外部操作 | 人工确认、审批流程、限额、二次授权、对账和补偿机制 |

高风险操作可以设计成两阶段：

```text
模型提出操作意图
       |
       v
服务端生成操作预览
       |
       v
展示操作对象、影响范围和参数
       |
       v
真实用户确认 / 有权限人员审批
       |
       v
服务端再次检查权限与业务状态
       |
       v
执行副作用操作
```

注意：用户确认不能替代服务端权限检查。确认之后，服务端仍然需要验证当前用户是否有权执行该操作，以及业务状态是否仍允许执行。

### 1.4 为什么不能用模型调用次数控制写操作

以下方案都不可靠：

- 在 Prompt 中要求模型只调用一次。
- 要求模型记住之前是否调用过工具。
- 认为同一个 Tool Call ID 不会重复出现。
- 认为 Agent 框架不会自动重试。
- 认为 HTTP 客户端不会重复发送请求。

模型可能重新规划，客户端可能重试，网络可能超时，应用可能崩溃。

**模型负责提出操作意图，服务端负责保障操作只产生符合业务规则的结果。**

---

## 二、幂等性与幂等键

### 2.1 什么是幂等性

幂等性描述的是：对于同一个逻辑请求，重复执行不会产生额外的业务副作用，并且能够返回可识别的原执行结果。

可以用数学表达：

\[
f(f(x)) = f(x)
\]

但工程中的幂等性不只是返回值相同，更重要的是重复请求不能重复产生业务影响。

例如：

第一次调用：

```text
createTicketDraft
    |
    v
创建工单草稿 T1001
```

第二次提交同一个逻辑请求：

```text
createTicketDraft
    |
    v
识别到原请求已经成功
    |
    v
返回原工单草稿 T1001
```

而不是再次创建 T1002。

### 2.2 必须区分五种重复

| 重复层次               | 具体含义                           | 主要控制手段                   |
| ---------------------- | ---------------------------------- | ------------------------------ |
| HTTP 请求重复提交      | 客户端再次发送相同请求             | 请求幂等键                     |
| Tool Call 重复发起     | 模型或 Agent 再次请求工具          | 服务端幂等入口                 |
| 业务服务重复执行       | 同一业务逻辑被多次调用             | 幂等记录、业务唯一键           |
| 数据库事务重复提交     | 客户端无法确认上次事务是否提交     | 查询原执行结果、唯一约束       |
| 外部系统重复产生副作用 | 第三方接口重复执行发送、扣款等操作 | 外部幂等键、Outbox、对账和补偿 |

这些问题相互关联，但不是同一个问题。

例如，HTTP 请求幂等键只能帮助识别同一个请求，无法自动识别不同请求是否属于同一个业务事件。

### 2.3 幂等键的作用

幂等键（Idempotency Key）用于标识一次逻辑业务请求。

例如：

```text
idempotencyKey = 8d57f3a1-...
```

第一次提交时：

```text
key = K001
requestHash = H001
result = T1001
```

第二次提交：

```text
key = K001
requestHash = H001
```

服务端发现幂等键和请求摘要一致，就返回原执行结果。

如果第二次提交：

```text
key = K001
requestHash = H002
```

说明相同幂等键被用于不同请求，应拒绝，而不是复用第一次的执行结果。

### 2.4 幂等键由谁生成

| 生成方     | 适用场景                             | 注意事项                                           |
| ---------- | ------------------------------------ | -------------------------------------------------- |
| 客户端生成 | HTTP 请求重试、前端重复提交          | 客户端必须在重试时复用原键                         |
| 服务端生成 | 服务端内部任务、无可靠客户端键的场景 | 服务端需要持久化并向调用方返回                     |
| 业务键生成 | 业务事件天然具有唯一标识             | 必须符合业务唯一性规则，不能简单拿随机请求 ID 代替 |

对于 Spring AI 副作用 Tool，建议区分：

- HTTP 请求入口：由调用方提供或由服务端生成请求幂等键。
- Tool 执行入口：使用服务端维护的业务请求标识或可靠幂等键。
- 业务唯一性：由服务端根据业务规则计算业务唯一键。

不要让模型自由生成一个随机字符串，就认为它可以保证业务幂等。

### 2.5 幂等键作用域

幂等键不应该只在全局范围内使用一个字符串。

建议使用以下作用域：

```text
tenant_id
+ actor_id
+ tool_name
+ idempotency_key
```

其中：

- `tenant_id`：租户隔离。
- `actor_id`：调用主体隔离。
- `tool_name`：工具类型隔离。
- `idempotency_key`：请求唯一标识。

为什么需要作用域？

假设两个租户都提交：

```text
idempotencyKey = K001
```

如果只使用 `idempotency_key` 作为唯一键，两个租户可能发生不必要的冲突。

如果没有用户隔离，也可能出现一个用户错误地复用另一个用户的请求结果。

实际是否把 `actor_id` 纳入作用域，需要结合业务语义决定：如果同一租户内不同用户提交的同一逻辑事件应该合并，业务唯一性就不能简单地包含用户 ID；但请求幂等记录仍然应明确调用主体和权限边界。

### 2.6 幂等记录状态

建议至少区分：

| 状态             | 含义                     | 重复请求处理                   |
| ---------------- | ------------------------ | ------------------------------ |
| PROCESSING       | 请求正在执行             | 返回处理中或查询执行状态       |
| SUCCEEDED        | 执行成功                 | 返回原结果                     |
| FAILED_RETRYABLE | 确定失败且允许重试       | 根据策略使用原键重试           |
| FAILED_FINAL     | 确定失败且不允许自动重试 | 返回原失败结果                 |
| UNKNOWN          | 无法确定操作是否完成     | 禁止盲目重新执行，先对账或查询 |

`UNKNOWN` 特别重要。

例如，数据库事务已经提交，但应用在返回响应前崩溃。调用方只知道超时，无法判断业务是否成功。

这时不能把超时直接标记为失败。

### 2.7 幂等键生命周期

幂等记录不能在业务结果仍然可能被重放时随意删除。

建议：

1. 明确业务允许的最大重试窗口。
2. 幂等记录至少覆盖该窗口。
3. 对高价值业务保留长期业务唯一约束。
4. 历史记录归档时保留可查询的唯一标识或墓碑记录。
5. 清理前评估客户端、消息队列、Agent 是否仍可能重放历史请求。

**幂等记录过期不等于业务事件可以再次创建。**

例如，工单创建请求的幂等记录过期后，业务唯一键仍应阻止同一设备、同一故障事件再次生成有效草稿。

### 2.8 幂等键安全

幂等键虽然不是密码，但仍然属于需要保护的请求标识。

需要注意：

- 使用足够随机的标识，避免容易猜测。
- 不要把幂等键当作身份认证凭证。
- 不能仅凭知道幂等键就返回敏感业务结果。
- 幂等键必须与用户、租户和工具作用域关联。
- 对请求参数计算摘要，防止同键异参。
- 避免将原始敏感参数直接写入日志。
- 限制幂等键长度和字符集，防止异常输入消耗资源。

---

## 三、请求重放与故障恢复

### 3.1 请求重放不等于重新执行

请求重放（Request Replay）是再次提交同一个逻辑请求。

重新执行（Re-execution）是再次真正执行业务操作。

两者必须区分。

```text
第一次请求
   |
   v
创建草稿 T1001
   |
   v
数据库提交成功
   |
   v
响应返回途中网络断开
   |
   v
客户端超时并重试
   |
   v
服务端查询幂等记录
   |
   v
发现 SUCCEEDED
   |
   v
返回原草稿 T1001
```

第二次请求只是重新获取第一次执行的结果，并没有再次创建草稿。

### 3.2 典型故障场景

| 场景                               | 实际情况                     | 正确处理                     |
| ---------------------------------- | ---------------------------- | ---------------------------- |
| 请求发送成功，响应丢失             | 服务端可能已经执行成功       | 使用原幂等键查询             |
| 数据库提交成功，Tool Result 未返回 | 业务数据已经存在             | 返回原业务结果               |
| 工具执行超时                       | 不确定执行是否完成           | 查询幂等记录和业务记录       |
| 模型再次发起相同 Tool Call         | 可能是重试，也可能是新请求   | 使用稳定的服务端业务请求标识 |
| Agent 自动重试                     | 同一业务动作可能重复调用     | 服务端幂等控制               |
| 应用进程执行中崩溃                 | 事务可能回滚，也可能已经提交 | 恢复后查询数据库             |
| 两个请求同时使用同一业务键         | 发生并发竞争                 | 数据库唯一约束兜底           |

### 3.3 为什么超时不代表失败

超时只说明调用方在规定时间内没有收到结果。

它不能证明：

- 服务端没有收到请求。
- 服务端没有执行业务逻辑。
- 数据库事务没有提交。
- 第三方系统没有完成操作。

因此：

```text
Timeout != Failure
```

更准确地说：

```text
Timeout = Result Unknown
```

对副作用操作，未知结果不能直接触发重新创建。

### 3.4 安全重试策略

| 操作类型                 | 是否建议自动重试 | 前置条件               |
| ------------------------ | ---------------- | ---------------------- |
| 只读查询                 | 通常可以         | 限流、超时控制         |
| 幂等记录查询             | 可以             | 使用原请求标识         |
| 数据库内幂等写入         | 可以有限重试     | 唯一约束和事务正确     |
| 第三方支持幂等键的写操作 | 可以有限重试     | 必须复用相同外部幂等键 |
| 第三方不支持幂等的写操作 | 不应盲目重试     | 先查询、对账或人工确认 |
| 支付、扣款等高风险操作   | 不应盲目重试     | 通过交易状态查询确认   |

重试应有明确预算：

- 最大重试次数。
- 指数退避。
- 随机抖动（Jitter）。
- 总体执行时间限制。
- 用户和租户级调用配额。
- 单工具并发限制。

重试次数必须由服务端控制，不能完全交给模型决定。

### 3.5 PROCESSING 状态如何处理

假设第一次请求已经写入幂等记录：

```text
K001 -> PROCESSING
```

第二次相同请求到达时，有几种处理方式：

**方案 A：短时间等待**

适用于预期很快完成的数据库操作。

等待有限时间，成功后返回原结果；超过等待时间则返回处理中。

**方案 B：返回处理中**

```json
{
  "success": false,
  "code": "REQUEST_PROCESSING",
  "message": "请求正在处理中，请稍后查询",
  "retryable": true
}
```

客户端通过查询接口检查原请求状态。

**方案 C：接管过期任务**

适用于异步执行任务。

必须具有租约、执行者标识、租约过期时间和安全的接管机制。

但不能简单地认为 PROCESSING 超时就可以重新执行。原执行者可能仍在运行，或者外部系统已经完成操作。

对于数据库事务内同步创建草稿的场景，推荐让幂等记录和草稿在同一个事务中提交。事务提交前，其他事务通常无法看到这条未提交记录；并发竞争由唯一约束协调。

对于需要长时间执行的异步任务，则应采用独立任务状态和租约机制，不能把数据库事务长期保持为 PROCESSING。

---

## 四、技术幂等性与业务唯一性

### 4.1 两者的区别

**技术幂等性：**

相同逻辑请求重复执行，不产生额外副作用，并能够返回原执行结果。

**业务唯一性：**

根据业务规则判断多个请求是否属于同一个业务事件。即使请求 ID 和幂等键不同，也不能重复创建有效业务记录。

| 对比项         | 技术幂等性           | 业务唯一性               |
| -------------- | -------------------- | ------------------------ |
| 识别对象       | 同一个逻辑请求       | 同一个业务事件           |
| 核心标识       | 幂等键               | 业务唯一键               |
| 解决问题       | 请求重复执行         | 不同请求重复表达同一事件 |
| 是否依赖客户端 | 通常需要稳定请求标识 | 由服务端业务规则计算     |
| 数据库保障     | 幂等记录唯一约束     | 业务表唯一约束           |
| 典型场景       | 网络重试             | 同一设备同一故障重复报修 |

### 4.2 工单业务唯一键设计

设备维修系统中，工单草稿的业务唯一性可以根据以下字段计算：

```text
tenant_id
+ device_id
+ fault_type
+ fault_window
+ reporter_id
```

但是，是否应该包含 `reporter_id`，需要业务规则决定。

例如：

- 如果同一设备在同一故障窗口内，不允许任何用户重复报修，则不应把 `reporter_id` 纳入业务唯一键。
- 如果允许不同用户针对同一故障分别提交申请，则需要把用户纳入业务唯一键。
- 如果一个故障窗口可以存在多个不同故障类型的申请，则需要纳入 `fault_type`。

业务唯一键不是技术人员随意拼接几个字段，而是对业务重复事件的正式定义。

### 4.3 故障窗口如何定义

不能简单使用请求时间戳作为业务唯一键。

因为两个请求可能在几秒内提交同一个故障，也可能因为重试间隔导致时间不同。

可以设计固定故障窗口：

```text
fault_window_start
fault_window_end
```

例如：

```text
设备 D100
故障类型 MOTOR_OVERHEAT
故障窗口 2026-12-04 08:00 ~ 2026-12-04 10:00
```

在同一个业务窗口内，同一设备的相同故障只能创建一个有效草稿。

如果故障事件的开始时间无法可靠确定，则需要由业务服务端根据设备告警记录、维修事件或人工确认生成故障事件 ID。

不要让模型直接决定用于数据库唯一约束的最终业务时间窗口。

### 4.4 两类键的对比

| 场景                   | 幂等键 | 业务唯一键 | 预期结果                 |
| ---------------------- | ------ | ---------- | ------------------------ |
| 相同请求重试           | 相同   | 相同       | 返回原结果               |
| 同一请求换了幂等键     | 不同   | 相同       | 业务唯一约束阻止重复草稿 |
| 同一幂等键修改参数     | 相同   | 可能不同   | 拒绝请求                 |
| 不同设备、不同故障     | 不同   | 不同       | 允许创建                 |
| 同一设备、同一故障事件 | 不同   | 相同       | 返回或关联已有草稿       |

### 4.5 为什么应用层先查询再插入不可靠

错误做法：

```java
if (!ticketMapper.existsByBusinessKey(businessKey)) {
    ticketMapper.insert(ticket);
}
```

两个并发事务可能发生：

```text
事务 A                     事务 B
  |                          |
  v                          v
查询：不存在               查询：不存在
  |                          |
  v                          v
准备插入                   准备插入
  |                          |
  v                          v
插入成功                   插入成功
```

如果数据库没有唯一约束，就可能产生重复业务记录。

因此：

**应用层先查询只能优化正常流程，数据库唯一约束才是并发一致性的最终保障。**

PostgreSQL 的 UNIQUE 约束可以约束单列或多列组合，并自动建立唯一 B-tree 索引。对部分有效记录的唯一性，可以使用部分唯一索引。

官方资料：

Constraints | PostgreSQL 18 约束：[完整文档](https://www.postgresql.org/docs/18/ddl-constraints.html)

---

## 五、业务状态机与状态迁移

### 5.1 状态机的基本概念

状态机由以下要素组成：

- 状态（State）：业务对象当前所处阶段。
- 事件（Event）：触发状态变化的动作。
- 状态迁移（Transition）：从一个状态变化到另一个状态。
- 迁移条件（Guard）：是否允许执行迁移。
- 副作用（Action）：状态迁移成功后执行的业务动作。

例如：

```text
DRAFT --SUBMIT--> PENDING_APPROVAL
```

表示草稿提交审批后，状态变为待审批。

状态机的价值是把合法业务流程明确下来，防止工具任意修改状态。

### 5.2 工单草稿状态设计

本案例定义以下状态：

| 状态             | 含义   | 允许操作                       |
| ---------------- | ------ | ------------------------------ |
| DRAFT            | 草稿   | 编辑、提交、撤销               |
| PENDING_APPROVAL | 待审批 | 批准、拒绝、撤销（按业务规则） |
| APPROVED         | 已批准 | 后续业务处理，不允许重复审批   |
| REJECTED         | 已拒绝 | 查看、按规则重新提交           |
| REVOKED          | 已撤销 | 查看，不允许继续审批           |

### 5.3 状态迁移表

| 当前状态         | 事件     | 目标状态         | 执行主体             | 条件           |
| ---------------- | -------- | ---------------- | -------------------- | -------------- |
| DRAFT            | EDIT     | DRAFT            | 创建人或授权人员     | 未提交审批     |
| DRAFT            | SUBMIT   | PENDING_APPROVAL | 创建人或授权人员     | 数据完整       |
| DRAFT            | REVOKE   | REVOKED          | 创建人或授权人员     | 尚未提交审批   |
| PENDING_APPROVAL | APPROVE  | APPROVED         | 有审批权限的人员     | 审批条件满足   |
| PENDING_APPROVAL | REJECT   | REJECTED         | 有审批权限的人员     | 填写拒绝原因   |
| PENDING_APPROVAL | REVOKE   | REVOKED          | 按业务规则授权的主体 | 尚未审批       |
| REJECTED         | RESUBMIT | PENDING_APPROVAL | 创建人或授权人员     | 已完成必要修改 |
| APPROVED         | APPROVE  | 非法             | 任何主体             | 已经审批       |
| REVOKED          | APPROVE  | 非法             | 任何主体             | 已撤销         |

### 5.4 状态机图

```mermaid
stateDiagram-v2
    [*] --> DRAFT

    DRAFT --> DRAFT: EDIT
    DRAFT --> PENDING_APPROVAL: SUBMIT
    DRAFT --> REVOKED: REVOKE

    PENDING_APPROVAL --> APPROVED: APPROVE
    PENDING_APPROVAL --> REJECTED: REJECT
    PENDING_APPROVAL --> REVOKED: REVOKE

    REJECTED --> PENDING_APPROVAL: RESUBMIT

    APPROVED --> [*]
    REVOKED --> [*]
```

注意：这里的终态含义是本示例业务流程不再从这些状态迁出，不代表数据库记录被删除。

### 5.5 为什么不能用多个 Boolean 表示复杂状态

错误设计：

```java
private boolean approved;
private boolean rejected;
private boolean revoked;
private boolean pending;
```

这种设计容易出现矛盾组合：

```text
approved = true
rejected = true
revoked = true
```

这些字段可能同时为 true，但业务上不合法。

更合理的设计：

```java
public enum TicketStatus {
    DRAFT,
    PENDING_APPROVAL,
    APPROVED,
    REJECTED,
    REVOKED
}
```

一个状态字段表达当前状态，再通过状态迁移规则约束变化。

### 5.6 防止并发状态覆盖

假设两个审批人员同时读取：

```text
status = PENDING_APPROVAL
version = 3
```

人员 A 执行批准，人员 B 执行拒绝。

如果没有并发控制，可能出现后提交的操作覆盖前一个操作。

可以使用版本号：

```sql
UPDATE ticket_draft
SET status = 'APPROVED',
    version = version + 1,
    updated_at = now()
WHERE id = :id
  AND status = 'PENDING_APPROVAL'
  AND version = :expected_version;
```

如果更新行数为 0，说明状态或版本已经变化，需要重新读取并判断。

也可以只使用状态条件：

```sql
UPDATE ticket_draft
SET status = 'APPROVED',
    version = version + 1
WHERE id = :id
  AND status = 'PENDING_APPROVAL';
```

如果业务允许同一状态只能被成功迁移一次，这种条件更新已经能阻止第二次审批成功。

版本号则可以进一步防止其他字段被并发覆盖。

### 5.7 状态迁移与历史记录

不要只保存当前状态。

建议单独记录状态变化历史：

```text
ticket_status_history
```

记录：

- 工单 ID。
- 原状态。
- 新状态。
- 触发事件。
- 操作主体。
- 操作时间。
- 操作原因。
- 关联请求 ID。
- 关联幂等键。
- 版本号。

状态历史可以用于审计、问题追踪和业务恢复。

---

## 六、PostgreSQL 数据库设计

### 6.1 核心表结构

本案例设计三张核心表：

1. `tool_idempotency_record`：记录技术幂等请求。
2. `ticket_draft`：保存工单草稿和业务唯一性。
3. `ticket_status_history`：记录状态迁移历史。

另有可选的 `outbox_event` 用于可靠发布事件。

### 6.2 幂等记录表

```sql
CREATE TABLE tool_idempotency_record (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    tenant_id           VARCHAR(64) NOT NULL,
    actor_id            VARCHAR(64) NOT NULL,
    tool_name           VARCHAR(100) NOT NULL,
    idempotency_key     VARCHAR(128) NOT NULL,

    request_hash        CHAR(64) NOT NULL,

    status              VARCHAR(32) NOT NULL,

    business_id         BIGINT,

    result_snapshot     JSONB,

    error_code          VARCHAR(64),

    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at          TIMESTAMPTZ,

    CONSTRAINT uk_tool_idempotency_scope
        UNIQUE (
            tenant_id,
            actor_id,
            tool_name,
            idempotency_key
        ),

    CONSTRAINT ck_tool_idempotency_status
        CHECK (
            status IN (
                'PROCESSING',
                'SUCCEEDED',
                'FAILED_RETRYABLE',
                'FAILED_FINAL',
                'UNKNOWN'
            )
        )
);
```

关键设计：

- 通过组合唯一约束限制幂等键作用域。
- `request_hash` 用于识别同键异参。
- `business_id` 关联业务结果。
- `result_snapshot` 可保存可安全复用的结果快照。
- `expires_at` 用于清理策略。

`result_snapshot` 不应无条件保存完整敏感业务对象。应当只保存必要且允许重放的结果字段。

### 6.3 工单草稿表

```sql
CREATE TABLE ticket_draft (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    tenant_id           VARCHAR(64) NOT NULL,
    device_id           VARCHAR(64) NOT NULL,

    fault_type          VARCHAR(64) NOT NULL,

    fault_window_start  TIMESTAMPTZ NOT NULL,
    fault_window_end    TIMESTAMPTZ NOT NULL,

    reporter_id         VARCHAR(64) NOT NULL,

    description         VARCHAR(1000),

    status              VARCHAR(32) NOT NULL DEFAULT 'DRAFT',

    version             BIGINT NOT NULL DEFAULT 0,

    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT ck_ticket_draft_status
        CHECK (
            status IN (
                'DRAFT',
                'PENDING_APPROVAL',
                'APPROVED',
                'REJECTED',
                'REVOKED'
            )
        ),

    CONSTRAINT ck_ticket_fault_window
        CHECK (fault_window_end > fault_window_start)
);
```

### 6.4 业务唯一约束

假设业务规则是：

> 同一租户、同一设备、同一故障类型、同一故障窗口，只允许存在一份有效工单草稿；不同用户针对同一故障事件不能重复创建。

可以建立部分唯一索引：

```sql
CREATE UNIQUE INDEX uk_ticket_active_fault_event
ON ticket_draft (
    tenant_id,
    device_id,
    fault_type,
    fault_window_start,
    fault_window_end
)
WHERE status IN (
    'DRAFT',
    'PENDING_APPROVAL',
    'APPROVED'
);
```

这里的规则意味着：

- 草稿、待审批、已批准记录占用业务唯一性。
- 被拒绝、已撤销记录不再占用该唯一性。
- 如果拒绝或撤销后不允许重新创建，则需要调整业务规则和索引范围。
- 如果希望重新提交原记录，应优先通过状态迁移，而不是创建新记录。

**部分唯一索引的状态范围必须与真实业务规则一致。**

注意：这个示例使用精确相等的故障窗口字段。若业务定义的是时间区间重叠，而不是完全相同的窗口，普通组合 UNIQUE 不能表达任意区间重叠，需要进一步评估 PostgreSQL 范围类型与 EXCLUDE 约束，或者通过稳定的故障事件 ID 建立唯一约束。

### 6.5 状态历史表

```sql
CREATE TABLE ticket_status_history (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    tenant_id           VARCHAR(64) NOT NULL,
    ticket_id           BIGINT NOT NULL,

    from_status         VARCHAR(32),
    to_status           VARCHAR(32) NOT NULL,

    event_type          VARCHAR(64) NOT NULL,

    actor_id            VARCHAR(64) NOT NULL,

    request_id          VARCHAR(128),
    idempotency_key     VARCHAR(128),

    version             BIGINT NOT NULL,

    reason              VARCHAR(1000),

    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_ticket_status_history
        FOREIGN KEY (ticket_id)
        REFERENCES ticket_draft(id)
);
```

状态更新和历史记录必须放在同一个数据库事务中。

否则可能出现：

- 工单状态已经更新，历史记录没有写入。
- 历史记录已经写入，工单状态更新失败。

### 6.6 Outbox 事件表

如果创建草稿后需要通知其他系统，可以增加：

```sql
CREATE TABLE outbox_event (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    event_id        VARCHAR(128) NOT NULL UNIQUE,

    aggregate_type  VARCHAR(64) NOT NULL,
    aggregate_id    VARCHAR(64) NOT NULL,

    event_type      VARCHAR(100) NOT NULL,
    payload         JSONB NOT NULL,

    status          VARCHAR(32) NOT NULL DEFAULT 'NEW',

    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at    TIMESTAMPTZ
);
```

工单草稿和 Outbox 事件在同一个数据库事务内写入。

后台发布器读取 Outbox，向消息系统发送事件。

消息发送成功后更新发布状态。

但消息可能重复投递，因此消费者也必须通过 `event_id` 或业务事件 ID 做幂等处理。

---

## 七、Spring Boot + MyBatis-Plus 工程实现

### 7.1 工程分层

建议划分为：

```text
Tool Adapter
    |
    v
Application Service
    |
    +---- Idempotency Service
    |
    +---- Business Deduplication
    |
    +---- Authorization Service
    |
    v
Transaction Boundary
    |
    +---- Idempotency Mapper
    |
    +---- Ticket Draft Mapper
    |
    +---- Status History Mapper
    |
    +---- Outbox Mapper
    |
    v
PostgreSQL
```

职责划分：

| 层                    | 责任                               |
| --------------------- | ---------------------------------- |
| Tool Adapter          | 接收模型参数、可信上下文、参数转换 |
| Application Service   | 编排业务操作                       |
| Idempotency Service   | 检查幂等键和请求摘要               |
| Authorization Service | 用户、租户、业务资源权限           |
| State Machine         | 校验状态迁移                       |
| Mapper                | 数据库读写                         |
| PostgreSQL            | 唯一约束、事务、条件更新           |
| Outbox Publisher      | 可靠发布数据库事务产生的事件       |

### 7.2 请求 DTO

```java
public record CreateTicketDraftRequest(
        String deviceId,
        String faultType,
        Instant faultWindowStart,
        Instant faultWindowEnd,
        String description
) {
}
```

DTO 不包含：

```text
tenantId
reporterId
operatorId
approvedBy
status
version
```

这些字段由服务端确定，不能由模型直接指定。

### 7.3 响应 DTO

```java
public record CreateTicketDraftResult(
        boolean success,
        String code,
        String message,
        Long ticketId,
        String status,
        boolean replayed
) {
}
```

`replayed` 表示本次响应是否复用了之前的执行结果。

例如：

```json
{
  "success": true,
  "code": "SUCCESS",
  "message": "工单草稿创建成功",
  "ticketId": 1001,
  "status": "DRAFT",
  "replayed": true
}
```

不要向模型返回数据库异常、SQL 内容、堆栈或内部实现细节。

### 7.4 请求摘要

相同幂等键必须对应相同逻辑请求。

可以对规范化后的业务参数计算 SHA-256 摘要：

```java
public String calculateRequestHash(
        CreateTicketDraftRequest request
) {
    String canonical = String.join("|",
            normalize(request.deviceId()),
            normalize(request.faultType()),
            request.faultWindowStart().toString(),
            request.faultWindowEnd().toString(),
            normalize(request.description())
    );

    return DigestUtils.sha256Hex(canonical);
}

private String normalize(String value) {
    return value == null ? "" : value.trim();
}
```

这是示意代码。生产实现需要明确：

- 字段顺序固定。
- 时间统一时区和精度。
- 空值与空字符串语义明确。
- 字符串是否允许规范化必须由业务规则决定。
- 不同字段不能因为简单拼接产生歧义。

更稳妥的实现是使用稳定的规范化序列化格式，并对序列化结果计算摘要。

请求摘要只用于检测请求参数是否一致，不用于身份认证或防止恶意篡改。

### 7.5 事务内创建草稿

下面展示关键事务边界。代码重点是数据库内的一致性，不包含外部 HTTP 调用。

```java
@Service
@RequiredArgsConstructor
public class TicketDraftApplicationService {

    private final IdempotencyMapper idempotencyMapper;
    private final TicketDraftMapper ticketDraftMapper;
    private final TicketStatusHistoryMapper historyMapper;
    private final OutboxMapper outboxMapper;

    @Transactional(rollbackFor = Exception.class)
    public CreateTicketDraftResult create(
            Actor actor,
            String idempotencyKey,
            String requestHash,
            CreateTicketDraftRequest request
    ) {
        // 1. 检查同一作用域下的幂等记录
        IdempotencyRecord existing =
                idempotencyMapper.selectByScope(
                        actor.tenantId(),
                        actor.actorId(),
                        "createTicketDraft",
                        idempotencyKey
                );

        if (existing != null) {
            return handleExisting(
                    existing,
                    requestHash
            );
        }

        // 2. 尝试创建幂等记录
        // 依赖数据库唯一约束解决并发竞争
        int inserted = idempotencyMapper.insertIfAbsent(
                actor.tenantId(),
                actor.actorId(),
                "createTicketDraft",
                idempotencyKey,
                requestHash
        );

        if (inserted == 0) {
            // 并发请求可能已经插入相同幂等键
            // 应重新读取并按原记录状态处理
            IdempotencyRecord concurrent =
                    idempotencyMapper.selectByScope(
                            actor.tenantId(),
                            actor.actorId(),
                            "createTicketDraft",
                            idempotencyKey
                    );

            if (concurrent == null) {
                throw new IllegalStateException(
                        "Idempotency record unavailable"
                );
            }

            return handleExisting(
                    concurrent,
                    requestHash
            );
        }

        // 3. 根据业务唯一键查找已有有效草稿
        TicketDraft existingDraft =
                ticketDraftMapper.selectActiveByBusinessKey(
                        actor.tenantId(),
                        request.deviceId(),
                        request.faultType(),
                        request.faultWindowStart(),
                        request.faultWindowEnd()
                );

        if (existingDraft != null) {
            // 不同幂等键也不能重复创建同一业务事件
            CreateTicketDraftResult result =
                    new CreateTicketDraftResult(
                            true,
                            "EXISTING_BUSINESS_EVENT",
                            "该故障事件已有有效工单草稿",
                            existingDraft.getId(),
                            existingDraft.getStatus(),
                            false
                    );

            idempotencyMapper.markSucceeded(
                    actor.tenantId(),
                    actor.actorId(),
                    "createTicketDraft",
                    idempotencyKey,
                    existingDraft.getId(),
                    result
            );

            return result;
        }

        // 4. 创建业务草稿
        TicketDraft draft = new TicketDraft();
        draft.setTenantId(actor.tenantId());
        draft.setDeviceId(request.deviceId());
        draft.setFaultType(request.faultType());
        draft.setFaultWindowStart(
                request.faultWindowStart()
        );
        draft.setFaultWindowEnd(
                request.faultWindowEnd()
        );
        draft.setReporterId(actor.actorId());
        draft.setDescription(request.description());
        draft.setStatus("DRAFT");
        draft.setVersion(0L);

        try {
            ticketDraftMapper.insert(draft);
        } catch (DuplicateKeyException ex) {
            // 业务唯一约束最终兜底
            // 生产代码应区分具体约束名称，
            // 不应把所有唯一键冲突都当成业务重复。
            throw ex;
        }

        // 5. 写入状态历史
        historyMapper.insertCreated(
                actor.tenantId(),
                draft.getId(),
                actor.actorId(),
                idempotencyKey
        );

        // 6. 写入 Outbox
        outboxMapper.insertTicketDraftCreated(
                draft.getId(),
                actor.tenantId()
        );

        // 7. 幂等记录更新为成功
        CreateTicketDraftResult result =
                new CreateTicketDraftResult(
                        true,
                        "SUCCESS",
                        "工单草稿创建成功",
                        draft.getId(),
                        draft.getStatus(),
                        false
                );

        idempotencyMapper.markSucceeded(
                actor.tenantId(),
                actor.actorId(),
                "createTicketDraft",
                idempotencyKey,
                draft.getId(),
                result
        );

        return result;
    }

    private CreateTicketDraftResult handleExisting(
            IdempotencyRecord existing,
            String requestHash
    ) {
        if (!existing.getRequestHash()
                .equals(requestHash)) {
            return new CreateTicketDraftResult(
                    false,
                    "IDEMPOTENCY_KEY_CONFLICT",
                    "相同幂等键不能用于不同请求参数",
                    null,
                    null,
                    false
            );
        }

        if ("SUCCEEDED".equals(existing.getStatus())) {
            return existing.toResult(true);
        }

        if ("PROCESSING".equals(existing.getStatus())) {
            return new CreateTicketDraftResult(
                    false,
                    "REQUEST_PROCESSING",
                    "请求正在处理中",
                    null,
                    null,
                    false
            );
        }

        if ("UNKNOWN".equals(existing.getStatus())) {
            return new CreateTicketDraftResult(
                    false,
                    "RESULT_UNKNOWN",
                    "执行结果尚未确认，请先查询原请求状态",
                    null,
                    null,
                    false
            );
        }

        return new CreateTicketDraftResult(
                false,
                "REQUEST_NOT_RETRYABLE",
                "原请求不能自动重试",
                null,
                null,
                false
        );
    }
}
```

说明：

1. `Actor` 是服务端认证上下文解析后的主体对象。
2. Mapper 方法是项目需要实现的数据库操作，不是 MyBatis-Plus 内置方法。
3. `insertIfAbsent` 必须由 PostgreSQL 唯一约束和 `ON CONFLICT` 实现。
4. `DuplicateKeyException` 可能来自不同唯一约束，必须识别具体约束名称，分别处理幂等键冲突和业务唯一键冲突。
5. 示例中的异常处理展示了业务边界，生产代码需要补充数据库冲突后的结果查询与事务恢复策略。
6. 如果在同一事务内插入幂等记录后发生未处理异常，幂等记录和业务记录会一起回滚；不能在回滚后声称该记录仍处于 PROCESSING。
7. 该同步事务适合数据库内快速操作，不适合在事务中等待模型、第三方 HTTP 或长时间人工审批。

### 7.6 PostgreSQL ON CONFLICT

推荐使用：

```sql
INSERT INTO tool_idempotency_record (
    tenant_id,
    actor_id,
    tool_name,
    idempotency_key,
    request_hash,
    status
)
VALUES (
    :tenantId,
    :actorId,
    :toolName,
    :idempotencyKey,
    :requestHash,
    'PROCESSING'
)
ON CONFLICT (
    tenant_id,
    actor_id,
    tool_name,
    idempotency_key
)
DO NOTHING;
```

根据受影响行数判断是否成功插入：

- `1`：本次请求成功取得该幂等键。
- `0`：该作用域下已有记录，需要读取原记录。

不要在 `ON CONFLICT DO UPDATE` 中无条件覆盖原 `request_hash`，否则可能把同键异参请求覆盖成新请求。

PostgreSQL 18 `INSERT` 支持 `ON CONFLICT`，可以指定唯一约束冲突后的行为。

官方资料：

INSERT | PostgreSQL 18 插入数据：[完整文档](https://www.postgresql.org/docs/18/sql-insert.html)

### 7.7 并发冲突后的处理

在 PostgreSQL 的默认 READ COMMITTED 隔离级别下，并发事务竞争唯一键时，唯一索引会协调冲突。

典型处理：

```text
请求 A                      请求 B
  |                           |
  v                           v
INSERT K001                 INSERT K001
  |                           |
  v                           v
成功插入                    等待竞争结果
  |                           |
  v                           v
提交事务                    ON CONFLICT DO NOTHING
  |                           |
  v                           v
创建业务记录                查询原幂等记录
  |                           |
  v                           v
返回结果                    复用原结果
```

注意：

- 如果 A 回滚，B 可能继续成功插入。
- 如果 A 提交，B 不会再次成功插入相同唯一键。
- `ON CONFLICT DO NOTHING` 不会自动返回原业务记录。
- 业务代码必须重新查询并判断原记录状态。
- 在 SERIALIZABLE 隔离级别下还可能遇到序列化失败，需要对整个事务进行有限重试。

### 7.8 MyBatis-Plus 的实现边界

MyBatis-Plus 3.5.17 可以承担：

- Mapper 数据访问。
- 实体映射。
- 条件更新。
- `@Version` 乐观锁支持。
- 自定义 SQL。
- 分页等通用能力。

但它不会自动替你完成：

- 业务唯一键设计。
- 幂等键作用域设计。
- 幂等状态机。
- 请求参数摘要比较。
- 外部接口幂等。
- 业务审批权限。
- 超时后的执行结果恢复。

可以使用自定义 Mapper SQL 实现 PostgreSQL 的 `ON CONFLICT`。

例如：

```java
@Mapper
public interface IdempotencyMapper {

    @Insert("""
        INSERT INTO tool_idempotency_record (
            tenant_id,
            actor_id,
            tool_name,
            idempotency_key,
            request_hash,
            status
        )
        VALUES (
            #{tenantId},
            #{actorId},
            #{toolName},
            #{idempotencyKey},
            #{requestHash},
            'PROCESSING'
        )
        ON CONFLICT (
            tenant_id,
            actor_id,
            tool_name,
            idempotency_key
        )
        DO NOTHING
        """)
    int insertIfAbsent(
            String tenantId,
            String actorId,
            String toolName,
            String idempotencyKey,
            String requestHash
    );
}
```

### 7.9 乐观锁与 MyBatis-Plus

MyBatis-Plus 提供 `OptimisticLockerInnerInterceptor`，配合实体的 `@Version` 字段使用。

示意实体：

```java
@TableName("ticket_draft")
public class TicketDraft {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String status;

    @Version
    private Long version;
}
```

插件配置：

```java
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor =
                new MybatisPlusInterceptor();

        interceptor.addInnerInterceptor(
                new OptimisticLockerInnerInterceptor()
        );

        return interceptor;
    }
}
```

使用时需要注意：

- 更新对象必须携带读取时的旧版本号。
- 更新失败要检查受影响行数。
- 自定义 SQL 不能想当然地认为插件会自动改写所有 SQL。
- 关键状态迁移可以直接使用带状态和版本条件的 SQL，保证迁移条件明确。
- 对于 `update(entity, wrapper)` 等方法，要遵守插件对实体参数和 Wrapper 的使用限制。

官方资料：

Optimistic Lock Plugin | MyBatis-Plus 乐观锁插件：[完整文档](https://baomidou.com/en/plugins/optimistic-locker/)

---

## 八、事务边界与外部副作用

### 8.1 @Transactional 能保证什么

`@Transactional` 通过 Spring 事务管理机制管理数据库事务。

在同一个事务管理器和同一个数据库事务中，可以保证：

```text
插入工单草稿
+
插入幂等记录
+
插入状态历史
+
插入 Outbox 事件
```

要么一起提交，要么一起回滚。

但它不能自动保证：

```text
数据库提交
+
HTTP 请求成功
+
短信发送成功
+
消息系统成功投递
```

这些操作不属于同一个本地数据库事务。

### 8.2 @Transactional 的工程限制

必须注意：

1. 事务管理基础设施必须正确启用。
2. 默认代理模式下，外部调用经过 Spring 代理才会触发事务。
3. 同一个类内部自调用不会自动经过事务代理。
4. 异常是否触发回滚取决于回滚规则。
5. 不应在数据库事务内执行耗时的外部 HTTP 调用。
6. 不要让事务长期等待模型生成或人工审批。

官方资料：

Using @Transactional | Spring Framework 声明式事务：[完整文档](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html)

### 8.3 数据库事务与外部系统

错误方式：

```java
@Transactional
public void createTicket() {
    ticketMapper.insert(ticket);

    // 外部 HTTP 调用
    notificationClient.send(message);
}
```

可能发生：

```text
数据库插入成功
       |
       v
外部通知成功
       |
       v
数据库提交失败
```

外部通知已经发出，但数据库事务回滚。

也可能发生：

```text
数据库提交成功
       |
       v
应用进程崩溃
       |
       v
外部通知没有发送
```

这就是典型的双写问题。

### 8.4 Outbox 模式

Outbox 的核心是：

**业务数据和待发布事件在同一个数据库事务中提交。**

```text
数据库事务
    |
    +---- 创建工单草稿
    |
    +---- 写入幂等结果
    |
    +---- 写入状态历史
    |
    +---- 写入 Outbox 事件
    |
    v
统一提交
    |
    v
后台发布器读取 Outbox
    |
    v
发送消息
    |
    v
消费者处理事件
```

Outbox 可以解决数据库写入和事件记录之间的原子性问题，但不能保证消息只投递一次。

消息系统通常需要按至少一次投递来设计，消费者必须具备幂等处理能力。

消费者可以维护：

```text
consumer_processed_event
```

并对 `event_id` 建立唯一约束。

同一个事件重复到达时，只允许成功处理一次。

参考资料：

Transactional outbox pattern | 事务性 Outbox 模式：[完整文档](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html)

### 8.5 补偿与对账

当第三方接口不支持幂等时，不能通过本地数据库唯一约束保证第三方操作只执行一次。

可以采取：

- 先查询第三方业务状态。
- 保存第三方请求 ID 和响应 ID。
- 使用业务唯一标识进行对账。
- 对无法确认的请求进入 UNKNOWN 状态。
- 由人工处理高风险不确定结果。
- 对已发生的业务副作用设计补偿操作。

补偿不等于回滚。

例如，短信已经发送，无法真正撤回，只能通过后续通知进行纠正。

付款已经完成，也不能简单地把本地数据库状态改回未支付，而应该通过退款等业务补偿流程处理。

### 8.6 分布式锁的适用边界

分布式锁可以减少并发竞争，但不能替代数据库唯一约束。

| 机制              | 主要作用                 | 是否承担最终一致性保障 |
| ----------------- | ------------------------ | ---------------------- |
| 应用层先查询      | 减少不必要写入           | 否                     |
| 本地锁            | 限制单实例线程竞争       | 否                     |
| 分布式锁          | 限制多实例并发进入临界区 | 否                     |
| PostgreSQL UNIQUE | 保证唯一性               | 是                     |
| 条件更新 / 乐观锁 | 防止并发覆盖             | 是，针对相应更新条件   |
| 幂等记录          | 识别请求重放             | 是，配合数据库约束     |

分布式锁存在租约过期、进程暂停、网络分区等问题。

即使使用锁，数据库唯一约束仍然应该保留。

---

## 九、Tool Calling 副作用执行时序

### 9.1 完整时序图

```mermaid
sequenceDiagram
    participant U as 用户
    participant M as 模型
    participant A as Spring AI Tool Adapter
    participant S as Application Service
    participant D as PostgreSQL
    participant O as Outbox Publisher
    participant E as 外部系统

    U->>M: 提出创建工单草稿
    M->>A: Tool Call createTicketDraft
    A->>A: 解析参数与可信上下文
    A->>S: 提交业务请求

    S->>D: 查询幂等记录
    S->>D: 插入幂等记录（唯一键）
    S->>D: 检查业务唯一键
    S->>D: 插入工单草稿
    S->>D: 插入状态历史
    S->>D: 插入 Outbox 事件
    S->>D: 更新幂等记录为 SUCCEEDED
    D-->>S: 提交事务成功

    S-->>A: 返回草稿结果
    A-->>M: Tool Result
    M-->>U: 返回创建结果

    O->>D: 读取待发布 Outbox
    O->>E: 发布事件
    E-->>O: 返回处理结果
    O->>D: 更新发布状态
```

### 9.2 超时重放时序

```mermaid
sequenceDiagram
    participant C as 调用方
    participant S as 服务端
    participant D as PostgreSQL

    C->>S: 请求 K001
    S->>D: 创建幂等记录与工单
    D-->>S: 事务提交成功
    Note over S,C: 响应丢失或连接超时

    C->>S: 使用原 K001 重试
    S->>D: 查询幂等记录
    D-->>S: SUCCEEDED + 原业务 ID
    S-->>C: 返回原工单结果
    Note over C,D: 没有再次创建工单
```

---

## 十、幂等请求处理流程

```mermaid
flowchart TD
    A[收到副作用 Tool 请求] --> B[解析参数与可信主体]
    B --> C[计算请求摘要]
    C --> D[按作用域查询幂等记录]
    D --> E{记录是否存在}

    E -->|存在| F{请求摘要是否一致}
    F -->|否| G[拒绝：同键异参]
    F -->|是| H{原执行状态}

    H -->|SUCCEEDED| I[返回原结果]
    H -->|PROCESSING| J[返回处理中或查询状态]
    H -->|UNKNOWN| K[查询业务结果或人工对账]
    H -->|FAILED_RETRYABLE| L[按受控策略重试]
    H -->|FAILED_FINAL| M[返回原失败结果]

    E -->|不存在| N[插入幂等记录]
    N --> O{唯一键插入成功}
    O -->|否| D
    O -->|是| P[检查业务唯一键]

    P --> Q{业务事件是否已存在}
    Q -->|是| R[关联已有业务记录并保存幂等结果]
    Q -->|否| S[创建业务草稿]

    S --> T[写状态历史与 Outbox]
    T --> U[更新幂等结果]
    U --> V[提交事务]
    R --> V
    V --> W[返回结果]
```

---

## 十一、Tool Call ID、请求 ID 与业务键

这四类标识不能混为一谈。

| 标识                | 生成方             | 主要用途             | 能否保证业务唯一   |
| ------------------- | ------------------ | -------------------- | ------------------ |
| Tool Call ID        | 模型或工具调用协议 | 标识一次工具调用记录 | 不能               |
| Request ID          | 服务端或调用方     | 链路追踪、请求关联   | 不能               |
| Idempotency Key     | 调用方或服务端     | 识别同一个逻辑请求   | 不能单独保证       |
| Business Unique Key | 服务端业务规则     | 识别同一个业务事件   | 可以，需数据库约束 |

举例：

```text
Tool Call ID = call_001
Request ID = req_001
Idempotency Key = idem_001
Business Unique Key = tenant/device/fault/window
```

模型可能重新生成一个新的 Tool Call ID：

```text
Tool Call ID = call_002
```

但业务请求可能仍然是同一个事件。

所以，不能只依靠 Tool Call ID 防止重复创建。

---

## 十二、Spring Security 与审批权限

### 12.1 审批必须由真实业务主体执行

模型不能直接决定：

```text
approvedBy = admin
```

也不能因为模型调用了 `approveTicket`，就认为调用主体具备审批权限。

建议在 Spring Security 中启用方法级授权：

```java
@Configuration
@EnableMethodSecurity
public class SecurityConfig {
}
```

审批服务：

```java
@Service
public class TicketApprovalService {

    @PreAuthorize("hasAuthority('ticket:approve')")
    @Transactional(rollbackFor = Exception.class)
    public void approve(
            Actor actor,
            Long ticketId,
            Long expectedVersion
    ) {
        // 再次校验租户、资源权限和业务状态
    }
}
```

注意：

- Spring Boot Starter Security 不会默认启用方法级授权，需要显式启用。
- `@PreAuthorize` 是方法级权限控制。
- 仍然需要业务资源级校验，例如用户是否能审批这个租户的这张工单。
- 方法级注解不能替代数据库状态条件更新。
- 高风险审批应记录操作主体、操作时间和审批原因。

官方资料：

Method Security | Spring Security 6.5 方法级安全：[完整文档](https://docs.spring.io/spring-security/reference/6.5/servlet/authorization/method-security.html)

### 12.2 创建草稿与审批工具应分离

建议：

```text
createTicketDraft
    |
    v
只创建 DRAFT
    |
    v
submitTicketForApproval
    |
    v
PENDING_APPROVAL
    |
    v
approveTicket / rejectTicket
    |
    v
由具备审批权限的业务主体执行
```

模型可以帮助准备草稿，但不能因此获得审批权限。

---

## 十三、故障恢复与幂等记录一致性

### 13.1 同一事务内的同步操作

对于创建工单草稿这种快速数据库操作，推荐：

```text
BEGIN
  |
  +-- 插入幂等记录
  |
  +-- 插入工单草稿
  |
  +-- 插入状态历史
  |
  +-- 插入 Outbox
  |
  +-- 更新幂等记录为 SUCCEEDED
  |
COMMIT
```

这样可以避免：

- 幂等记录成功但工单不存在。
- 工单存在但幂等记录没有成功结果。
- 工单已创建但 Outbox 事件没有持久化。

如果事务回滚，这些数据库记录一起回滚。

### 13.2 长时间异步任务

如果副作用执行需要较长时间，不应该把一个数据库事务一直保持打开。

建议拆分：

```text
事务 A：
  创建任务记录
  创建幂等记录 PROCESSING
  提交

后台 Worker：
  获取任务
  使用租约与执行者标识
  执行业务

事务 B：
  保存业务结果
  保存状态历史
  更新幂等记录
  写入 Outbox
  提交
```

这时需要额外设计：

- 任务租约。
- 租约过期时间。
- 执行者 ID。
- 任务领取条件。
- 心跳或续租。
- 超时恢复。
- 执行结果 UNKNOWN 的处理。
- 外部调用的幂等或对账机制。

不能仅凭 `PROCESSING` 超过 30 秒就重新执行。原 Worker 可能只是暂停或网络变慢。

### 13.3 幂等记录与业务记录一致性

推荐把数据库内的幂等记录、业务记录、状态历史和 Outbox 放在同一个事务中。

如果因为业务架构无法放在同一个事务中，则需要设计明确的恢复状态和补偿流程。

不要出现以下没有恢复机制的状态：

```text
幂等记录：SUCCEEDED
业务记录：不存在
```

或者：

```text
幂等记录：PROCESSING
业务记录：已经创建
```

如果确实可能出现这种状态，就必须提供恢复任务，能够通过业务键和业务记录反查并修复幂等状态。

---

## 十四、测试设计与业务不变量

测试不能只验证接口返回 200，而要验证业务不变量。

### 14.1 必须验证的业务不变量

1. 相同幂等键、相同请求参数，只产生一个有效执行结果。
2. 相同幂等键、不同请求参数，必须拒绝。
3. 不同幂等键、相同业务事件，不能重复创建有效草稿。
4. 并发请求只能产生一个符合业务唯一规则的草稿。
5. 数据库事务提交成功但响应丢失，重放必须返回原结果。
6. 未确认执行结果时不能盲目重新执行。
7. 非法状态迁移不能改变数据库状态。
8. 无审批权限的主体不能审批。
9. 状态变化与状态历史必须保持一致。
10. Outbox 消息重复投递不能导致消费者重复产生业务副作用。

### 14.2 测试矩阵

| 测试场景           | 操作                     | 预期结果               | 验证的不变量     |
| ------------------ | ------------------------ | ---------------------- | ---------------- |
| 连续提交两次       | 相同键、相同参数         | 返回同一工单 ID        | 技术幂等         |
| 并发提交           | 多线程相同键             | 只有一个业务结果       | 并发幂等         |
| 同键异参           | 相同键、不同参数         | 拒绝                   | 参数绑定一致性   |
| 不同键同业务事件   | 不同键、相同业务键       | 返回已有草稿或业务冲突 | 业务唯一性       |
| 提交成功、响应丢失 | 丢弃第一次响应再重放     | 返回原结果             | 故障恢复         |
| 执行超时后重放     | 模拟超时                 | 先查原状态，不盲目创建 | UNKNOWN 处理     |
| PROCESSING 重放    | 保留处理中状态           | 返回处理中             | 防止重复执行     |
| 数据库唯一约束冲突 | 并发插入相同业务键       | 只有一个有效草稿       | 数据库兜底       |
| 非法状态迁移       | 对已批准记录再次审批     | 拒绝                   | 状态机           |
| 无审批权限         | 普通用户审批             | 拒绝                   | 权限边界         |
| 多实例并发         | 两个应用实例创建同一事件 | 只有一个有效草稿       | 分布式并发一致性 |

### 14.3 同一请求连续提交

```java
@Test
void repeatedRequestShouldReturnSameDraft() {
    var first = service.create(
            actor,
            "idem-001",
            requestHash,
            request
    );

    var second = service.create(
            actor,
            "idem-001",
            requestHash,
            request
    );

    assertThat(first.ticketId())
            .isEqualTo(second.ticketId());

    assertThat(second.replayed()).isTrue();
}
```

验证：

- 第二次请求没有创建新工单。
- 两次返回相同业务 ID。
- 第二次调用识别到原成功结果。

### 14.4 同一请求并发提交

建议使用真实 PostgreSQL 集成测试，而不是用内存 Map 模拟。

```java
@Test
void concurrentRequestsShouldCreateOnlyOneDraft()
        throws Exception {

    int threadCount = 10;

    ExecutorService executor =
            Executors.newFixedThreadPool(threadCount);

    CountDownLatch ready =
            new CountDownLatch(threadCount);

    CountDownLatch start =
            new CountDownLatch(1);

    List<Future<CreateTicketDraftResult>> futures =
            new ArrayList<>();

    for (int i = 0; i < threadCount; i++) {
        futures.add(executor.submit(() -> {
            ready.countDown();
            start.await();

            return service.create(
                    actor,
                    "idem-concurrent-001",
                    requestHash,
                    request
            );
        }));
    }

    ready.await();
    start.countDown();

    List<CreateTicketDraftResult> results =
            new ArrayList<>();

    for (Future<CreateTicketDraftResult> future : futures) {
        results.add(future.get());
    }

    Set<Long> ticketIds = results.stream()
            .map(CreateTicketDraftResult::ticketId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());

    assertThat(ticketIds).hasSize(1);

    executor.shutdown();
}
```

验证：

- 多线程同时发起请求。
- 所有成功结果指向同一个业务记录。
- 数据库唯一约束承担并发竞争的最终保障。

生产级集成测试应进一步查询数据库，确认有效草稿数量为 1，而不仅仅是比较响应。

### 14.5 同键异参

```java
@Test
void sameIdempotencyKeyWithDifferentPayloadShouldFail() {
    var first = service.create(
            actor,
            "idem-002",
            hashOf(requestA),
            requestA
    );

    var second = service.create(
            actor,
            "idem-002",
            hashOf(requestB),
            requestB
    );

    assertThat(first.success()).isTrue();

    assertThat(second.code())
            .isEqualTo("IDEMPOTENCY_KEY_CONFLICT");
}
```

验证：

- 同一个幂等键不能代表两个不同请求。
- 第二次请求不能覆盖第一次的请求摘要。
- 不会因为请求参数变化而错误复用原结果。

### 14.6 不同幂等键、相同业务事件

```java
@Test
void differentIdempotencyKeysShouldNotDuplicateBusinessEvent() {
    var first = service.create(
            actor,
            "idem-003-A",
            hashOf(request),
            request
    );

    var second = service.create(
            actor,
            "idem-003-B",
            hashOf(request),
            request
    );

    assertThat(first.ticketId())
            .isEqualTo(second.ticketId());
}
```

验证：

- 技术幂等键不同。
- 业务唯一键相同。
- 不同请求仍然不能重复创建同一故障事件的有效草稿。

### 14.7 数据库提交成功但响应丢失

测试步骤：

1. 调用创建工具。
2. 确认数据库事务提交成功。
3. 模拟响应在返回调用方之前丢失。
4. 使用相同幂等键重新提交。
5. 检查是否返回原工单 ID。
6. 查询数据库确认只有一条有效草稿。

该测试验证的是**提交结果可恢复**，不是简单的 HTTP 超时处理。

### 14.8 非法状态迁移

```java
@Test
void approvedTicketCannotBeApprovedAgain() {
    TicketDraft draft = approvedDraft();

    assertThatThrownBy(() ->
            approvalService.approve(
                    actor,
                    draft.getId(),
                    draft.getVersion()
            )
    ).isInstanceOf(BusinessConflictException.class);
}
```

验证：

- 已批准状态不能重复审批。
- 非法迁移不会修改状态。
- 状态历史不会记录一次虚假的成功迁移。

### 14.9 多实例测试

多实例测试必须使用共享 PostgreSQL。

不能在两个应用实例中各自使用一个本地锁来证明并发唯一性。

建议：

1. 启动两个独立应用实例。
2. 两个实例连接同一个 PostgreSQL。
3. 同时提交相同业务唯一键。
4. 查询数据库中的有效草稿数量。
5. 验证只有一条。
6. 检查两个实例返回的业务结果是否一致。

这才真正验证了数据库层面的并发唯一性。

---

## 十五、审计与监控

### 15.1 必须记录的审计字段

| 字段              | 说明                   |
| ----------------- | ---------------------- |
| request_id        | 请求链路标识           |
| conversation_id   | 对话关联标识，若有     |
| tool_call_id      | 工具调用协议标识，若有 |
| tool_name         | 工具名称               |
| tenant_id         | 租户                   |
| actor_id          | 调用主体               |
| idempotency_key   | 幂等请求标识           |
| business_key_hash | 业务唯一键摘要         |
| business_id       | 业务记录 ID            |
| request_hash      | 请求摘要               |
| old_status        | 原状态                 |
| new_status        | 新状态                 |
| result_code       | 执行结果               |
| duration_ms       | 执行耗时               |
| retry_count       | 重试次数               |
| created_at        | 发生时间               |

### 15.2 不应该直接记录的内容

避免记录：

- 完整认证 Token。
- 密码和密钥。
- 完整敏感业务参数。
- 未脱敏的个人信息。
- 数据库连接凭证。
- 完整异常堆栈返回给模型。

审计日志应能回答：

- 谁调用了工具？
- 调用了什么操作？
- 操作对象是什么？
- 是否经过权限检查？
- 是否命中幂等记录？
- 是否命中业务唯一约束？
- 状态发生了什么变化？
- 最终是否成功？

### 15.3 建议监控指标

```text
tool_idempotency_hit_total
tool_idempotency_conflict_total
tool_business_duplicate_total
tool_request_processing_total
tool_request_unknown_total
tool_state_transition_rejected_total
tool_db_unique_conflict_total
tool_retry_total
tool_execution_duration
outbox_pending_total
outbox_publish_failure_total
```

重点关注：

- 幂等命中率突然下降。
- 同键异参冲突异常增加。
- PROCESSING 长时间未结束。
- UNKNOWN 请求持续积累。
- 数据库唯一约束冲突异常升高。
- Outbox 积压。
- 消费者重复事件处理异常。

---

## 十六、工程设计中的常见错误

| 错误做法               | 问题                             | 正确做法                   |
| ---------------------- | -------------------------------- | -------------------------- |
| Prompt 要求只调用一次  | 模型无法承担可靠性保障           | 服务端幂等                 |
| 只使用 Tool Call ID    | 不同调用可能对应同一业务事件     | 幂等键和业务唯一键分离     |
| 只使用幂等键           | 不同幂等键仍可能重复创建业务事件 | 业务唯一约束               |
| 先查再插入             | 并发竞争下不可靠                 | 数据库 UNIQUE              |
| 同键异参直接返回旧结果 | 可能误复用错误业务结果           | 请求摘要比较并拒绝         |
| PROCESSING 超时就重做  | 原操作可能已经成功               | 查询状态、租约和对账       |
| 事务中调用第三方接口   | 无法保证跨系统原子性             | Outbox、外部幂等和补偿     |
| 只用分布式锁           | 锁过期、网络异常仍可能竞争       | 数据库约束兜底             |
| 多个 Boolean 表示状态  | 容易出现矛盾组合                 | 单一状态字段和状态机       |
| 只更新状态不记录历史   | 无法审计和恢复                   | 状态历史表                 |
| 审批权限交给模型参数   | 模型输入不可信                   | Spring Security 和业务授权 |
| 幂等记录到期就允许重建 | 历史请求可能再次产生副作用       | 长期业务唯一约束或墓碑记录 |

---

## 十七、知识总结

### 17.1 核心知识关系

```text
副作用 Tool
    |
    v
必须保障可靠执行
    |
    +---- 技术幂等性
    |       |
    |       +---- Idempotency Key
    |       +---- Request Hash
    |       +---- 幂等记录
    |       +---- 请求重放
    |
    +---- 业务唯一性
    |       |
    |       +---- Business Unique Key
    |       +---- PostgreSQL UNIQUE
    |       +---- 并发竞争处理
    |
    +---- 业务状态机
    |       |
    |       +---- 合法迁移
    |       +---- 状态条件更新
    |       +---- 乐观锁
    |       +---- 状态历史
    |
    +---- 故障恢复
    |       |
    |       +---- 原结果复用
    |       +---- UNKNOWN 状态
    |       +---- Outbox
    |       +---- 补偿
    |       +---- 对账
    |
    +---- 安全控制
            |
            +---- 身份认证
            +---- 资源授权
            +---- 用户确认
            +---- 审批流程
            +---- 审计日志
```

### 17.2 最重要的六条结论

1. **模型可能重复调用工具，写操作必须由服务端保障幂等。**
2. **幂等键解决同一个请求重复执行，业务唯一键解决同一个业务事件重复创建。**
3. **应用层先查询再插入无法解决并发竞争，数据库唯一约束必须承担最终保障。**
4. **超时不等于失败，数据库提交成功但响应丢失时必须返回原执行结果。**
5. **状态机约束合法业务迁移，条件更新和乐观锁解决并发状态覆盖。**
6. **数据库事务不能自动保证外部系统副作用原子性，需要 Outbox、消费者幂等、补偿和对账。**

---

## 十八、核心面试题及参考答案

### 1. 为什么 Tool Calling 的写操作必须考虑重复调用？

因为模型可能重新生成工具调用，Agent 可能自动重试，HTTP 客户端可能重复发送请求，服务端还可能在响应返回前崩溃。

如果没有服务端幂等机制，就可能重复创建工单、重复扣减库存或重复发送通知。

因此不能依赖 Prompt 或模型控制调用次数，必须由服务端使用幂等记录和数据库约束保障。

### 2. 幂等键与业务唯一键有什么区别？

幂等键标识同一个逻辑请求，用于解决请求重放。

业务唯一键标识同一个业务事件，用于解决不同请求重复创建同一业务记录。

例如，同一设备同一故障事件可能被两个用户分别提交：

- 两个请求的幂等键不同。
- 两个请求的业务唯一键相同。

所以只使用幂等键不足以保证业务唯一性。

### 3. 相同幂等键、不同参数应该如何处理？

服务端应该对规范化请求参数计算摘要，并在幂等记录中保存。

再次收到相同幂等键时，比较请求摘要：

- 摘要相同：返回原执行结果或原执行状态。
- 摘要不同：拒绝请求，返回幂等键冲突。

不能覆盖原请求参数，也不能直接返回第一次的结果。

### 4. 不同幂等键、相同业务事件如何避免重复创建？

服务端根据业务规则计算业务唯一键，例如：

```text
tenant + device + faultType + faultWindow
```

然后在业务表建立 PostgreSQL UNIQUE 约束或部分唯一索引。

即使两个请求使用不同幂等键，并发插入相同业务事件时，数据库也只能允许一个符合唯一约束的记录成功存在。

### 5. 为什么应用层先查询再插入无法保证并发唯一性？

因为两个事务可能同时查询到不存在，然后同时插入。

查询与插入之间存在竞争窗口。

只有数据库唯一约束才能在并发事务之间最终协调唯一性。应用层查询只能优化正常流程，不能代替数据库约束。

### 6. 为什么数据库提交成功但模型未收到结果时不能直接重新创建？

因为模型没有收到 Tool Result，只能说明调用结果未知，不能证明数据库事务失败。

如果直接重新创建，就可能产生重复业务记录。

正确做法是使用原幂等键查询幂等记录和业务记录，发现已成功就返回原结果；如果无法确定执行结果，则进入 UNKNOWN，先查询或对账。

### 7. 状态机如何阻止非法业务状态迁移？

状态机明确每个状态允许哪些事件，以及事件发生后可以迁移到什么状态。

例如：

```text
PENDING_APPROVAL -> APPROVED
```

是合法迁移，而：

```text
REVOKED -> APPROVED
```

是非法迁移。

服务端执行前校验状态，并通过带状态条件的 UPDATE 保证并发情况下只有一个迁移成功。

### 8. 为什么 @Transactional 不能保证外部副作用也具有原子性？

`@Transactional` 管理的是 Spring 配置的事务资源，例如 PostgreSQL 数据库事务。

第三方 HTTP 请求、短信发送和消息投递通常不在同一个数据库事务中。

数据库提交与外部调用可能发生部分成功。

可以使用 Outbox 将业务数据和待发布事件在同一事务中提交，再由后台发布器发送；消费者还需要幂等，必要时增加补偿和对账。

### 9. 多实例部署时如何保证同一业务事件只产生一个有效结果？

不能依赖单实例内存锁。

多个实例必须连接共享数据库，并使用数据库唯一约束保证幂等键和业务唯一键的唯一性。

必要时结合条件更新、乐观锁和事务控制。

分布式锁可以减少竞争，但不能替代数据库约束。

### 10. 如何通过测试证明幂等机制在超时、并发和请求重放下有效？

至少需要：

- 连续提交相同请求，确认返回相同业务 ID。
- 并发提交相同幂等键，确认只有一个执行结果。
- 相同幂等键不同参数，确认拒绝。
- 不同幂等键相同业务事件，确认不重复创建。
- 模拟事务提交成功但响应丢失，确认重放返回原结果。
- 模拟 PROCESSING 和 UNKNOWN，确认不会盲目重新执行。
- 使用两个应用实例连接同一 PostgreSQL，验证数据库唯一约束。
- 验证非法状态迁移和越权审批都不能改变业务状态。

测试必须检查数据库最终状态，而不能只检查接口返回值。

---

## 十九、掌握程度自检

- [ ] 能区分只读 Tool 和副作用 Tool。
- [ ] 能解释为什么模型不能承担幂等保障。
- [ ] 能区分 Tool Call ID、Request ID、Idempotency Key 和 Business Unique Key。
- [ ] 能设计幂等键作用域和请求摘要。
- [ ] 能处理相同幂等键、相同参数的结果复用。
- [ ] 能拒绝相同幂等键、不同参数的请求。
- [ ] 能解释不同幂等键、相同业务事件的去重方法。
- [ ] 能使用 PostgreSQL UNIQUE 和 ON CONFLICT 处理并发竞争。
- [ ] 能设计 PROCESSING、SUCCEEDED、UNKNOWN 等执行状态。
- [ ] 能解释超时不等于失败。
- [ ] 能设计工单状态机和合法状态迁移。
- [ ] 能使用条件更新和乐观锁防止并发覆盖。
- [ ] 能解释 @Transactional 的代理边界和外部调用限制。
- [ ] 能使用 Outbox 处理数据库与消息系统的双写问题。
- [ ] 能设计消费者幂等、补偿和对账机制。
- [ ] 能结合 Spring Security 保护高风险审批操作。
- [ ] 能使用真实 PostgreSQL 集成测试验证并发和故障恢复。

**最终目标：能够独立设计一个具备服务端幂等、数据库唯一约束、业务去重、状态机、权限控制和故障恢复能力的 Spring AI 副作用 Tool。**

---

## 二十、官方参考资料

以下资料用于核对框架与数据库能力。涉及 Spring AI 时以 1.1.8 API 为准，不把后续版本新增特性直接当作 1.1.8 能力。

1. ToolContext (Spring AI 1.1.8 API) | Spring AI 1.1.8 工具上下文 API：[完整 URL](https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html)

2. Tool Calling | Spring AI 工具调用参考：[完整 URL](https://docs.spring.io/spring-ai/reference/api/tools.html)

3. Constraints | PostgreSQL 18 约束：[完整 URL](https://www.postgresql.org/docs/18/ddl-constraints.html)

4. INSERT | PostgreSQL 18 插入数据：[完整 URL](https://www.postgresql.org/docs/18/sql-insert.html)

5. Using @Transactional | Spring Framework 声明式事务：[完整 URL](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html)

6. Optimistic Lock Plugin | MyBatis-Plus 乐观锁插件：[完整 URL](https://baomidou.com/en/plugins/optimistic-locker/)

7. Method Security | Spring Security 6.5 方法级安全：[完整 URL](https://docs.spring.io/spring-security/reference/6.5/servlet/authorization/method-security.html)

8. Transactional outbox pattern | 事务性 Outbox 模式：[完整 URL](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html)

> **版本与实现边界说明**
>
> - Spring AI 的 Tool 定义、工具上下文和调用分发属于框架能力。
> - 幂等键、请求摘要、业务唯一键和状态机属于应用业务设计。
> - PostgreSQL UNIQUE、事务和 ON CONFLICT 属于数据库保障。
> - MyBatis-Plus 乐观锁插件提供并发更新辅助能力，但不能替代业务状态迁移规则。
> - Outbox、消费者幂等、补偿和对账需要应用自行实现。
> - 本笔记中的代码是工程设计示例，不代表某个现有仓库已经实现或通过测试。