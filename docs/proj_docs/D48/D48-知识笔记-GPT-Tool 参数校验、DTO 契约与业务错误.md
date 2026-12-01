# Tool 参数校验、DTO 契约与业务错误

> **技术基线**
>
> - JDK 21
> - Spring Boot 3.5.16
> - Spring Security
> - Spring AI 1.1.8
> - PostgreSQL 18.7 + pgvector 0.8.7
> - Maven 3.9.16
> - MyBatis-Plus 3.5.17
>
> **核心原则：模型生成的 Tool 参数始终是不可信输入。JSON Schema 校验通过，不代表 DTO 合法；DTO 合法，不代表业务允许；业务允许，也不代表当前用户有权执行。**

---

## 一、先建立正确的校验模型

### 1. 为什么 Tool 参数需要多层校验

普通 HTTP 接口接收客户端参数时，后端不会因为请求 JSON 格式正确，就直接执行数据库操作。

Tool Calling 也一样。

模型生成的参数本质上是应用接收到的一份外部输入。即使模型按照工具 Schema 生成了合法 JSON，也仍然可能出现：

- 工单 ID 格式正确，但工单不存在。
- 工单确实存在，但属于其他用户或其他租户。
- 工单属于当前用户，但状态不允许当前操作。
- 模型提供了一个格式正确、但业务上不允许的字段值。
- 模型试图传入 `userId`、`tenantId` 或 `role`，诱导应用以其他身份执行操作。
- 参数合法，但数据库、网络或下游服务发生异常。

因此，必须区分四类校验。

### 2. 四类校验的职责边界

| 校验层         | 主要解决的问题                 | 典型检查                                       | 不能解决的问题             |
| -------------- | ------------------------------ | ---------------------------------------------- | -------------------------- |
| 参数结构校验   | 输入结构是否符合工具契约       | JSON 格式、字段类型、必填字段、枚举、字段范围  | 用户是否有权限             |
| DTO 契约校验   | Java 对象字段是否符合约束      | `@NotBlank`、`@Size`、`@Pattern`、嵌套对象校验 | 资源是否存在、状态是否合法 |
| 业务规则校验   | 当前业务条件是否允许           | 工单是否存在、状态是否可查询、是否重复提交     | 调用者身份是否合法         |
| 身份与权限校验 | 谁在调用、是否有权操作目标资源 | 登录身份、角色、租户、部门、资源级权限         | 参数是否符合业务规则       |

四者不是互相替代的关系，而是相互补充。

**示例：**

用户要求查询工单 `TK202612010001`。

1. 参数结构校验：`ticketId` 是字符串，符合工具 Schema。
2. DTO 校验：长度、字符格式符合工单 ID 约束。
3. 身份认证：确认当前调用者是哪个用户。
4. 权限校验：确认该用户是否有权访问这张工单。
5. 业务校验：确认工单存在，且当前查询操作符合业务规则。
6. 执行查询：只返回允许暴露的字段。

### 3. 一张图理解完整校验链路

```mermaid
flowchart TD
    A["模型生成 Tool Call"] --> B["解析工具名称与 JSON 参数"]
    B --> C["工具注册与调用白名单检查"]
    C --> D["参数结构校验"]
    D --> E["反序列化为 DTO"]
    E --> F["Bean Validation DTO 校验"]
    F --> G["获取服务端可信身份"]
    G --> H["资源级权限校验"]
    H --> I["业务规则校验"]
    I --> J["业务服务执行"]
    J --> K["结果字段白名单与脱敏"]
    K --> L["结构化 Tool Result"]

    C -->|工具不存在或禁用| X["拒绝调用"]
    D -->|结构错误| X
    F -->|DTO 不合法| X
    G -->|未认证| X
    H -->|无权限| X
    I -->|业务条件不满足| X
    J -->|执行异常| Y["分类异常并安全返回"]
```

**注意：** 这是应用层的逻辑流程，不代表 Spring AI 1.1.8 自动替应用完成了全部步骤。Spring AI 负责工具定义、参数转换和工具调用机制；业务校验、权限判断、异常分类及审计仍然需要应用实现。

---

## 二、参数结构校验：JSON Schema

### 1. JSON Schema 解决什么问题

Spring AI 将工具定义及参数 Schema 提供给模型，使模型知道：

- 工具叫什么。
- 工具适合什么场景。
- 需要传入哪些参数。
- 参数是什么类型。
- 哪些参数必填。
- 参数有哪些约束。

例如，工单详情查询工具：

```json
{
  "type": "object",
  "properties": {
    "ticketId": {
      "type": "string",
      "description": "工单业务编号",
      "minLength": 1,
      "maxLength": 32,
      "pattern": "^TK[0-9]{12}$"
    }
  },
  "required": ["ticketId"],
  "additionalProperties": false
}
```

这个 Schema 表达了：

- 参数必须是 JSON 对象。
- 必须包含 `ticketId`。
- `ticketId` 必须是字符串。
- 字符串长度为 1～32。
- 必须符合指定格式。
- 不接受未定义的额外字段。

### 2. Schema 不等于安全校验

假设模型提交：

```json
{
  "ticketId": "TK202612010001",
  "tenantId": "TENANT_B",
  "role": "ADMIN"
}
```

即使 `ticketId` 格式正确，也不能允许应用直接使用 `tenantId` 或 `role` 执行查询。

正确做法：

- 工具 Schema 不声明 `tenantId`、`userId`、`role` 等身份权限参数。
- 应用从服务端认证上下文中获取身份。
- 业务服务根据可信身份执行资源级权限检查。
- 对额外字段采取拒绝策略，而不是静默接受后传入业务层。

**特别注意：** Schema 是否被模型提供方严格执行，取决于模型及其工具调用接口的支持情况。即使模型返回的参数看起来符合 Schema，应用也应在自己的执行入口重新验证。

### 3. Schema 与 `@ToolParam`

Spring AI 1.1.x 提供：

- `@Tool`：声明工具方法。
- `@ToolParam`：描述工具方法参数。
- `ToolCallback`：封装工具定义和执行逻辑。
- `ToolDefinition`：描述模型可以看到的工具名称、描述和输入 Schema。

示例：

```java
@Tool(
    description = "根据工单业务编号查询工单详情，只允许查询当前用户有权访问的工单。"
)
public TicketDetailsResult getTicketDetails(
    @ToolParam(description = "工单业务编号，例如 TK202612010001")
    String ticketId
) {
    // 进入应用自己的参数校验与业务执行流程
}
```

`@ToolParam` 的描述主要用于帮助模型理解参数，不等于 Bean Validation，也不等于资源权限校验。

如果参数允许缺省，应通过 Spring AI 1.1.8 对应的 `@ToolParam(required = false)` 等声明方式明确表达，而不是仅在描述中写“可选”。

---

## 三、DTO 契约校验：Bean Validation

### 1. 为什么还需要 DTO

JSON Schema 是模型与工具之间的输入描述；DTO 是 Java 应用内部的输入契约。

两者关注点不同：

| 对比项           | JSON Schema                | Java DTO                  |
| ---------------- | -------------------------- | ------------------------- |
| 面向对象         | 模型调用端                 | Java 应用                 |
| 表达形式         | JSON Schema                | Java 类或 record          |
| 主要用途         | 描述工具输入               | 承载经过解析的业务输入    |
| 校验方式         | 模型或工具协议层的结构约束 | Bean Validation、显式校验 |
| 是否负责授权     | 否                         | 否                        |
| 是否负责业务规则 | 否                         | 通常不负责复杂业务规则    |

不要把模型参数直接映射成数据库实体，也不要把 DTO 当作数据库实体使用。

推荐分层：

```text
Tool 参数
   ↓
Tool Input DTO
   ↓
应用服务
   ↓
领域对象 / 查询条件
   ↓
Mapper / Repository
   ↓
数据库
```

DTO 应该只包含当前用例需要的字段，避免把数据库实体的全部字段暴露给模型。

### 2. 定义工单查询 DTO

使用 Java 21 的 `record` 定义不可变 DTO：

```java
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TicketDetailsQuery(

    @NotBlank(message = "工单编号不能为空")
    @Size(min = 14, max = 14, message = "工单编号长度必须为14位")
    @Pattern(
        regexp = "^TK[0-9]{12}$",
        message = "工单编号格式不正确"
    )
    String ticketId

) {
}
```

这里有几个重点：

- `@NotBlank`：不能为 `null`、空字符串或纯空白字符。
- `@Size`：限制字符串长度。
- `@Pattern`：约束字符串格式。
- `record`：适合简单、不可变的输入契约。
- 不包含 `userId`、`tenantId`、`role`：这些不是模型有权决定的业务参数。

### 3. 常用 Bean Validation 注解

| 注解                          | 作用                          | 示例               |
| ----------------------------- | ----------------------------- | ------------------ |
| `@NotNull`                    | 不允许为 `null`               | 必须提供的对象     |
| `@NotBlank`                   | 字符串不能为 null、空或纯空白 | 工单编号           |
| `@NotEmpty`                   | 字符串、集合、数组不能为空    | 批量查询 ID 列表   |
| `@Size`                       | 限制长度或集合大小            | 编号长度、列表数量 |
| `@Pattern`                    | 正则格式校验                  | 工单编号           |
| `@Min` / `@Max`               | 整数数值范围                  | 页码、数量         |
| `@DecimalMin` / `@DecimalMax` | 数值范围                      | 金额、测量值       |
| `@Positive`                   | 必须大于 0                    | 记录 ID            |
| `@Email`                      | 邮箱格式                      | 联系邮箱           |
| `@Valid`                      | 触发嵌套对象校验              | 嵌套 DTO           |

**容易混淆：**

- `@NotNull` 不会拒绝空字符串。
- `@NotBlank` 主要用于字符串。
- `@Size` 不会自动拒绝 `null`，需要时应与 `@NotNull` 或 `@NotBlank` 组合。
- `@Pattern` 不能替代业务规则校验。
- `@Valid` 是级联校验标记，本身不是约束注解。

### 4. 嵌套 DTO 与集合参数

例如批量查询工单：

```java
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record BatchTicketQuery(

    @NotEmpty(message = "工单编号列表不能为空")
    @Size(max = 20, message = "一次最多查询20张工单")
    List<@Valid TicketDetailsQuery> tickets

) {
}
```

需要注意：

- 集合大小需要限制，避免模型生成超大批量请求。
- 对集合元素执行级联校验。
- 对重复工单编号应有明确策略。
- 对批量查询仍需逐条或批量执行资源权限检查。
- 不应因为一个工单有权限，就默认其他工单也有权限。

### 5. DTO 校验不会因为写了注解就自动生效

这是本章最重要的工程细节之一。

下面的代码：

```java
public record TicketDetailsQuery(
    @NotBlank
    String ticketId
) {
}
```

只是在 DTO 上声明约束，不代表任何地方创建这个对象时都会自动校验。

Spring MVC 对 `@RequestBody`、`@Valid` 等有自己的参数校验机制；但 Spring AI 的 `@Tool` 方法不是 Spring MVC Controller 请求参数绑定流程。

**不能假设 Tool 方法参数上的 Bean Validation 注解会自动执行。**

可靠做法是显式调用 `jakarta.validation.Validator`。

### 6. 使用 Validator 显式校验 DTO

依赖：

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
```

Spring Boot 3.5.x 使用 Jakarta Bean Validation 命名空间：

```java
import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolation;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Component
public class DtoValidationService {

    private final Validator validator;

    public DtoValidationService(Validator validator) {
        this.validator = validator;
    }

    public <T> void validate(T target) {
        Set<ConstraintViolation<T>> violations =
            validator.validate(target);

        if (!violations.isEmpty()) {
            String message = violations.stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));

            throw new InvalidToolArgumentException(message);
        }
    }
}
```

这里的 `Validator` 由 Spring Boot 的 Bean Validation 集成提供。项目必须引入有效的 Validation Provider，通常通过 `spring-boot-starter-validation` 引入 Hibernate Validator。

### 7. 另一种方式：Spring 方法级校验

也可以使用 Spring 的方法级校验：

```java
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
public class TicketQueryService {

    public void validateTicketId(
        @NotBlank
        String ticketId
    ) {
        // 业务处理
    }
}
```

在 Spring Boot 3.5.x 中，Bean Validation Provider 位于 classpath 时，Spring Boot 支持方法级校验；目标类需要使用 `@Validated`。

但要注意：

1. 方法级校验依赖 Spring AOP 代理。
2. 通过代理调用的方法才会经过相应校验拦截器。
3. 同类内部自调用可能绕过代理。
4. 不能只因为 Tool 方法或服务方法写了约束注解，就认定校验必然执行。

对于 Tool 参数入口，**显式调用 `Validator.validate(dto)` 更容易明确校验边界，也更便于测试。**

---

## 四、身份认证与权限校验

### 1. 身份认证和参数校验不是一回事

假设模型请求：

```json
{
  "ticketId": "TK202612010001",
  "userId": "10086",
  "tenantId": "TENANT_B",
  "role": "ADMIN"
}
```

这些字段即使通过 Schema 和 DTO 校验，也不能作为可信身份依据。

模型不是认证机构，也不是权限系统。

正确关系：

```text
模型：提出要查询哪张工单
Spring Security：识别当前登录用户
应用服务：检查该用户是否能访问这张工单
Mapper：执行带权限范围的查询
```

### 2. 从 Spring Security 获取可信身份

Spring Security 的 Servlet 安全上下文默认通过 `SecurityContextHolder` 与当前执行线程关联。

示例：

```java
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentActorProvider {

    public Actor currentActor() {
        Authentication authentication =
            SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null) {
            throw new UnauthenticatedException();
        }

        if (!(authentication.getPrincipal() instanceof LoginPrincipal principal)) {
            throw new UnauthenticatedException();
        }

        return new Actor(
            principal.userId(),
            principal.tenantId()
        );
    }
}
```

`LoginPrincipal` 和 `Actor` 是应用自己的类型，不是 Spring Security 内置类型。

```java
public record Actor(
    Long userId,
    Long tenantId
) {
}
```

关键原则：

- `userId` 从服务端认证主体获取。
- `tenantId` 从可信身份或服务端租户上下文获取。
- 不允许模型参数覆盖这些字段。
- 不要相信模型声称的角色或权限。
- 角色、资源权限和数据范围应由服务端权限系统判断。

### 3. ToolContext 与 Spring Security 的关系

Spring AI 1.1.8 的 `ToolContext` 可以将非模型数据传递给工具方法，例如用户 ID、租户 ID、请求范围信息。

它适合承载服务端构建的可信上下文，但它本身不是权限系统。

例如：

```java
Map<String, Object> trustedContext = Map.of(
    "actorId", actor.userId(),
    "tenantId", actor.tenantId(),
    "traceId", traceId
);
```

由应用在发起模型请求时构建，并通过 Spring AI 1.1.8 对应的 Tool Context 机制传递。

工具执行时：

```java
Long actorId = (Long) toolContext.getContext().get("actorId");
Long tenantId = (Long) toolContext.getContext().get("tenantId");
```

注意：

- 这些值必须由服务端构建，不能从模型生成的参数 Map 中复制。
- 不应把密码、Access Token、数据库连接信息等放入 ToolContext。
- ToolContext 只解决上下文传递，不自动完成身份认证、权限授权。
- 如果工具执行发生在异步线程，不能假设 `SecurityContextHolder` 一定能自动获取原请求线程的身份。

### 4. 异步线程中的 SecurityContext 风险

Spring Security 默认使用 ThreadLocal 保存安全上下文。

因此：

```text
HTTP 请求线程
   ↓
SecurityContextHolder 中有认证信息
   ↓
提交到自定义线程池
   ↓
新线程执行 Tool
   ↓
默认情况下可能没有原线程的 SecurityContext
```

如果确实需要在线程间传递安全上下文，可以使用 Spring Security 提供的并发支持，例如：

- `DelegatingSecurityContextRunnable`
- `DelegatingSecurityContextExecutor`

但对于 AI Tool，通常更建议在进入工具执行流程时，显式传递一个最小化、可信的 `Actor` 上下文，并在执行前重新检查授权。

不要通过设置全局 `MODE_INHERITABLETHREADLOCAL` 来掩盖所有异步上下文问题，尤其是线程池复用场景。

### 5. 资源级权限校验：防止 IDOR

IDOR（Insecure Direct Object Reference，不安全直接对象引用）是指攻击者通过修改资源 ID，访问本不应该访问的对象。

例如：

- 用户 A 可以查询工单 1001。
- 用户 B 只能查询工单 1002。
- 用户 B 直接将参数改成工单 1001。
- 如果后端只按 `ticketId` 查询，就可能泄露用户 A 的工单。

错误实现：

```java
TicketEntity ticket = ticketMapper.selectById(ticketId);
return convert(ticket);
```

问题：只验证了资源 ID，没有验证访问者是否有权访问该资源。

正确思路：

```java
TicketEntity ticket = ticketMapper.selectOne(
    new LambdaQueryWrapper<TicketEntity>()
        .eq(TicketEntity::getTicketId, ticketId)
        .eq(TicketEntity::getTenantId, actor.tenantId())
        .eq(TicketEntity::getOwnerId, actor.userId())
);
```

上面只是示意查询条件。实际权限规则可能是：

- 工单创建者可访问。
- 指定部门成员可访问。
- 工单处理人可访问。
- 管理员在授权范围内可访问。

这些规则应集中在权限服务或应用服务中，而不是散落在每个 Tool 方法里。

**不要只依赖模型提供的 ID，也不要只依赖前端传入的租户字段。**

---

## 五、业务规则校验与并发问题

### 1. 业务校验解决什么问题

业务校验关注的是：当前资源是否满足业务规则。

例如工单查询：

- 工单是否存在。
- 工单是否已归档。
- 当前状态是否允许查看某些字段。
- 工单是否处于保密状态。
- 当前用户是否属于允许访问的业务部门。

如果是写操作，还需要检查：

- 当前状态是否允许变更。
- 是否满足前置条件。
- 是否重复提交。
- 是否存在版本冲突。
- 是否需要人工审批。

### 2. 不要把业务规则放在 Tool 描述里

错误做法：

```java
@Tool(description = "只能查询当前用户所属租户的工单，请不要查询其他租户")
public TicketDetailsResult getTicketDetails(String ticketId) {
    // 直接查询数据库
}
```

Tool 描述中的文字只是给模型看的提示，不是强制执行的安全策略。

正确做法：

```java
ticketApplicationService.getDetails(actor, query);
```

在应用服务内部执行真实的权限和业务校验。

### 3. 校验后执行的竞态问题

假设工单状态是 `PROCESSING`：

1. 线程 A 检查状态，发现允许操作。
2. 线程 B 将工单状态改为 `CLOSED`。
3. 线程 A 继续执行操作。
4. 状态检查和实际执行之间出现竞态。

这类问题称为 TOCTOU（Time of Check to Time of Use）。

解决方式包括：

- 数据库事务。
- 乐观锁版本号。
- 条件更新。
- 必要时使用悲观锁。
- 将关键业务条件放入最终 SQL 更新条件中。

例如：

```sql
UPDATE ticket
SET status = 'ASSIGNED',
    version = version + 1
WHERE id = ?
  AND status = 'PENDING'
  AND version = ?;
```

必须检查受影响行数：

- 1 行：更新成功。
- 0 行：状态或版本已经变化，需要返回业务冲突。

**不要认为前面查询时状态合法，后面更新就一定成功。**

### 4. 幂等与重复 Tool Call

模型可能重复生成同一个 Tool Call，尤其在超时、工具异常、上下文不清楚时。

对于只读查询，重复调用通常主要影响成本和延迟。

对于写操作，重复调用可能造成：

- 重复创建工单。
- 重复扣减库存。
- 重复发送通知。
- 重复审批或执行操作。

因此写操作应使用应用层幂等机制：

- 幂等键由应用或可信请求上下文生成。
- 数据库唯一约束保证并发情况下不重复。
- 同一个幂等键、相同请求返回已有结果。
- 同一个幂等键、不同请求内容应拒绝。
- 下游执行结果不确定时先查询执行状态，不要盲目重试。

模型生成的 Tool Call ID 不应直接等同于业务幂等键：模型重试时可能生成新的 Tool Call ID。

---

## 六、业务错误与系统异常

### 1. 业务错误和系统异常的区别

**业务错误：** 系统正常运行，但当前请求不满足业务条件。

例如：

- 工单不存在。
- 工单状态不允许操作。
- 用户没有访问权限。
- 重复提交。
- 参数超出业务范围。

**系统异常：** 系统无法正常完成请求。

例如：

- 数据库连接失败。
- SQL 执行异常。
- 下游服务超时。
- 网络中断。
- 未预期的程序错误。

两者处理方式不同。

### 2. 错误分类表

| 错误类型     | 示例                 | 错误类别       | 是否建议模型重试           |
| ------------ | -------------------- | -------------- | -------------------------- |
| 参数缺失     | `ticketId` 为空      | 参数错误       | 修正参数后可重试           |
| 参数格式错误 | ID 不符合格式        | 参数错误       | 修正参数后可重试           |
| 参数超范围   | ID 长度超出限制      | 参数错误       | 修正参数后可重试           |
| 资源不存在   | 工单不存在           | 业务错误       | 通常不重试                 |
| 无权限       | 跨用户、跨租户访问   | 权限错误       | 不应通过更换身份重试       |
| 状态冲突     | 工单已关闭           | 业务错误       | 重新获取状态后再判断       |
| 重复请求     | 幂等键重复           | 业务冲突       | 查询原执行结果             |
| 数据库异常   | 数据库连接失败       | 系统异常       | 仅在确认可恢复且安全时重试 |
| 下游超时     | 结果未知             | 不确定执行结果 | 先查询执行状态             |
| 未知异常     | NullPointerException | 系统异常       | 不应向模型暴露内部堆栈     |

### 3. 统一错误码设计

建议定义稳定的错误码：

```java
public enum ToolErrorCode {

    INVALID_ARGUMENT,
    RESOURCE_NOT_FOUND,
    ACCESS_DENIED,
    BUSINESS_CONFLICT,
    DUPLICATE_REQUEST,
    DEPENDENCY_UNAVAILABLE,
    EXECUTION_TIMEOUT,
    UNKNOWN_ERROR
}
```

统一结果 DTO：

```java
public record ToolResult<T>(
    boolean success,
    String code,
    String message,
    T data,
    String traceId
) {
    public static <T> ToolResult<T> success(
        T data,
        String traceId
    ) {
        return new ToolResult<>(
            true,
            "SUCCESS",
            "操作成功",
            data,
            traceId
        );
    }

    public static <T> ToolResult<T> failure(
        String code,
        String message,
        String traceId
    ) {
        return new ToolResult<>(
            false,
            code,
            message,
            null,
            traceId
        );
    }
}
```

这里的错误 DTO 是应用设计，不是 Spring AI 固定要求的返回格式。

### 4. 哪些错误可以返回给模型

可以返回经过控制的业务信息：

```json
{
  "success": false,
  "code": "INVALID_ARGUMENT",
  "message": "工单编号格式不正确，请检查编号格式。",
  "data": null,
  "traceId": "trace-abc123"
}
```

不应该返回：

- 数据库连接字符串。
- SQL 原文。
- Java 堆栈。
- 内部服务器地址。
- Access Token。
- 密码。
- 其他租户的数据。
- 未脱敏的敏感业务字段。

权限错误也应注意防止资源枚举。对于不应让用户判断资源是否存在的场景，可以统一返回“资源不存在或无权访问”，而不是明确区分存在但无权访问。

### 5. 错误重试必须有边界

建议按错误类型制定策略：

| 错误类型       | 策略                               |
| -------------- | ---------------------------------- |
| 参数错误       | 提示模型或用户修正参数             |
| 业务错误       | 返回业务原因，不进行无意义重试     |
| 权限错误       | 拒绝执行，不允许模型自行更换身份   |
| 系统暂时不可用 | 根据幂等性、重试预算决定是否重试   |
| 超时且结果未知 | 先查询执行状态                     |
| 未知异常       | 记录完整内部日志，对外返回通用错误 |

必须设置：

- 最大工具调用轮次。
- 单个工具超时时间。
- 整个请求的总时间预算。
- 单个用户或会话的调用频率限制。
- 重试次数和退避策略。

不要让模型因为反复收到错误，就无限调用同一个工具。

---

## 七、完整工程案例：getTicketDetails

### 1. 目标与职责分层

实现一个只读工单详情工具：

```text
getTicketDetails(ticketId)
```

职责划分：

| 组件                             | 职责                       |
| -------------------------------- | -------------------------- |
| Spring AI Tool                   | 暴露工具定义，接收模型参数 |
| DTO                              | 定义参数契约               |
| DtoValidationService             | 执行 Bean Validation       |
| CurrentActorProvider             | 获取服务端可信身份         |
| TicketApplicationService         | 业务规则和权限检查         |
| TicketMapper                     | 数据访问                   |
| TicketDetailsResult              | 控制对外返回字段           |
| Exception Handler / Tool Adapter | 将异常映射成安全结果       |

### 2. DTO

```java
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TicketDetailsQuery(

    @NotBlank(message = "工单编号不能为空")
    @Size(min = 14, max = 14, message = "工单编号长度必须为14位")
    @Pattern(
        regexp = "^TK[0-9]{12}$",
        message = "工单编号格式不正确"
    )
    String ticketId

) {
}
```

### 3. 返回 DTO：使用字段白名单

```java
import java.time.LocalDateTime;

public record TicketDetailsResult(
    String ticketId,
    String title,
    String status,
    String priority,
    String deviceCode,
    LocalDateTime createdAt
) {
}
```

不要直接返回 `TicketEntity`。

数据库实体可能包含：

- 创建人内部 ID。
- 租户 ID。
- 内部备注。
- 处理人员工号。
- 敏感联系方式。
- 数据库内部状态字段。

模型只需要完成当前任务所需的字段。

### 4. 应用服务

```java
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketApplicationService {

    private final TicketMapper ticketMapper;
    private final TicketPermissionService permissionService;

    public TicketApplicationService(
        TicketMapper ticketMapper,
        TicketPermissionService permissionService
    ) {
        this.ticketMapper = ticketMapper;
        this.permissionService = permissionService;
    }

    @Transactional(readOnly = true)
    public TicketDetailsResult getDetails(
        Actor actor,
        TicketDetailsQuery query
    ) {
        TicketEntity ticket = ticketMapper
            .selectAccessibleTicket(
                query.ticketId(),
                actor.userId(),
                actor.tenantId()
            );

        if (ticket == null) {
            throw new TicketNotFoundOrForbiddenException();
        }

        permissionService.checkRead(actor, ticket);

        return new TicketDetailsResult(
            ticket.getTicketId(),
            ticket.getTitle(),
            ticket.getStatus(),
            ticket.getPriority(),
            ticket.getDeviceCode(),
            ticket.getCreatedAt()
        );
    }
}
```

这里的 `TicketMapper`、`TicketPermissionService`、`Actor`、`TicketEntity` 和异常类都是应用自定义类型。

示例采用“查询时先限制用户和租户范围，再执行权限判断”的思路，避免先按全局 ID 查询后泄露资源信息。实际项目应根据部门、处理人、数据范围等规则扩展查询条件。

### 5. Tool 方法

```java
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class TicketTools {

    private final DtoValidationService validationService;
    private final TicketApplicationService ticketApplicationService;

    public TicketTools(
        DtoValidationService validationService,
        TicketApplicationService ticketApplicationService
    ) {
        this.validationService = validationService;
        this.ticketApplicationService = ticketApplicationService;
    }

    @Tool(
        description = """
            查询工单详细信息。
            只用于查询工单，不会创建、修改或删除工单。
            只能查询当前调用用户有权访问的工单。
            需要提供工单业务编号。
            """
    )
    public TicketDetailsResult getTicketDetails(
        @ToolParam(description = "工单业务编号，例如 TK202612010001")
        String ticketId,
        ToolContext toolContext
    ) {
        TicketDetailsQuery query =
            new TicketDetailsQuery(ticketId);

        validationService.validate(query);

        Actor actor = ActorFactory.fromTrustedToolContext(toolContext);

        return ticketApplicationService.getDetails(actor, query);
    }
}
```

这里有三个特别重要的点：

1. `@Tool` 声明工具，`@ToolParam` 描述模型参数。
2. Tool 方法显式调用 `validationService.validate(query)`，不依赖注解自动触发。
3. `ActorFactory.fromTrustedToolContext` 只读取服务端构建的可信上下文，不读取模型传入的身份字段。

`ToolContext` 的具体构建和传递应使用 Spring AI 1.1.8 的 API；不能把用户文本中出现的 `tenantId` 或 `userId` 放入可信上下文。

### 6. 身份上下文构建

在经过 Spring Security 认证的请求入口中：

```java
Actor actor = currentActorProvider.currentActor();

Map<String, Object> toolContext = Map.of(
    "actorId", actor.userId(),
    "tenantId", actor.tenantId(),
    "traceId", traceId
);
```

随后由应用将这份上下文传递给 Spring AI 的工具调用流程。

`ActorFactory` 只从 `ToolContext.getContext()` 读取这些服务端注入的值，并转换为应用内部 `Actor`。必须对缺失、类型不正确的上下文拒绝执行，不能退化为使用模型提供的身份。

### 7. MyBatis-Plus 数据访问边界

不要这样做：

```java
ticketMapper.selectById(ticketId);
```

如果资源访问受用户、租户或部门限制，查询条件必须体现授权范围。

可以使用 MyBatis-Plus 的 Lambda Wrapper：

```java
LambdaQueryWrapper<TicketEntity> wrapper =
    new LambdaQueryWrapper<>();

wrapper.eq(TicketEntity::getTicketId, ticketId)
       .eq(TicketEntity::getTenantId, actor.tenantId())
       .eq(TicketEntity::getOwnerId, actor.userId());

TicketEntity ticket = ticketMapper.selectOne(wrapper);
```

这是最简单的“仅工单所有者可访问”示例。

真实项目如果允许部门成员、处理人或管理员访问，需要把授权规则统一到权限服务或数据权限层，不能把“所有者条件”机械地复制到所有场景。

MyBatis-Plus 的租户插件可以作为租户隔离的辅助机制，但不能替代完整的资源级授权。尤其要检查：

- 是否有绕过租户插件的原生 SQL。
- 是否有手动忽略租户条件的查询。
- 是否存在跨租户关联查询。
- 是否对用户、部门和资源权限进行了正确组合。
- 是否对批量查询逐条保证授权范围。

---

## 八、异常处理示例

### 1. 自定义异常

```java
public class InvalidToolArgumentException
        extends RuntimeException {

    public InvalidToolArgumentException(String message) {
        super(message);
    }
}
```

```java
public class TicketNotFoundOrForbiddenException
        extends RuntimeException {
}
```

```java
public class UnauthenticatedException
        extends RuntimeException {
}
```

业务冲突、系统异常等也应有对应异常类型，避免所有失败都抛出 `RuntimeException` 后无法区分。

### 2. 在 Tool 边界进行安全转换

可将异常转换为统一的工具错误结果：

```java
public class TicketToolErrorMapper {

    public ToolResult<TicketDetailsResult> toResult(
        RuntimeException ex,
        String traceId
    ) {
        if (ex instanceof InvalidToolArgumentException) {
            return ToolResult.failure(
                "INVALID_ARGUMENT",
                "工单编号格式或参数不合法。",
                traceId
            );
        }

        if (ex instanceof UnauthenticatedException) {
            return ToolResult.failure(
                "UNAUTHENTICATED",
                "当前请求未通过身份认证。",
                traceId
            );
        }

        if (ex instanceof TicketNotFoundOrForbiddenException) {
            return ToolResult.failure(
                "RESOURCE_UNAVAILABLE",
                "工单不存在或当前用户无权访问。",
                traceId
            );
        }

        // 详细异常记录在服务端日志中，不返回堆栈给模型。
        return ToolResult.failure(
            "INTERNAL_ERROR",
            "查询服务暂时无法完成请求。",
            traceId
        );
    }
}
```

注意：以上是应用层异常转换示例，不是 Spring AI 固定的异常处理 API。Spring AI 1.1.x 还提供工具执行异常处理相关扩展点，但具体如何将异常返回模型，应结合所选 ToolCallback、工具执行方式及调用闭环设计。

对于异常结果，必须明确区分：

- 业务失败。
- 参数失败。
- 权限拒绝。
- 系统失败。
- 执行结果未知。

不要把所有异常都转换成“工单不存在”，也不要把所有异常都交给模型自行猜测。

---

## 九、三个重点安全失败场景

### 场景一：模型传入其他租户 ID

模型生成：

```json
{
  "ticketId": "TK202612010001",
  "tenantId": "TENANT_B"
}
```

错误实现：

```java
ticketMapper.selectByTicketIdAndTenantId(
    ticketId,
    modelTenantId
);
```

问题：

- 把模型提供的租户 ID 当成可信身份。
- 可能形成跨租户访问。
- 即使 Schema 声明 `tenantId` 为字符串，也没有解决授权问题。

正确做法：

1. Tool 参数只保留 `ticketId`。
2. 租户身份从服务端认证主体或可信 ToolContext 获取。
3. 数据查询绑定可信租户范围。
4. 资源级权限服务进行授权。
5. 增加跨租户测试。

### 场景二：工单 ID 合法，但用户没有权限

模型提交：

```json
{
  "ticketId": "TK202612010001"
}
```

这个参数可能同时通过：

- JSON Schema。
- DTO 校验。
- 工单编号格式检查。

但这不代表用户有权访问。

正确做法：

- 认证身份由 Spring Security 提供。
- 查询必须带用户和租户数据范围。
- 资源级授权由业务服务完成。
- 无权限时不返回工单内容。
- 根据系统安全策略，统一返回“资源不存在或无权访问”。

这就是为什么**参数合法性不等于访问合法性**。

### 场景三：数据库异常被误判为资源不存在

错误实现：

```java
try {
    return ticketMapper.selectById(ticketId);
} catch (Exception ex) {
    return null;
}
```

问题：

- 数据库故障、SQL 异常、程序异常都变成 `null`。
- 模型可能向用户错误地声称“工单不存在”。
- 运维无法准确判断真实故障。

正确做法：

- 资源不存在使用明确的业务结果。
- 权限拒绝使用明确的权限结果。
- 数据库异常保留为系统异常。
- 日志记录异常类型、Trace ID 和工具名称。
- 对模型只返回经过脱敏的通用错误信息。

---

## 十、测试设计：证明每一层都生效

### 1. 测试矩阵

| 测试场景          | 预期结果                       | 主要验证层 |
| ----------------- | ------------------------------ | ---------- |
| 正常工单编号      | 返回白名单字段                 | 全链路     |
| `ticketId = null` | 参数校验失败                   | DTO        |
| 空字符串或纯空格  | 参数校验失败                   | DTO        |
| 非法字符          | 参数校验失败                   | DTO        |
| 超长编号          | 参数校验失败                   | DTO        |
| 不存在的工单      | 返回资源不可用                 | 业务       |
| 跨用户访问        | 拒绝访问                       | 权限       |
| 跨租户访问        | 拒绝访问                       | 权限       |
| 未认证请求        | 拒绝执行                       | 身份认证   |
| 伪造 `tenantId`   | 不作为授权依据                 | 安全边界   |
| 数据库异常        | 返回系统错误                   | 异常处理   |
| 工单状态并发变化  | 冲突或重新判断                 | 并发控制   |
| 重复调用          | 只读查询可控；写操作不重复执行 | 幂等性     |

### 2. DTO 单元测试

```java
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TicketDetailsQueryTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        validator = Validation
            .buildDefaultValidatorFactory()
            .getValidator();
    }

    @Test
    void shouldAcceptValidTicketId() {
        var query = new TicketDetailsQuery(
            "TK202612010001"
        );

        assertTrue(validator.validate(query).isEmpty());
    }

    @Test
    void shouldRejectBlankTicketId() {
        var query = new TicketDetailsQuery(" ");

        assertFalse(validator.validate(query).isEmpty());
    }

    @Test
    void shouldRejectInvalidTicketId() {
        var query = new TicketDetailsQuery(
            "INVALID-ID"
        );

        assertFalse(validator.validate(query).isEmpty());
    }

    @Test
    void shouldRejectOverLengthTicketId() {
        var query = new TicketDetailsQuery(
            "TK202612010001EXTRA"
        );

        assertFalse(validator.validate(query).isEmpty());
    }
}
```

测试重点：

- DTO 测试不需要启动模型。
- DTO 测试不需要连接数据库。
- 测试目标是验证约束本身。
- 集成测试再验证 Tool 到业务服务的调用链。

### 3. 权限集成测试

至少覆盖以下组合：

```text
用户 A + 租户 A + 工单 A → 允许
用户 A + 租户 A + 工单 B → 按权限规则拒绝
用户 B + 租户 B + 工单 A → 拒绝
未认证用户 + 任意工单 → 拒绝
用户 A + 伪造租户 B 参数 → 伪造字段不能影响授权
```

测试时不能只验证 HTTP 接口，还要验证 Tool 执行入口。否则可能出现 HTTP 接口有权限检查，而 Tool 绕过权限检查的情况。

### 4. 测试层次

| 测试类型        | 测试对象                               | 是否需要真实模型 |
| --------------- | -------------------------------------- | ---------------- |
| 单元测试        | DTO、校验器、错误映射                  | 否               |
| 应用服务测试    | 业务规则、权限判断                     | 否               |
| Mapper 集成测试 | 租户范围、资源查询                     | 否               |
| Tool 集成测试   | Tool 参数解析、DTO 校验、上下文传递    | 通常不需要       |
| 模型端到端测试  | 模型是否选择正确工具、生成参数是否合理 | 是               |

不要把模型是否选对工具作为权限测试的替代。权限测试必须能够绕过模型，直接构造恶意参数验证服务端拒绝行为。

---

## 十一、必须补充的工程知识

### 1. DTO 不可变性与批量赋值漏洞

建议：

- 输入 DTO 使用 `record` 或不可变对象。
- 不直接将请求参数映射到数据库实体。
- 不使用模型参数批量更新实体。
- 只允许更新明确白名单字段。
- 对嵌套 DTO 执行级联校验。

### 2. SQL 注入

不要将模型生成的字符串拼接进 SQL：

```java
// 错误示意：不要拼接模型输入
String sql = "SELECT * FROM ticket WHERE id = '" + ticketId + "'";
```

正确做法：

- MyBatis-Plus Wrapper 参数化查询。
- MyBatis `#{}` 参数绑定。
- 动态排序字段使用固定白名单。
- 不允许模型提供原始 SQL 并直接执行。

### 3. 路径穿越

如果工具涉及文件读取，不要直接相信模型提供的文件路径。

需要：

- 固定允许访问的根目录。
- 路径规范化。
- 检查规范化后的路径仍位于允许目录下。
- 拒绝 `../` 等越界路径。
- 避免符号链接绕过。

### 4. 超长输入与资源消耗

对模型生成的参数设置合理上限：

- 字符串最大长度。
- 集合最大元素数。
- 嵌套对象最大深度。
- 批量查询最大数量。
- 单次工具调用时间预算。
- 单个会话最大工具调用次数。

否则可能造成数据库压力、Token 消耗和模型循环调用。

### 5. DTO 契约版本兼容

工具参数 Schema 是模型与应用之间的契约。

变更时要考虑：

- 新增必填字段可能破坏旧调用。
- 删除字段可能影响旧模型生成结果。
- 修改字段含义可能造成业务错误。
- 枚举新增值需要考虑旧模型是否理解。
- 工具版本升级时，应保留兼容期或提供新工具名称。

建议在工具注册和审计中记录工具版本，例如：

```text
ticket.getDetails.v1
ticket.getDetails.v2
```

不要让一个工具名称长期承载不断变化且不兼容的参数结构。

### 6. 权限撤销与执行时授权

不要只在用户登录时检查一次权限。

对于延迟执行、异步任务或长时间等待的工具调用：

- 执行前重新检查当前权限。
- 检查租户、部门和资源授权是否仍然有效。
- 权限已撤销时拒绝执行。
- 不把过期的角色列表当作永久授权凭证。

### 7. 审计与可观测性

建议记录：

| 字段                   | 用途                             |
| ---------------------- | -------------------------------- |
| traceId                | 串联模型请求与工具执行           |
| toolName / toolVersion | 识别工具及契约版本               |
| toolCallId             | 关联模型工具调用（若协议层提供） |
| actorId                | 识别真实调用者                   |
| tenantId               | 定位租户范围                     |
| 参数摘要               | 排查参数问题，注意脱敏           |
| 权限决策               | 记录允许或拒绝                   |
| duration               | 记录执行耗时                     |
| resultCode             | 统计成功和失败                   |
| exceptionType          | 定位系统故障                     |

不要记录完整敏感参数、密码、Token、完整工单内容或其他租户数据。

建议监控：

- 参数校验失败率。
- 权限拒绝次数。
- 工具调用成功率。
- 工具执行 P95/P99 耗时。
- 数据库异常率。
- 模型重复调用率。
- 工具超时率。
- 幂等重复请求拦截次数。

### 8. 取消与超时

模型请求被取消，不代表已经开始的数据库事务或下游操作一定自动回滚。

应区分：

- 尚未执行：可以直接终止。
- 正在执行只读查询：尽可能取消底层任务。
- 已经提交写事务：不能假设取消请求会撤销事务。
- 下游操作结果未知：先查询执行状态，再决定是否补偿或重试。

---

## 十二、Spring AI 1.1.8 API 使用边界

### 1. 本章涉及的主要 API

| API                      | 所属职责                                       |
| ------------------------ | ---------------------------------------------- |
| `@Tool`                  | 声明工具方法                                   |
| `@ToolParam`             | 描述工具参数                                   |
| `ToolCallback`           | 工具定义与执行回调抽象                         |
| `ToolDefinition`         | 工具名称、描述和输入 Schema                    |
| `ToolContext`            | 向工具传递非模型上下文                         |
| `ToolCallbackProvider`   | 提供工具回调集合                               |
| `ToolCallingChatOptions` | 控制工具调用选项，包括内部工具执行配置         |
| `ToolCallAdvisor`        | Spring AI 1.1.x 的 ChatClient 工具调用循环支持 |

### 2. 自动参数转换不等于自动业务校验

Spring AI 提供工具参数 Schema 生成、参数转换和工具执行机制。

但不要将以下事情混为一谈：

- Spring AI 能将工具参数转换成 Java 参数。
- Bean Validation 能验证 DTO 约束。
- Spring Security 能提供认证上下文。
- 应用服务能执行业务规则和资源授权。

它们是不同的责任。

**必须自行确认 Tool 方法入口是否显式执行了 DTO 校验和权限检查。**

### 3. 自动执行与手动控制

Spring AI 1.1.8 的 `ToolCallingChatOptions` 提供 `internalToolExecutionEnabled` 相关选项，用于控制 ChatModel 是否在内部执行工具。

Spring AI 1.1.x 的 `ToolCallAdvisor` 可以在 ChatClient 调用链中处理工具调用循环。

无论使用哪种方式：

- 工具参数校验仍应在实际执行入口完成。
- 权限校验仍应在业务服务执行前完成。
- 不能把“框架自动执行工具”理解成“框架自动完成业务授权”。
- 需要精细控制执行、审计、确认或错误处理时，应考虑由应用控制工具执行流程。

**版本提醒：** Spring AI 后续版本调整过工具调用 Advisor 等 API。Spring AI 1.1.8 应以 1.1.x 对应 Javadoc 为准，不要把 2.0 文档中的 `ToolCallingAdvisor` 等新 API 直接复制到 1.1.8 项目。

---

## 十三、核心知识总结

### 1. 必须记住的四句话

1. **Schema 校验**：参数结构是否符合工具契约。
2. **DTO 校验**：Java 输入对象是否符合字段约束。
3. **业务校验**：当前业务条件是否允许执行。
4. **权限校验**：当前真实调用者是否有权访问目标资源。

### 2. 正确的工程调用链

```text
模型生成 Tool Call
    ↓
Spring AI 解析工具参数
    ↓
应用检查工具是否允许调用
    ↓
参数结构校验
    ↓
DTO 显式校验
    ↓
获取服务端可信身份
    ↓
资源级权限校验
    ↓
业务规则校验
    ↓
业务服务执行
    ↓
结果 DTO 白名单转换
    ↓
异常分类与敏感信息过滤
    ↓
返回 Tool Result
```

### 3. 最容易犯的错误

| 错误做法                            | 正确做法                                                |
| ----------------------------------- | ------------------------------------------------------- |
| 认为 JSON Schema 通过就可以执行     | 应用重新验证并执行完整校验链                            |
| 认为 `@NotBlank` 写了就自动生效     | Tool 入口显式调用 Validator，或确认代理方法校验确实生效 |
| 接受模型提供的 `userId`、`tenantId` | 从服务端可信上下文获取身份                              |
| 只按 ID 查询数据库                  | 结合租户、用户和资源权限查询                            |
| 直接返回数据库实体                  | 返回字段白名单 DTO                                      |
| 所有异常都返回 null                 | 对参数、业务、权限、系统错误分类                        |
| 数据库异常返回“资源不存在”          | 保留系统异常语义并安全映射                              |
| 只在查询前检查状态                  | 通过事务、版本号或条件更新防止竞态                      |
| 依赖 Prompt 约束权限                | 在服务端执行授权                                        |
| 允许模型无限重试                    | 设置轮次、超时和重试预算                                |

---

## 十四、核心面试题及参考答案

### 1. JSON Schema 校验和 Bean Validation 有什么区别？

**参考答案：**

JSON Schema 描述模型调用工具时应该提交的数据结构，主要约束字段类型、必填项、枚举和参数范围。

Bean Validation 约束 Java DTO 的字段，例如 `@NotBlank`、`@Size` 和 `@Pattern`。

前者属于工具输入契约，后者属于 Java 应用内部的数据校验。两者都不能替代业务规则校验和权限校验。

### 2. 为什么 `@NotBlank` 不代表 Tool 参数一定经过校验？

**参考答案：**

`@NotBlank` 只是声明 Bean Validation 约束。是否执行取决于实际调用路径。

Spring MVC 对 Controller 参数有自己的校验机制，但 Spring AI Tool 方法不是 MVC Controller 参数绑定流程。

因此不能假设 Tool 调用会自动触发 DTO 校验。可靠方式是注入 `jakarta.validation.Validator`，在 Tool 执行入口显式调用 `validator.validate(dto)`。

### 3. 为什么不能接受模型传入的 tenantId？

**参考答案：**

模型生成的参数是不可信输入。模型可以生成任意字符串，不能证明它代表真实调用者所属租户。

租户身份必须由服务端从可信认证上下文获取，并在数据库查询和权限服务中执行租户范围限制。Schema 即使限制了 tenantId 格式，也无法证明用户有权访问该租户。

### 4. 工单 ID 合法且存在，为什么仍然可能不能查询？

**参考答案：**

ID 合法只代表参数格式正确，资源存在只代表数据库中有该记录。

还必须判断当前用户是否具有该资源的访问权限。否则可能形成 IDOR 或跨租户越权。

### 5. 什么是 IDOR？如何防止？

**参考答案：**

IDOR 是不安全直接对象引用，攻击者通过修改资源 ID 访问其他用户或租户的资源。

防护方式是每次访问都执行资源级授权，查询时结合用户、租户、部门等权限范围，不能只根据资源 ID 查询。

### 6. 为什么不应该直接把数据库实体返回给模型？

**参考答案：**

数据库实体通常包含超出当前业务需要的字段，例如租户 ID、内部备注、创建人信息和敏感字段。

应该使用专门的结果 DTO，只返回模型完成当前任务所需要的字段，降低数据泄露和契约耦合风险。

### 7. 业务校验和权限校验有什么区别？

**参考答案：**

业务校验判断当前操作是否符合业务规则，例如工单是否处于可处理状态。

权限校验判断当前调用者是否有权执行该操作，例如当前用户是否有权访问该工单。

一个操作可能业务上允许，但当前用户无权执行；也可能用户有权限，但工单状态不允许执行。

### 8. 为什么校验后执行仍然可能发生错误？

**参考答案：**

因为校验与执行之间可能发生并发状态变化，即 TOCTOU 问题。

例如校验时工单是待处理状态，执行前另一个线程已经关闭工单。需要通过事务、乐观锁、条件更新或适当的锁机制保证最终执行条件。

### 9. Spring Security 的 SecurityContext 为什么在异步线程中可能丢失？

**参考答案：**

Servlet 环境下 Spring Security 默认使用 ThreadLocal 保存 SecurityContext。新线程不会天然拥有原请求线程的上下文。

可以使用 Spring Security 的 DelegatingSecurityContextRunnable 或 DelegatingSecurityContextExecutor 等并发支持，但更稳妥的做法是显式传递最小化的可信 Actor 上下文，并在实际执行时重新授权。

### 10. Tool 执行超时后为什么不能直接重试？

**参考答案：**

超时只能说明调用方没有及时收到结果，不代表业务操作一定没有执行。

如果数据库事务已经提交，只是响应丢失，直接重试可能造成重复执行。应先查询执行状态，并对写操作设计幂等键和唯一约束。

### 11. 参数错误、业务错误和系统异常应该如何区分？

**参考答案：**

参数错误表示输入不符合契约；业务错误表示输入合法但业务条件不满足；系统异常表示基础设施或程序执行出现故障。

三者应有不同错误码、日志和重试策略，不能统一转换为 null 或“资源不存在”。

### 12. ToolContext 是否可以直接作为权限系统？

**参考答案：**

不能。ToolContext 只是 Spring AI 提供的非模型上下文传递机制。

应用可以把服务端构建的用户 ID、租户 ID 等传入 ToolContext，但仍然必须由业务服务和权限系统执行授权。ToolContext 本身不会验证这些数据是否可信。

---

## 十五、必须掌握的知识清单

### 概念与职责

- [ ] 能解释 JSON Schema、DTO、业务校验、权限校验的区别。
- [ ] 能解释为什么模型生成的参数是不可信输入。
- [ ] 能区分身份认证、角色授权和资源级授权。
- [ ] 能解释 IDOR 和跨租户越权风险。

### Spring AI 与 Java API

- [ ] 能使用 Spring AI 1.1.8 的 `@Tool` 声明工具。
- [ ] 能使用 `@ToolParam` 描述模型参数。
- [ ] 能解释 Tool 参数 Schema 的作用和局限。
- [ ] 能使用 `jakarta.validation.Validator` 显式校验 DTO。
- [ ] 能解释 `@Valid`、`@Validated` 的使用边界。
- [ ] 能解释 `ToolContext` 不是权限系统。

### 工程实现

- [ ] 能设计不可变 Tool Input DTO。
- [ ] 能设计字段白名单结果 DTO。
- [ ] 能从服务端认证上下文获取 Actor。
- [ ] 能在业务服务中完成资源级授权。
- [ ] 能使用 MyBatis-Plus 构造带权限范围的查询。
- [ ] 能区分业务异常和系统异常。
- [ ] 能设计统一错误码和安全错误消息。
- [ ] 能处理并发状态变化、重复请求和超时。

### 安全与测试

- [ ] 能防止模型伪造 `userId`、`tenantId` 和角色。
- [ ] 能防止 IDOR 和跨租户数据访问。
- [ ] 能防止 SQL 注入和批量赋值漏洞。
- [ ] 能测试空值、超长参数、非法格式和额外字段。
- [ ] 能测试未认证、跨用户、跨租户和无权限访问。
- [ ] 能测试数据库异常和并发状态变化。
- [ ] 能记录 Trace ID、权限决策和异常类型，同时避免敏感数据泄露。

---

## 十六、官方参考资料

以下资料用于核对框架能力和 API。Spring AI 以 1.1.x / 1.1.8 对应 API 为准；Spring Boot 与 Spring Security 参考指定版本对应文档。

1. **Tool Calling :: Spring AI Reference | Spring AI 工具调用参考**  
   https://docs.spring.io/spring-ai/reference/api/tools.html  
   用于了解 `@Tool`、`@ToolParam`、`ToolCallback`、参数 Schema 和 `ToolContext`。注意当前参考站点可能展示后续版本演进，具体代码以 1.1.8 Javadoc 为准。

2. **org.springframework.ai.tool.annotation (Spring AI Parent 1.1.x API) | Spring AI 工具注解包 API**  
   https://docs.spring.io/spring-ai/docs/1.1.x/api/org/springframework/ai/tool/annotation/package-summary.html  
   核对 `@Tool` 与 `@ToolParam`。

3. **ToolContext (Spring AI Parent 1.1.8 API) | Spring AI 1.1.8 工具上下文 API**  
   https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html  
   核对 1.1.8 的 `ToolContext` 类型及上下文访问方式。

4. **ToolCallingChatOptions (Spring AI Parent 1.1.8 API) | Spring AI 1.1.8 工具调用选项 API**  
   https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/model/tool/ToolCallingChatOptions.html  
   核对工具调用选项及内部工具执行控制。

5. **Java Bean Validation :: Spring Framework 6.2 | Spring Framework 6.2 的 Java Bean Validation**  
   https://docs.spring.io/spring-framework/reference/6.2/core/validation/beanvalidation.html  
   核对 `Validator`、`@Valid`、`@Validated` 和方法校验机制。

6. **Validation :: Spring Boot 3.5 | Spring Boot 3.5 参数校验**  
   https://docs.spring.io/spring-boot/3.5/reference/io/validation.html  
   核对 `spring-boot-starter-validation` 与方法级校验配置。

7. **Servlet Authentication Architecture :: Spring Security 6.5 | Spring Security 6.5 Servlet 身份认证架构**  
   https://docs.spring.io/spring-security/reference/6.5/servlet/authentication/architecture.html  
   核对 `SecurityContextHolder`、认证主体和 ThreadLocal 行为。

8. **Concurrency Support :: Spring Security 6.5 | Spring Security 6.5 并发支持**  
   https://docs.spring.io/spring-security/reference/6.5/features/integrations/concurrency.html  
   核对异步线程中的 SecurityContext 传递方式。

---

**本章最终验收目标：**

能够独立实现一个 Spring AI 1.1.8 Tool，清楚说明模型参数如何进入 Java 应用，如何完成 Schema 与 DTO 校验，如何从服务端获取真实身份，如何执行资源级授权和业务规则校验，以及如何将业务错误与系统异常安全地返回给模型。

真正合格的 Tool，不是“模型能调用成功”，而是**即使模型给出错误参数、伪造身份、请求越权资源或重复发起调用，应用仍然能够在服务端正确拒绝或安全处理。**