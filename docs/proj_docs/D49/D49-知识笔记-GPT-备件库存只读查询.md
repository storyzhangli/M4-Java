# 实时库存数据、缓存新鲜度与模型回答不确定性

> **适用场景：** 设备维修备件库存只读查询  
> **核心 Tool：** `querySparePartInventory(partCode, warehouseId)`  
> **技术基线：** JDK 21、Spring Boot 3.5.16、Spring Security、Spring AI 1.1.8、PostgreSQL 18.7、pgvector 0.8.7、Maven 3.9.16、MyBatis-Plus 3.5.17  
> **核心原则：** 模型负责理解问题、调用工具和组织语言；库存数量、单位、来源、更新时间和状态必须由可信业务系统提供。未知不能伪装成有货或无货。

---

## 一、先建立正确的认知：库存事实不等于模型知道的知识

### 1.1 库存查询为什么属于实时业务数据问题

假设用户向维修助手提问：

> 设备 A 的控制模块还有库存吗？如果有，能否安排更换？

模型可能知道：

- 控制模块是一种常见工业备件。
- 维修手册中记载了控制模块的型号。
- 历史对话中曾经提到仓库有 5 个控制模块。
- 某份 RAG 文档记录了上个月的库存情况。

但这些信息不能证明当前库存仍然是 5 个。

库存会受到以下业务行为影响：

- 入库：采购到货、退料入库、调拨入库。
- 出库：领料、销售出库、维修领用。
- 预留：工单预留、生产任务预留。
- 锁定：盘点冻结、质量冻结、异常锁定。
- 调拨：从一个仓库转移到另一个仓库。
- 盘点调整：账面库存与实物盘点结果发生差异。
- 批次管理：不同批次可能有不同质量状态和可用性。

因此，库存是不断变化的业务事实，不是静态知识。

**正确的职责划分：**

| 参与者             | 应承担的职责                               | 不应承担的职责                     |
| ------------------ | ------------------------------------------ | ---------------------------------- |
| 大语言模型         | 理解用户意图、选择 Tool、解释 Tool Result  | 推测实时库存数量                   |
| RAG                | 提供备件说明、维修手册、物料知识           | 证明当前库存数量                   |
| Tool               | 接收查询参数、调用业务服务、返回结构化结果 | 自行编造库存或绕过权限             |
| 库存业务服务       | 按业务口径计算库存、识别数据状态           | 将未知数据伪装成正常库存           |
| 数据库 / ERP / WMS | 保存或提供库存事实                         | 自动保证所有缓存和下游副本实时一致 |

### 1.2 库存事实的可信来源

企业库存系统可能有多种数据来源。

| 数据来源     | 典型内容                               | 能否直接作为当前库存事实                     |
| ------------ | -------------------------------------- | -------------------------------------------- |
| ERP          | 采购、入库、出库、财务库存等           | 取决于 ERP 的库存职责和同步时效              |
| WMS          | 仓库、库位、批次、实物库存、出入库作业 | 若其是库存权威系统，可以作为事实来源         |
| 库存服务     | 聚合库存、可用库存、预留与锁定数量     | 若业务明确指定其为权威服务，可以作为查询入口 |
| 业务数据库   | 库存余额、库存流水、预留记录           | 取决于数据模型、事务和业务口径               |
| Redis        | 数据库或库存服务的缓存副本             | 通常是加速读取的副本，不天然是权威来源       |
| RAG 文档     | 物料说明、维修手册、历史库存报表       | 不应作为实时库存依据                         |
| 历史对话     | 用户以前提到的库存信息                 | 不应作为当前库存依据                         |
| 模型生成文本 | 模型根据上下文生成的数量或描述         | 不是库存事实来源                             |

这里最重要的不是哪一种数据库更可靠，而是系统必须明确：

1. 哪个系统是库存权威来源。
2. 库存数据由哪个系统维护。
3. 库存服务是否从权威系统同步数据。
4. 同步是否存在延迟。
5. 当前返回的数据能否满足业务允许的陈旧窗口。

例如：

```text
WMS（库存权威系统）
       |
       | 库存变更事件 / API 同步
       v
库存业务服务
       |
       +------ PostgreSQL（业务库存数据）
       |
       +------ Redis（查询缓存）
       |
       v
Spring AI Inventory Tool
       |
       v
模型组织回答
```

以上只是一个可能的架构。不能因为项目使用 PostgreSQL 或 Redis，就直接认定它们是库存权威数据源。权威性必须由实际业务系统职责和数据流转机制确定。

### 1.3 主数据、交易数据、库存余额与模型文本

理解库存，至少要区分以下几类数据。

**1. 主数据（Master Data）**

描述物料本身：

- 物料编码。
- 物料名称。
- 规格型号。
- 基本计量单位。
- 单位换算关系。
- 是否启用。
- 物料类别。

主数据回答的是：

> 这个物料是什么？

它不回答：

> 这个物料现在还有多少？

**2. 交易数据（Transaction Data）**

描述库存变化：

- 入库单。
- 出库单。
- 调拨单。
- 领料单。
- 退料单。
- 预留单。
- 盘点调整单。

交易数据回答的是：

> 库存为什么发生变化？

**3. 库存余额（Inventory Balance）**

描述某个物料在特定仓库、库位、批次和计量单位下的当前余额。

它回答的是：

> 在指定库存维度和统计口径下，现在有多少库存？

**4. 模型生成文本（Generated Text）**

模型可能生成：

> 仓库当前有 12 件，可以直接领用。

这句话只有在对应 Tool Result 确实提供了 12 件可用库存，并且单位、仓库、时间和状态一致时，才有事实依据。

模型输出不是库存数据库，也不能成为下一次库存查询的权威输入。

---

## 二、理解库存数量：实物库存不等于可用库存

### 2.1 常见库存数量口径

库存系统中常见以下数量：

| 字段                     | 含义                             | 说明                             |
| ------------------------ | -------------------------------- | -------------------------------- |
| 实物库存 `onHandQty`     | 当前账面或系统记录的实物数量     | 不代表全部可领用                 |
| 锁定库存 `lockedQty`     | 被系统锁定、冻结或限制使用的数量 | 具体锁定原因取决于业务           |
| 预留库存 `reservedQty`   | 已分配给工单、订单或任务的数量   | 尚未实际出库，也不能随意重复分配 |
| 可用库存 `availableQty`  | 按业务规则计算出的可使用数量     | 必须明确计算口径                 |
| 在途库存 `inTransitQty`  | 正在采购、调拨或运输中的数量     | 通常不能直接视为仓库现货         |
| 待检库存 `inspectionQty` | 等待质量检验的库存               | 是否可用取决于质量状态和业务规则 |

一个简化的计算模型：

\[
Available = OnHand - Locked - Reserved
\]

例如：

```text
实物库存：100 件
锁定库存：10 件
预留库存：20 件

可用库存 = 100 - 10 - 20 = 70 件
```

但必须注意：

- 不同系统对 `lockedQty` 和 `reservedQty` 的定义可能重叠。
- 有些系统已经将锁定数量包含在预留数量中。
- 有些系统的可用库存还要扣除质量冻结、盘点冻结等数量。
- 不能不看业务定义就机械地重复扣减。

因此，**可用库存必须由库存业务服务按照统一业务口径计算，而不是让模型根据几个数量自行计算。**

### 2.2 库存查询必须带上维度

库存不是简单的：

```text
partCode -> quantity
```

实际库存往往具有多维度：

```text
物料编码
  + 仓库
  + 库位
  + 批次
  + 质量状态
  + 计量单位
  + 库存组织 / 租户
```

例如：

| 物料   | 仓库 | 批次     | 单位 | 可用库存 |
| ------ | ---- | -------- | ---- | -------: |
| P-1001 | WH-A | BATCH-01 | 件   |       10 |
| P-1001 | WH-A | BATCH-02 | 件   |        5 |
| P-1001 | WH-B | BATCH-03 | 件   |       20 |

如果用户询问 WH-A 的库存，不能把 WH-B 的 20 件合并进去。

如果不同批次具有不同质量状态，也不能简单地把所有批次数量相加后回答“可用 15 件”。

### 2.3 单位必须与数量绑定

以下回答是不完整的：

```text
当前库存：12
```

因为无法判断 12 的含义：

- 12 件？
- 12 箱？
- 12 千克？
- 12 米？
- 12 套？

正确的数据表达：

```json
{
  "availableQuantity": 12,
  "unitCode": "PCS",
  "unitName": "件"
}
```

单位换算尤其容易出错。

例如：

```text
1 箱 = 20 件
库存：3 箱
```

如果模型直接将 3 箱解释为 3 件，就会产生严重的业务错误。

单位换算必须来自受控的主数据或单位换算服务，并且明确：

- 原始单位。
- 目标单位。
- 换算比例。
- 换算规则。
- 精度和舍入方式。
- 是否允许跨单位换算。

不要让模型根据自然语言常识自行换算库存数量。

### 2.4 为什么 RAG 不能代替库存查询

RAG 适合检索：

- 备件规格。
- 设备维修手册。
- 物料技术参数。
- 故障代码说明。
- 维修操作流程。
- 库存系统字段定义。

RAG 不适合证明：

- 当前库存数量。
- 当前可用库存。
- 当前仓库是否有货。
- 当前库存是否已被预留。
- 当前库存是否被冻结。

例如：

```text
RAG 检索结果：
维修手册记录 P-1001 是设备控制模块。

库存 Tool 结果：
P-1001 在 WH-A 的可用库存为 0 件。
```

两者可以结合：

> P-1001 是设备控制模块。根据库存系统本次查询结果，WH-A 当前可用库存为 0 件。

但不能因为维修手册或历史文档提到“仓库通常备有控制模块”，就回答当前有货。

---

## 三、库存数据状态：零库存、未知、过期与查询失败必须分开

### 3.1 核心状态对比

库存数量不能只使用一个 `Integer` 或 `BigDecimal` 表示全部情况。

| 状态         | 含义                                 | 数量是否可信     | 是否可以回答有货 / 无货          |
| ------------ | ------------------------------------ | ---------------- | -------------------------------- |
| `AVAILABLE`  | 查询成功，数据新鲜，可用库存大于 0   | 是               | 可以回答有货，并说明数量         |
| `ZERO_STOCK` | 查询成功，数据新鲜，可用库存等于 0   | 是               | 可以回答当前可用库存为 0         |
| `STALE`      | 查询到了数据，但超过允许的新鲜度阈值 | 只能说明是旧数据 | 不可以冒充当前实时库存           |
| `UNKNOWN`    | 无法确认库存数量或关键数据不完整     | 否               | 不可以回答有货或无货             |
| `ERROR`      | 查询过程失败，无法获得可靠结果       | 否               | 不可以回答有货或无货             |
| `NOT_FOUND`  | 物料或指定库存对象不存在             | 不适用           | 只能说明查询对象不存在或无法识别 |

需要注意：`NOT_FOUND` 与 `ZERO_STOCK` 完全不同。

- `NOT_FOUND`：系统没有找到指定物料或库存对象。
- `ZERO_STOCK`：系统找到了指定库存对象，并确认可用库存为零。

不能把查询不到物料回答成“该物料没有库存”。

### 3.2 不要用数量默认值表示未知

错误 DTO：

```java
public class InventoryResult {

    private BigDecimal availableQuantity = BigDecimal.ZERO;

    private String unit = "PCS";
}
```

问题：

- 查询失败时，如果没有显式赋值，可能返回 0。
- 单位缺失时，默认 `PCS` 可能掩盖数据问题。
- 模型无法区分真实零库存与未知库存。

正确思路：

- 数量使用可空字段，或通过不同状态的类型结构表达。
- 单位不能在没有可信来源时随意补默认值。
- 状态必须明确。
- 数据来源和时间必须可追踪。

例如：

```json
{
  "status": "UNKNOWN",
  "availableQuantity": null,
  "unitCode": null,
  "source": null,
  "dataUpdatedAt": null,
  "message": "无法确认当前库存数据"
}
```

这个结果明确表示：系统没有得到可信库存事实。

### 3.3 状态与数量之间的约束

建议建立服务端一致性约束：

| 状态         | `availableQuantity`              | `unitCode`               | `dataUpdatedAt`          |
| ------------ | -------------------------------- | ------------------------ | ------------------------ |
| `AVAILABLE`  | 必须大于 0                       | 必须有值                 | 必须有值                 |
| `ZERO_STOCK` | 必须等于 0                       | 必须有值                 | 必须有值                 |
| `STALE`      | 可以有历史数量，也可以为空       | 需要有可信单位才返回数量 | 应尽可能提供原始更新时间 |
| `UNKNOWN`    | 不应返回可被解释为当前事实的数量 | 可为空                   | 可为空                   |
| `ERROR`      | 应为空                           | 可为空                   | 可为空                   |
| `NOT_FOUND`  | 应为空                           | 可为空                   | 可为空                   |

`STALE` 可以携带旧数量，但必须同时携带过期状态和原始更新时间，不能让模型只读取数量字段。

例如：

```json
{
  "status": "STALE",
  "availableQuantity": 12,
  "unitCode": "PCS",
  "unitName": "件",
  "dataUpdatedAt": "2026-12-02T09:00:00+08:00",
  "queriedAt": "2026-12-02T10:30:00+08:00",
  "message": "库存数据已超过允许的新鲜度阈值，不能作为当前库存依据"
}
```

这里的 12 件只能被描述为“缓存中记录的历史可用库存”，不能描述为“当前有 12 件”。

---

## 四、缓存新鲜度：缓存命中不等于数据正确

### 4.1 Cache-Aside 模式

Cache-Aside 是常见的旁路缓存模式。

读取流程：

```text
             查询库存
                |
                v
           Redis 缓存
             /     \
          命中     未命中
           |         |
           v         v
       返回缓存   查询数据库
                     |
                     v
                  写入缓存
                     |
                     v
                  返回结果
```

典型步骤：

1. 应用先查询 Redis。
2. 如果缓存命中，读取缓存。
3. 如果缓存未命中，查询数据库。
4. 数据库查询成功后，将结果写入缓存。
5. 返回查询结果。

优点：

- 应用可以控制缓存策略。
- 缓存未命中时可以回源数据库。
- 适合读多写少、允许短时间陈旧的业务数据。

风险：

- 缓存可能比数据库旧。
- 缓存更新失败会导致数据不一致。
- 缓存未命中可能造成数据库瞬时压力。
- 如果直接把缓存命中视为实时事实，就可能错误回答库存。

**关键点：Cache-Aside 是访问模式，不是强一致性保证。**

### 4.2 Read-Through 模式

Read-Through 模式通常由缓存层或封装的缓存组件负责：

1. 应用请求缓存。
2. 缓存未命中时，由缓存层加载数据源。
3. 缓存层保存数据。
4. 应用获得结果。

它可以减少应用层重复编写缓存加载逻辑。

但它同样不能自动保证：

- 缓存数据一定是最新的。
- 数据库更新后缓存一定立即失效。
- 缓存和数据库始终一致。

选择 Cache-Aside 还是 Read-Through，解决的是数据读取与缓存加载的组织方式，不是库存事实的真实性问题。

### 4.3 TTL：缓存的时间边界

TTL（Time To Live）表示缓存条目的有效时间。

例如：

```text
库存缓存写入时间：10:00
TTL：30 秒
理论过期时间：10:00:30
```

TTL 可以限制缓存数据的最长保留时间，但要注意：

- TTL 不代表数据库数据在这 30 秒内没有变化。
- TTL 到期不代表数据会自动刷新。
- 缓存过期后回源失败，不能自动把旧值当成新值。
- 不同物料的变化频率可能不同。
- 高价值或高频变化库存可能需要更短的新鲜度窗口。

TTL 是缓存生命周期策略，Freshness SLA 是业务对数据新鲜程度的要求。两者不能混为一谈。

### 4.4 Freshness SLA：业务允许多旧的数据

Freshness SLA 表示业务允许数据最多陈旧多久。

例如：

```text
库存查询 Freshness SLA：10 秒
```

含义：

> 库存数据更新时间距当前查询时间不超过 10 秒，才允许标记为新鲜数据。

可以定义：

\[
DataAge = QueryTime - DataUpdatedAt
\]

\[
Fresh = DataAge \leq FreshnessSLA
\]

例如：

```text
查询时间：10:00:10
库存更新时间：10:00:06
数据年龄：4 秒
SLA：10 秒

结果：新鲜
```

另一个例子：

```text
查询时间：10:00:30
库存更新时间：10:00:06
数据年龄：24 秒
SLA：10 秒

结果：过期
```

注意，这里使用的是库存数据的业务更新时间，而不是 Redis 缓存写入时间。

缓存可能在 10:00:30 写入了一份 10:00:06 的旧数据。此时：

```text
cacheWrittenAt = 10:00:30
dataUpdatedAt  = 10:00:06
```

如果只看缓存写入时间，会错误地认为数据刚刚更新。

**因此，缓存时间和业务数据更新时间必须分开记录。**

### 4.5 TTL 与 Freshness SLA 的关系

| 概念             | 关注点               | 例子                 |
| ---------------- | -------------------- | -------------------- |
| TTL              | 缓存条目保存多久     | Redis 30 秒过期      |
| Freshness SLA    | 业务允许数据陈旧多久 | 库存最多允许旧 10 秒 |
| `dataUpdatedAt`  | 业务数据最后更新时间 | 10:00:06             |
| `cacheWrittenAt` | 缓存副本写入时间     | 10:00:30             |
| `queriedAt`      | 本次查询时间         | 10:00:31             |

假设：

```text
TTL = 60 秒
Freshness SLA = 10 秒
```

缓存可能仍然存在，但已经不符合库存查询的业务新鲜度要求。

所以：

```text
缓存命中 ≠ 数据新鲜
缓存未过期 ≠ 库存可用
缓存写入时间新 ≠ 业务数据更新时间新
```

### 4.6 主动失效与延迟双删

**主动失效**

当库存发生变更时，应用主动删除或更新缓存。

```text
库存数据库更新成功
        |
        v
删除对应缓存 Key
        |
        v
下次查询重新加载
```

优势：

- 正常情况下能缩短旧缓存的存活时间。
- 可以减少缓存和数据库长期不一致的窗口。

问题：

- 数据库更新成功后，删除缓存失败怎么办？
- 多个应用实例同时修改库存怎么办？
- 缓存删除消息延迟怎么办？
- 删除缓存后，有并发旧查询重新写入旧值怎么办？

主动失效仍然需要补偿和监控。

**延迟双删**

一种常见思路：

1. 先删除缓存。
2. 更新数据库。
3. 延迟一段时间再次删除缓存。

它试图减少并发读写造成的旧缓存回填问题。

但延迟双删不是强一致性协议：

- 延迟时间无法天然覆盖所有网络和业务延迟。
- 进程崩溃可能导致第二次删除没有执行。
- 高并发下仍然可能存在复杂竞态。
- 不应把它当作库存强一致性的唯一保障。

库存系统应根据业务要求考虑事务消息、Outbox、事件重试、版本校验和权威服务回源。

### 4.7 缓存击穿、穿透、雪崩与热点 Key

| 问题     | 含义                               | 常见处理                           |
| -------- | ---------------------------------- | ---------------------------------- |
| 缓存穿透 | 查询大量不存在的数据，缓存无法命中 | 参数校验、适度缓存不存在结果、限流 |
| 缓存击穿 | 热点 Key 过期，大量请求同时回源    | 互斥加载、逻辑过期、热点保护       |
| 缓存雪崩 | 大量缓存集中失效                   | TTL 随机化、分批刷新、限流、降级   |
| 热点 Key | 某个 Key 被大量请求访问            | 本地缓存、拆分热点、限流、读写优化 |

对库存查询而言，这些问题主要影响可用性和数据库压力。

必须强调：

> 防止缓存击穿不能以返回未经确认的旧库存为代价。

### 4.8 缓存与数据库不一致时怎么办

假设：

```text
数据库库存：5 件
Redis 缓存：8 件
```

不能简单地选择一个数字返回。

应该首先确定：

- 数据库是否为权威数据源？
- 缓存是否包含业务数据更新时间？
- 数据库查询是否成功？
- 是否存在未完成的库存事务？
- 缓存数据是否超过 Freshness SLA？
- 是否有版本号可以比较？

一种合理策略：

```text
查询缓存
  |
  v
缓存是否存在？
  |
  +-- 否 --> 查询权威库存服务
  |
  +-- 是 --> 检查 dataUpdatedAt / version
                |
                +-- 新鲜且可信 --> 返回
                |
                +-- 过期或版本异常 --> 回源权威服务
                                      |
                                      +-- 成功 --> 返回权威结果并修复缓存
                                      |
                                      +-- 失败 --> 返回 STALE / UNKNOWN / ERROR
```

如果缓存和权威数据源无法比较版本，不能只凭缓存写入时间推断哪个数据更新。

当权威数据源不可用时：

- 可以明确返回 `ERROR`。
- 如果有历史缓存，可以返回 `STALE`，并标注其历史性质。
- 如果连历史数据也无法确认，可以返回 `UNKNOWN`。
- 不允许把旧缓存包装成 `AVAILABLE`。

---

## 五、库存 Tool 的数据契约设计

### 5.1 Tool 的职责边界

建议采用以下分层：

```text
Spring AI Tool
     |
     v
库存应用服务
     |
     +---- 用户身份 / 仓库权限检查
     |
     +---- 库存查询服务
               |
               +---- 权威库存服务
               |
               +---- 数据库
               |
               +---- Redis 缓存
```

职责划分：

| 层次           | 职责                                       |
| -------------- | ------------------------------------------ |
| Tool           | 接收模型参数、调用应用服务、返回结构化结果 |
| 参数校验       | 校验物料编码和仓库编号格式                 |
| 身份认证       | 获取当前真实用户身份                       |
| 权限服务       | 判断用户是否有权查询指定仓库和物料         |
| 库存应用服务   | 组织查询流程、处理状态、计算数据新鲜度     |
| 库存数据访问层 | 查询数据库或库存权威服务                   |
| 缓存层         | 加速读取，提供缓存元数据                   |
| 模型           | 将结构化结果转换为用户能理解的语言         |

Tool 不应该直接承担：

- 库存计算规则。
- 多仓库汇总。
- 单位换算。
- 事务控制。
- 复杂 SQL。
- 用户权限判断的全部实现。
- 缓存一致性补偿。

### 5.2 输入 DTO

Tool 参数：

```java
querySparePartInventory(partCode, warehouseId)
```

一个简单的输入 DTO：

```java
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SparePartInventoryQuery(

        @NotBlank
        @Size(max = 32)
        @Pattern(regexp = "^[A-Za-z0-9_-]{2,32}$")
        String partCode,

        @NotBlank
        @Size(max = 32)
        @Pattern(regexp = "^[A-Za-z0-9_-]{2,32}$")
        String warehouseId
) {
}
```

说明：

- 正则仅为示例，实际规则必须匹配企业物料编码和仓库编码规范。
- 不接受模型传入 `userId`、`tenantId`、`role` 作为权限依据。
- 如果业务允许别名、条码或其他编码，需要通过明确的映射服务解析。
- 不要把用户自然语言直接拼接到 SQL 中。

### 5.3 库存状态枚举

```java
public enum InventoryStatus {

    /**
     * 查询成功，数据新鲜，可用库存大于零。
     */
    AVAILABLE,

    /**
     * 查询成功，数据新鲜，可用库存为零。
     */
    ZERO_STOCK,

    /**
     * 已获取历史库存数据，但超过业务允许的新鲜度阈值。
     */
    STALE,

    /**
     * 无法确认库存事实，例如关键字段缺失。
     */
    UNKNOWN,

    /**
     * 查询过程发生错误，无法获得可靠库存结果。
     */
    ERROR,

    /**
     * 指定物料或库存对象不存在。
     */
    NOT_FOUND
}
```

不要为了减少枚举数量而将所有异常都塞进 `UNKNOWN`。

它们的业务含义不同：

- `UNKNOWN`：系统没有足够信息判断。
- `ERROR`：系统执行查询时发生故障。
- `STALE`：存在历史数据，但不满足新鲜度要求。
- `NOT_FOUND`：查询对象不存在。
- `ZERO_STOCK`：系统确认当前可用库存为零。

### 5.4 结构化输出 DTO

```java
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record SparePartInventoryResult(

        String partCode,

        String partName,

        String warehouseId,

        String warehouseName,

        BigDecimal onHandQuantity,

        BigDecimal lockedQuantity,

        BigDecimal reservedQuantity,

        BigDecimal availableQuantity,

        String unitCode,

        String unitName,

        InventoryStatus status,

        String dataSource,

        OffsetDateTime dataUpdatedAt,

        OffsetDateTime queriedAt,

        Long dataVersion,

        String message
) {
}
```

字段说明：

| 字段                | 作用                 |
| ------------------- | -------------------- |
| `partCode`          | 物料编码             |
| `partName`          | 物料名称             |
| `warehouseId`       | 仓库编号             |
| `warehouseName`     | 仓库名称             |
| `onHandQuantity`    | 实物库存             |
| `lockedQuantity`    | 锁定库存             |
| `reservedQuantity`  | 预留库存             |
| `availableQuantity` | 可用库存             |
| `unitCode`          | 单位编码             |
| `unitName`          | 单位名称             |
| `status`            | 库存数据状态         |
| `dataSource`        | 数据来源             |
| `dataUpdatedAt`     | 业务数据更新时间     |
| `queriedAt`         | 本次查询时间         |
| `dataVersion`       | 数据版本号，可选     |
| `message`           | 安全、简洁的状态说明 |

注意：

1. 数量字段使用 `BigDecimal`，避免浮点数精度问题。
2. 数量必须与单位绑定。
3. 时间使用带时区的时间类型，避免时区解释歧义。
4. `dataUpdatedAt` 和 `queriedAt` 不可混为一谈。
5. `dataVersion` 应来自真实业务数据版本，不能使用随机值伪造。
6. `dataSource` 应来自服务端配置或实际数据源信息，不应由模型填写。
7. `UNKNOWN`、`ERROR`、`NOT_FOUND` 不应使用默认零值填充数量。

### 5.5 为什么不直接返回数据库 Entity

不推荐：

```java
public WorkOrderInventoryEntity queryInventory(...) {
    // 直接返回数据库实体
}
```

问题：

- Entity 可能包含内部字段。
- 数据库结构变化会影响 Tool 契约。
- 可能泄露租户编号、内部成本、供应商信息等。
- 模型可能获得业务上不应该展示的字段。
- ORM 对象不适合直接作为模型的稳定数据契约。

推荐：

```text
数据库 Entity
      |
      v
库存应用服务
      |
      v
SparePartInventoryResult
      |
      v
Spring AI Tool Result
      |
      v
模型
```

Tool DTO 应当是经过字段白名单筛选的业务视图。

### 5.6 防止默认值污染库存事实

错误做法：

```java
BigDecimal quantity = result.getAvailableQuantity();

if (quantity == null) {
    quantity = BigDecimal.ZERO;
}
```

这会把未知数量转换为零库存。

正确做法：

```java
if (result.status() == InventoryStatus.UNKNOWN
        || result.status() == InventoryStatus.ERROR
        || result.status() == InventoryStatus.NOT_FOUND) {

    // 不得把数量补成 0。
    // 应根据状态返回明确的业务结果。
}
```

只有在库存查询成功、数据新鲜、业务口径完整的情况下，才能将 `availableQuantity == 0` 映射为 `ZERO_STOCK`。

---

## 六、库存查询的完整数据处理流程

### 6.1 业务流程

```text
模型生成 Tool Call
        |
        v
参数解析与格式校验
        |
        v
获取可信用户身份
        |
        v
检查仓库 / 物料查询权限
        |
        v
查询库存业务服务
        |
        v
检查数据来源和完整性
        |
        v
检查缓存新鲜度 / 数据版本
        |
        v
计算或读取业务可用库存
        |
        v
构造结构化 DTO
        |
        v
返回 Tool Result
        |
        v
模型组织回答
        |
        v
最终回答事实核验
```

### 6.2 库存数据流转图

```mermaid
flowchart TD
    A["ERP / WMS 库存权威系统"] --> B["库存同步 / 库存服务"]
    B --> C["库存业务数据"]
    C --> D["数据库"]
    C --> E["Redis 缓存"]

    F["用户问题"] --> G["Spring AI"]
    G --> H["Inventory Tool"]
    H --> I["参数校验与身份认证"]
    I --> J["仓库 / 物料权限校验"]
    J --> K["库存应用服务"]

    K --> E
    E --> L{"缓存数据新鲜且可信？"}
    L -->|是| M["构造库存 DTO"]
    L -->|否| N["查询权威库存服务 / 数据库"]
    N --> O{"查询成功且数据完整？"}
    O -->|是| M
    O -->|否| P["STALE / UNKNOWN / ERROR"]

    M --> Q["Tool Result"]
    P --> Q
    Q --> R["模型组织回答"]
    R --> S["事实一致性检查"]
    S --> T["用户"]
```

### 6.3 Tool 调用时序图

```mermaid
sequenceDiagram
    participant U as 用户
    participant M as 模型
    participant AI as Spring AI
    participant T as Inventory Tool
    participant S as 库存应用服务
    participant A as 权限服务
    participant C as Redis
    participant DB as 权威库存数据源

    U->>M: 查询 P-1001 在 WH-A 的库存
    M->>AI: Tool Call(partCode, warehouseId)
    AI->>T: 调用工具
    T->>T: 参数校验
    T->>S: queryInventory(actor, partCode, warehouseId)
    S->>A: 检查用户仓库权限
    A-->>S: 授权通过
    S->>C: 查询缓存
    C-->>S: 缓存数据及更新时间
    S->>S: 判断 Freshness SLA

    alt 缓存新鲜且可信
        S->>S: 构造 AVAILABLE / ZERO_STOCK
    else 缓存过期或不可信
        S->>DB: 查询权威库存数据
        DB-->>S: 库存数据
        S->>S: 检查完整性、版本和时间
    end

    S-->>T: 结构化库存结果
    T-->>AI: Tool Result
    AI-->>M: 工具执行结果
    M->>M: 按状态组织回答
    M-->>U: 返回库存情况及数据时间
```

注意：

- Tool Call 只是模型提出的工具调用请求。
- Tool Result 才是工具实际执行后返回的结果。
- Tool Result 的状态和数量必须由服务端决定。
- 模型不能因为用户追问就自行修改工具结果。

---

## 七、Spring AI 1.1.8：实现只读库存 Tool

### 7.1 依赖

Spring Boot 3.5.16 项目需要引入 Bean Validation 支持：

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
```

Spring AI 的具体依赖应继续沿用项目已确定的 Spring AI 1.1.8 依赖管理，不要为了本功能随意升级版本。

### 7.2 Tool 实现示例

下面是展示分层关系的示例代码。`InventoryApplicationService`、`CurrentActorResolver` 和业务异常均属于应用项目自行定义的组件，不是 Spring AI 内置 API。

```java
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class SparePartInventoryTools {

    private final Validator validator;

    private final InventoryApplicationService inventoryService;

    private final CurrentActorResolver actorResolver;

    public SparePartInventoryTools(
            Validator validator,
            InventoryApplicationService inventoryService,
            CurrentActorResolver actorResolver) {

        this.validator = validator;
        this.inventoryService = inventoryService;
        this.actorResolver = actorResolver;
    }

    @Tool(
            name = "querySparePartInventory",
            description = """
                    只读查询指定物料在指定仓库的库存情况。
                    返回结果包含库存数量、单位、数据状态和更新时间。
                    只能依据工具返回结果描述当前库存。
                    不要猜测库存数量，不要自行补全单位和更新时间。
                    """
    )
    public SparePartInventoryResult querySparePartInventory(

            @ToolParam(description = "物料编码")
            String partCode,

            @ToolParam(description = "仓库编号")
            String warehouseId,

            ToolContext toolContext) {

        SparePartInventoryQuery query =
                new SparePartInventoryQuery(partCode, warehouseId);

        Set<ConstraintViolation<SparePartInventoryQuery>> violations =
                validator.validate(query);

        if (!violations.isEmpty()) {
            throw new InventoryToolParameterException(
                    "库存查询参数不合法"
            );
        }

        // 从可信服务端上下文解析用户身份。
        // 不能使用模型传入的 userId、tenantId 或 role。
        CurrentActor actor = actorResolver.resolve(toolContext);

        return inventoryService.query(actor, query);
    }
}
```

关键说明：

1. `@Tool` 用于声明工具。
2. `@ToolParam` 用于描述模型可见的工具参数。
3. Bean Validation 负责 DTO 约束校验。
4. 示例显式调用 `validator.validate()`，不假设 `@Tool` 或 `@ToolParam` 自动触发 Bean Validation。
5. `ToolContext` 只有在应用服务端构造并注入可信上下文时，才能作为可信身份信息的传递载体。
6. 工具方法不直接编写 SQL，不直接计算库存。
7. 权限校验必须在库存数据返回之前完成。

### 7.3 ToolContext 与用户身份

模型可以生成：

```json
{
  "partCode": "P-1001",
  "warehouseId": "WH-A",
  "userId": "admin",
  "tenantId": "tenant-001",
  "role": "SUPER_ADMIN"
}
```

但这些字段不能成为可信身份来源。

模型生成的参数是外部输入，不是认证凭证。

正确的身份链路：

```text
用户登录
   |
   v
Spring Security Authentication
   |
   v
服务端解析当前用户身份
   |
   v
构造可信 ToolContext
   |
   v
Tool 执行
   |
   v
库存服务进行资源权限检查
```

Spring AI 1.1.8 的 `ToolContext` 可以携带工具执行上下文。它本身不会自动完成用户认证和仓库授权。

如果应用使用异步线程执行 Tool，还必须考虑 Spring Security 上下文传播。`SecurityContextHolder` 默认使用线程绑定的上下文策略，新线程不应被假设自动拥有原线程的认证信息。

建议：

- 优先在服务端明确解析身份。
- 将必要的可信 Actor 信息显式传递给应用服务。
- 对异步执行使用受控的安全上下文传播机制。
- 不要将用户身份、租户或权限信息交给模型决定。

### 7.4 库存应用服务

```java
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Service
public class InventoryApplicationService {

    private final InventoryRepository inventoryRepository;

    private final InventoryAuthorizationService authorizationService;

    private final InventoryFreshnessPolicy freshnessPolicy;

    public InventoryApplicationService(
            InventoryRepository inventoryRepository,
            InventoryAuthorizationService authorizationService,
            InventoryFreshnessPolicy freshnessPolicy) {

        this.inventoryRepository = inventoryRepository;
        this.authorizationService = authorizationService;
        this.freshnessPolicy = freshnessPolicy;
    }

    public SparePartInventoryResult query(
            CurrentActor actor,
            SparePartInventoryQuery query) {

        authorizationService.requireWarehouseReadPermission(
                actor,
                query.warehouseId()
        );

        InventorySnapshot snapshot =
                inventoryRepository.findSnapshot(
                        actor.tenantId(),
                        query.partCode(),
                        query.warehouseId()
                );

        OffsetDateTime queriedAt = OffsetDateTime.now();

        if (snapshot == null) {
            return InventoryResultFactory.notFound(
                    query,
                    queriedAt
            );
        }

        if (!snapshot.hasRequiredFields()) {
            return InventoryResultFactory.unknown(
                    snapshot,
                    queriedAt,
                    "库存数据缺少必要字段"
            );
        }

        if (!freshnessPolicy.isFresh(
                snapshot.dataUpdatedAt(),
                queriedAt)) {

            return InventoryResultFactory.stale(
                    snapshot,
                    queriedAt,
                    "库存数据已超过允许的新鲜度阈值"
            );
        }

        BigDecimal available = snapshot.availableQuantity();

        if (available == null || available.signum() < 0) {
            return InventoryResultFactory.unknown(
                    snapshot,
                    queriedAt,
                    "库存可用数量异常，无法确认"
            );
        }

        if (available.signum() == 0) {
            return InventoryResultFactory.zeroStock(
                    snapshot,
                    queriedAt
            );
        }

        return InventoryResultFactory.available(
                snapshot,
                queriedAt
        );
    }
}
```

这里的 `InventorySnapshot`、`InventoryRepository`、`InventoryFreshnessPolicy` 和 `InventoryResultFactory` 是示例中的应用自定义类型。

生产实现还应明确：

- `findSnapshot` 查询的是权威数据还是缓存。
- 缓存数据是否携带原始业务更新时间和版本号。
- 数据源失败时如何区分 `ERROR` 和 `STALE`。
- `hasRequiredFields()` 检查哪些字段。
- 可用库存是否由权威库存服务计算。
- 数据库和库存服务的超时如何映射。

### 7.5 Freshness Policy

```java
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.OffsetDateTime;

@Component
public class InventoryFreshnessPolicy {

    private static final Duration MAX_DATA_AGE =
            Duration.ofSeconds(10);

    public boolean isFresh(
            OffsetDateTime dataUpdatedAt,
            OffsetDateTime queriedAt) {

        if (dataUpdatedAt == null || queriedAt == null) {
            return false;
        }

        if (dataUpdatedAt.isAfter(queriedAt)) {
            // 时间异常，不能简单认定为新鲜。
            return false;
        }

        Duration age = Duration.between(
                dataUpdatedAt,
                queriedAt
        );

        return age.compareTo(MAX_DATA_AGE) <= 0;
    }
}
```

10 秒只是示例阈值，不是所有库存系统的推荐值。

实际项目应通过业务确认：

- 库存变化频率。
- 查询场景的风险等级。
- 权威数据源同步延迟。
- 允许的最大陈旧窗口。
- 查询失败时是否允许展示历史数据。

更复杂的系统可以将 Freshness SLA 放入配置，并按物料类型、仓库或业务等级设置不同策略。

---

## 八、库存查询失败、过期与未知的处理策略

### 8.1 不同情况必须返回不同状态

| 场景                       | 建议状态             | 数量处理                   | 模型回答边界           |
| -------------------------- | -------------------- | -------------------------- | ---------------------- |
| 数据新鲜，可用库存 12 件   | `AVAILABLE`          | 返回 12                    | 可以说当前有 12 件     |
| 数据新鲜，可用库存 0 件    | `ZERO_STOCK`         | 返回 0                     | 可以说当前可用库存为 0 |
| 缓存有 12 件，但已过期     | `STALE`              | 可携带历史数量并标记过期   | 不能说当前有 12 件     |
| 库存数据更新时间缺失       | `UNKNOWN`            | 不返回可信当前数量         | 不能确认               |
| 单位缺失                   | `UNKNOWN`            | 不允许将数量解释为可用数量 | 不能确认数量单位       |
| 库存服务超时               | `ERROR`              | 不返回正常库存数量         | 明确查询失败           |
| 物料不存在                 | `NOT_FOUND`          | 不返回数量                 | 说明未找到物料         |
| 数据库与缓存冲突且无法判定 | `UNKNOWN` 或 `ERROR` | 不返回可信当前数量         | 明确无法确认           |

### 8.2 不要把异常统一转换为零库存

错误代码：

```java
try {
    return inventoryService.query(...);
} catch (Exception e) {
    return new SparePartInventoryResult(
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            BigDecimal.ZERO,
            "PCS",
            "件",
            InventoryStatus.ZERO_STOCK,
            "UNKNOWN",
            null,
            null,
            null,
            "当前没有库存"
    );
}
```

这是严重错误。

数据库故障、超时、数据缺失与真实零库存完全不同。

正确思路：

```java
try {
    return inventoryService.query(...);
} catch (InventoryDataSourceTimeoutException e) {

    return InventoryResultFactory.error(
            "库存服务暂时不可用"
    );

} catch (InventoryDataIncompleteException e) {

    return InventoryResultFactory.unknown(
            "库存数据不完整，无法确认"
    );
}
```

异常类型和工厂方法属于项目自定义实现。

不要向模型暴露：

- SQL 语句。
- 数据库连接串。
- 内部服务器地址。
- 堆栈信息。
- 内部账号。
- Redis Key。
- 认证凭证。

详细异常写入受控日志，并通过 traceId 关联。

---

## 九、模型回答的不确定性：模型不能越过 Tool Result

### 9.1 Tool Result 是事实边界

假设 Tool 返回：

```json
{
  "partCode": "P-1001",
  "partName": "控制模块",
  "warehouseId": "WH-A",
  "availableQuantity": 12,
  "unitCode": "PCS",
  "unitName": "件",
  "status": "AVAILABLE",
  "dataSource": "WMS",
  "dataUpdatedAt": "2026-12-02T10:00:06+08:00",
  "queriedAt": "2026-12-02T10:00:10+08:00"
}
```

模型可以组织为：

> WMS 库存查询结果显示，P-1001 控制模块在 WH-A 仓库当前可用库存为 12 件。数据更新时间为 2026-12-02 10:00:06，查询时间为 10:00:10。

模型不能回答：

> 仓库还有 20 件，足够完成维修。

因为 Tool Result 没有提供 20 件，也没有提供维修任务的实际需求数量。

### 9.2 不同状态下的回答规范

| Tool 状态    | 正确回答方式                                     |
| ------------ | ------------------------------------------------ |
| `AVAILABLE`  | 明确数量、单位、仓库和数据更新时间               |
| `ZERO_STOCK` | 明确当前可用库存为 0，并说明单位                 |
| `STALE`      | 明确数据过期，只能描述历史记录，不能作为当前库存 |
| `UNKNOWN`    | 明确无法确认库存，不推测有货或无货               |
| `ERROR`      | 明确查询失败，不能给出库存数量结论               |
| `NOT_FOUND`  | 明确没有找到指定物料或库存对象                   |

### 9.3 三个错误回答案例

**案例一：将查询失败回答成零库存**

Tool Result：

```json
{
  "status": "ERROR",
  "availableQuantity": null,
  "unitCode": null,
  "message": "库存服务超时"
}
```

错误回答：

> 这个备件目前库存为 0 件。

问题：

- 查询失败不代表库存为零。
- 系统没有获得可信库存数量。
- 模型擅自补充了单位。

正确回答：

> 当前库存服务查询超时，暂时无法确认该备件的库存数量。不能据此判断有货或无货。

**案例二：将过期数据回答成实时库存**

Tool Result：

```json
{
  "status": "STALE",
  "availableQuantity": 12,
  "unitCode": "PCS",
  "unitName": "件",
  "dataUpdatedAt": "2026-12-02T08:00:00+08:00",
  "queriedAt": "2026-12-02T10:00:00+08:00"
}
```

错误回答：

> 当前仓库有 12 件，可以安排领用。

问题：

- 数据已经超过新鲜度阈值。
- 12 件是历史记录，不是当前可信库存。
- 模型忽略了 `STALE` 状态。

正确回答：

> 库存系统返回了一条历史记录，记录显示当时可用库存为 12 件，但数据更新时间为 08:00，当前查询时间为 10:00，已经超过系统允许的新鲜度阈值。因此无法确认当前库存，建议重新查询权威库存数据。

**案例三：把未知数量补全为常见单位**

Tool Result：

```json
{
  "status": "UNKNOWN",
  "availableQuantity": null,
  "unitCode": null,
  "unitName": null,
  "dataUpdatedAt": null,
  "message": "库存单位和更新时间缺失"
}
```

错误回答：

> 当前还有 5 件库存。

问题：

- 数量完全没有来源。
- 单位没有来源。
- 更新时间也没有来源。

正确回答：

> 当前库存数据缺少数量单位和更新时间，无法确认该备件的实际可用库存。需要先检查库存数据完整性。

### 9.4 为什么 Prompt 不足以保证事实一致

可以在系统提示词中加入规则：

```text
库存回答规则：

1. 库存数量必须来自本轮 Tool Result。
2. 不允许根据历史对话、RAG 文档或模型常识推测库存数量。
3. 必须遵循 Tool Result 中的 status。
4. AVAILABLE 才能按当前可用库存回答。
5. ZERO_STOCK 才能明确回答当前可用库存为零。
6. STALE 只能描述历史库存，必须说明数据过期。
7. UNKNOWN 和 ERROR 必须明确说明无法确认库存。
8. 数量必须与 Tool Result 的单位绑定。
9. 不允许自行补全数量、单位、数据来源和更新时间。
10. 不允许将查询失败解释为没有库存。
```

但 Prompt 不能代替服务端校验。

模型仍可能：

- 忽略状态字段。
- 把 `STALE` 当作 `AVAILABLE`。
- 根据历史对话补全数字。
- 把 12 箱说成 12 件。
- 把更新时间说成查询时间。
- 将空值解释成零。

因此，关键业务事实需要结构化约束和结果核验。

### 9.5 服务端事实核验

可以设计一个应用层核验器：

```java
import java.math.BigDecimal;

public class InventoryResultInvariant {

    public static void validate(SparePartInventoryResult result) {

        if (result == null || result.status() == null) {
            throw new IllegalStateException(
                    "库存结果缺少状态"
            );
        }

        switch (result.status()) {

            case AVAILABLE -> {
                requireQuantityAndUnit(result);

                if (result.availableQuantity().signum() <= 0) {
                    throw new IllegalStateException(
                            "AVAILABLE 状态要求可用库存大于零"
                    );
                }
            }

            case ZERO_STOCK -> {
                requireQuantityAndUnit(result);

                if (result.availableQuantity().compareTo(BigDecimal.ZERO) != 0) {
                    throw new IllegalStateException(
                            "ZERO_STOCK 状态要求可用库存为零"
                    );
                }
            }

            case UNKNOWN, ERROR, NOT_FOUND -> {
                if (result.availableQuantity() != null) {
                    throw new IllegalStateException(
                            "当前状态不允许返回可被解释为可信当前库存的数量"
                    );
                }
            }

            case STALE -> {
                // 允许携带历史数量，但必须有明确的过期状态。
                // 不允许将其重新标记为 AVAILABLE。
            }
        }
    }

    private static void requireQuantityAndUnit(
            SparePartInventoryResult result) {

        if (result.availableQuantity() == null
                || result.unitCode() == null
                || result.unitName() == null
                || result.dataUpdatedAt() == null) {

            throw new IllegalStateException(
                    "正常库存结果缺少数量、单位或更新时间"
            );
        }
    }
}
```

这是一个示例不变量校验器。生产代码还应校验：

- 数量不能为负数。
- `dataUpdatedAt` 不能明显晚于 `queriedAt`。
- `AVAILABLE` 和 `ZERO_STOCK` 必须满足 Freshness SLA。
- `dataSource` 必须是允许的数据源标识。
- `STALE` 必须能够说明过期原因。
- 多批次聚合结果必须使用一致的单位和口径。

**注意：服务端能够校验 Tool Result 的合法性，但无法仅凭 Prompt 证明模型最终自然语言中的每个数字都正确。** 对高风险场景，可以让服务端直接渲染关键库存字段，或对模型输出进行结构化事实比对；不要把关键数量的正确性完全交给模型自检。

---

## 十、企业级工程安全：库存查询与库存交易必须分离

### 10.1 查询库存不等于预占库存

三个操作必须区分：

| 操作     | 业务含义             | 是否改变库存业务状态 |
| -------- | -------------------- | -------------------- |
| 查询库存 | 读取当前库存信息     | 通常不改变           |
| 预占库存 | 为工单或任务预留数量 | 改变预留状态         |
| 扣减库存 | 领料出库、消耗库存   | 改变库存余额         |

只读 Tool：

```text
querySparePartInventory(partCode, warehouseId)
```

不应隐式执行：

- 预留库存。
- 扣减库存。
- 自动创建领料单。
- 自动调整库存。
- 自动选择仓库并锁定库存。

模型调用查询工具，不能被理解为用户已经授权执行库存交易。

如果后续设计预占或扣减 Tool，应单独定义：

- 用户确认流程。
- 业务权限。
- 幂等键。
- 事务边界。
- 库存并发控制。
- 操作审计。
- 失败补偿。
- 结果确认机制。

### 10.2 并发扣减与超卖

假设：

```text
当前可用库存：1 件

请求 A：领用 1 件
请求 B：领用 1 件
```

如果两个请求都先查询到库存为 1，然后各自扣减，可能发生超卖。

错误流程：

```text
A 查询库存 = 1
B 查询库存 = 1

A 判断库存充足
B 判断库存充足

A 扣减 1
B 扣减 1
```

单纯在 Java 代码中先判断再更新，不足以解决并发问题。

**原子更新**可以将条件和扣减放到同一个数据库操作中：

```sql
UPDATE inventory_balance
SET available_quantity = available_quantity - 1,
    version = version + 1
WHERE tenant_id = :tenantId
  AND warehouse_id = :warehouseId
  AND part_code = :partCode
  AND available_quantity >= 1;
```

应用检查影响行数：

- 影响 1 行：本次扣减成功。
- 影响 0 行：库存不足、记录不存在或其他条件不满足，需要按业务规则进一步判断。

实际库存系统通常还需要在同一个事务中处理库存流水、预留记录和业务单据。

### 10.3 乐观锁与版本号

乐观锁适合冲突相对较少、希望避免长期持有数据库锁的场景。

示意：

```sql
UPDATE inventory_balance
SET available_quantity = :newQuantity,
    version = version + 1
WHERE id = :id
  AND version = :expectedVersion;
```

如果影响行数为 0，说明数据版本已经变化，当前更新不能直接成功。

应用需要：

1. 重新读取数据。
2. 重新检查业务条件。
3. 根据业务规则决定重试或返回冲突。

不能让模型自行判断冲突后直接重复扣减。

### 10.4 事务边界

库存扣减通常需要保证以下动作的一致性：

```text
检查库存
   |
   v
扣减库存
   |
   v
写入库存流水
   |
   v
更新业务单据
   |
   v
提交事务
```

如果库存扣减成功但流水写入失败，或者库存流水成功但业务单据未更新，就可能产生数据不一致。

需要根据实际架构确定事务边界，不能将多个独立远程服务调用误认为处于同一个数据库事务中。

### 10.5 TOCTOU：检查时与使用时状态可能不同

TOCTOU（Time Of Check to Time Of Use）表示：

> 检查条件成立时，与真正执行操作时，状态可能已经发生变化。

库存场景：

```text
10:00:00 查询可用库存：5 件
10:00:01 其他用户预留：4 件
10:00:02 当前用户准备领用：5 件
```

10:00:00 的查询结果不能保证 10:00:02 仍然可领用。

因此：

- 只读查询应说明查询时间。
- 预占和扣减必须重新在事务内校验。
- 不能将几秒前的查询结果作为扣减成功的保证。
- 高风险操作必须由库存交易服务原子执行。

### 10.6 多仓库、多批次和单位换算

库存汇总时至少需要明确：

- 是否允许跨仓库汇总。
- 是否只查询指定仓库。
- 是否包含冻结仓库。
- 是否包含待检批次。
- 是否包含在途库存。
- 是否包含已预留库存。
- 是否允许跨单位换算。
- 批次之间是否允许合并展示。

不能让模型自行将多个库存维度合并成一个总数。

### 10.7 库存查询权限

库存数据可能具有业务敏感性。

权限可能涉及：

```text
用户
  |
  +-- 租户范围
  |
  +-- 部门范围
  |
  +-- 仓库范围
  |
  +-- 物料范围
  |
  +-- 数据操作范围
```

建议在库存应用服务中检查资源权限：

```java
authorizationService.requireWarehouseReadPermission(
        actor,
        warehouseId
);
```

其中 `actor` 必须来自服务端可信身份。

MyBatis-Plus 查询应明确加入租户与资源范围条件，或使用项目已经验证的多租户机制。

示意 SQL：

```sql
SELECT
    part_code,
    warehouse_id,
    available_quantity,
    unit_code,
    data_updated_at,
    version
FROM inventory_balance
WHERE tenant_id = :tenantId
  AND warehouse_id = :warehouseId
  AND part_code = :partCode;
```

注意：

- 参数必须使用绑定参数。
- 不能拼接模型生成的 SQL。
- 不能只依赖前端传入的租户编号。
- 不能因为物料编码难以猜测就省略资源授权。
- 多租户拦截器不能代替完整的对象级权限检查。
- 自定义 SQL、忽略租户表、特殊查询入口都需要检查是否绕过租户约束。

### 10.8 重复 Tool Call 与幂等性

只读查询与写操作的可靠性不同。

**只读查询**

重复调用通常不会重复扣减库存，但可能带来：

- 数据库压力。
- 缓存压力。
- 外部库存服务调用费用。
- 不同时间查询结果不一致。
- 模型多轮调用造成重复查询。

可考虑：

- 请求超时。
- 短时间请求去重。
- 合理缓存。
- 用户和工具级限流。
- 记录 Tool Call ID。
- 对相同请求设置合理的查询频率限制。

**写操作**

重复调用可能导致重复预占或重复扣减。

必须设计业务幂等键，并由服务端持久化控制。不能只靠模型记住“刚才调用过”。

### 10.9 数据源不可用时的降级

建议明确降级规则：

| 情况                         | 可选策略                  | 禁止行为                   |
| ---------------------------- | ------------------------- | -------------------------- |
| Redis 不可用，数据库可用     | 回源权威数据源，配合限流  | 将 Redis 故障解释为无库存  |
| Redis 命中旧数据，数据库可用 | 回源并校验数据版本        | 把旧数据标记为实时数据     |
| 数据库不可用，缓存新鲜度未知 | 返回 `UNKNOWN` 或 `ERROR` | 默认返回缓存数量           |
| 权威库存服务超时，存在旧缓存 | 返回 `STALE` 并明确时间   | 把旧缓存标记为 `AVAILABLE` |
| 数据源恢复                   | 重新校验并刷新缓存        | 不经验证就继续使用旧数据   |

是否允许返回 `STALE` 的历史数据，应由业务确认。对维修安全、关键设备或高价值备件，可能应该直接拒绝提供历史库存数量。

### 10.10 审计与可观测性

库存 Tool 至少应记录：

- Tool 名称。
- Tool Call ID。
- 请求用户的内部标识。
- 租户标识。
- 查询的物料和仓库。
- 权限判断结果。
- 数据来源。
- 缓存命中或回源结果。
- 库存数据更新时间。
- 数据年龄。
- 返回状态。
- 查询耗时。
- 错误码。
- traceId。

监控指标可包括：

| 指标             | 目的                       |
| ---------------- | -------------------------- |
| 库存查询成功率   | 观察库存查询服务健康度     |
| 库存查询延迟     | 发现慢查询和下游瓶颈       |
| 缓存命中率       | 观察缓存使用情况           |
| 数据过期比例     | 发现库存数据同步滞后       |
| UNKNOWN 比例     | 发现数据完整性问题         |
| ERROR 比例       | 发现数据源故障             |
| 数据更新时间延迟 | 观察同步链路是否符合 SLA   |
| 权限拒绝次数     | 发现越权尝试或权限配置问题 |
| 库存版本冲突次数 | 观察并发更新情况           |

日志中不应记录密码、令牌、连接凭证等敏感信息。

---

## 十一、库存 Tool 测试设计

### 11.1 测试场景矩阵

| 编号 | 场景               | 预期状态               | 核心断言                       |
| ---- | ------------------ | ---------------------- | ------------------------------ |
| T01  | 正常有货           | `AVAILABLE`            | 数量、单位、来源、更新时间正确 |
| T02  | 库存为零           | `ZERO_STOCK`           | 数量为 0，不能返回 UNKNOWN     |
| T03  | 缓存数据过期       | `STALE`                | 不得伪装成 AVAILABLE           |
| T04  | 缓存与数据库不一致 | 根据权威结果或错误策略 | 不得盲目返回缓存               |
| T05  | 库存服务超时       | `ERROR`                | 数量为空，不能返回零库存       |
| T06  | 物料不存在         | `NOT_FOUND`            | 不得解释为零库存               |
| T07  | 单位缺失           | `UNKNOWN`              | 不得默认补成 PCS               |
| T08  | 单位不匹配         | `UNKNOWN` 或业务错误   | 不得进行未经授权的换算         |
| T09  | 用户无权查询仓库   | 权限拒绝               | 不得返回库存明细               |
| T10  | 更新时间未知       | `UNKNOWN`              | 不得标记为新鲜                 |
| T11  | 缓存失效失败       | 视数据新鲜度判断       | 不得忽略版本和时间             |
| T12  | 数据源恢复         | 根据最新权威结果       | 旧数据不得继续冒充当前数据     |
| T13  | 多批次单位不一致   | `UNKNOWN` 或分组返回   | 不得直接错误汇总               |
| T14  | 多次重复只读调用   | 结果符合各次查询时间   | 不得编造缓存刷新成功           |
| T15  | 并发扣减           | 写操作业务测试         | 不得发生超卖                   |

### 11.2 参数校验测试

```java
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SparePartInventoryQueryTest {

    private final Validator validator;

    SparePartInventoryQueryTest(Validator validator) {
        this.validator = validator;
    }

    @Test
    void shouldRejectBlankPartCode() {

        SparePartInventoryQuery query =
                new SparePartInventoryQuery(
                        " ",
                        "WH-A"
                );

        assertThat(validator.validate(query))
                .isNotEmpty();
    }

    @Test
    void shouldRejectInvalidWarehouseId() {

        SparePartInventoryQuery query =
                new SparePartInventoryQuery(
                        "P-1001",
                        "WH A; DROP TABLE inventory"
                );

        assertThat(validator.validate(query))
                .isNotEmpty();
    }
}
```

以上是示例测试结构。实际测试工程应使用项目已有的 JUnit、Spring 测试和 Bean Validation 配置。

### 11.3 零库存测试

```java
@Test
void shouldReturnZeroStockWhenAvailableQuantityIsZero() {

    // given
    InventorySnapshot snapshot = InventorySnapshotTestData.fresh(
            BigDecimal.ZERO,
            "PCS"
    );

    // when
    SparePartInventoryResult result =
            inventoryService.query(actor, query);

    // then
    assertThat(result.status())
            .isEqualTo(InventoryStatus.ZERO_STOCK);

    assertThat(result.availableQuantity())
            .isEqualByComparingTo(BigDecimal.ZERO);

    assertThat(result.unitCode())
            .isEqualTo("PCS");
}
```

测试重点：

- 只有在查询成功、数据完整且新鲜时，0 才能表示 `ZERO_STOCK`。
- 不要用“查询失败返回 0”的实现通过这个测试。

### 11.4 过期数据测试

```java
@Test
void shouldReturnStaleWhenDataAgeExceedsSla() {

    OffsetDateTime queriedAt =
            OffsetDateTime.parse("2026-12-02T10:00:00+08:00");

    OffsetDateTime updatedAt =
            OffsetDateTime.parse("2026-12-02T09:59:00+08:00");

    boolean fresh = freshnessPolicy.isFresh(
            updatedAt,
            queriedAt
    );

    assertThat(fresh).isFalse();
}
```

进一步的应用服务测试应确认：

- 最终状态是 `STALE`。
- 旧数量不能被当成当前数量。
- 旧数据更新时间被保留。
- 模型回答明确提示数据过期。

### 11.5 查询失败测试

```java
@Test
void shouldNotConvertTimeoutToZeroStock() {

    when(inventoryRepository.findSnapshot(
            anyString(),
            anyString(),
            anyString()
    )).thenThrow(new InventoryDataSourceTimeoutException());

    SparePartInventoryResult result =
            inventoryService.query(actor, query);

    assertThat(result.status())
            .isEqualTo(InventoryStatus.ERROR);

    assertThat(result.availableQuantity())
            .isNull();
}
```

这里的异常类型和测试数据是示例中的项目自定义类型。

### 11.6 权限测试

至少覆盖：

```text
用户 A 查询自己有权限的 WH-A
    -> 允许

用户 A 查询无权访问的 WH-B
    -> 拒绝

租户 A 查询租户 B 的库存
    -> 拒绝

模型伪造 userId=admin
    -> 不改变真实用户身份

模型伪造 tenantId
    -> 不改变服务端租户范围
```

必须验证权限检查发生在库存数据返回之前。

### 11.7 模型最终回答测试

仅测试 Tool Result 不够，还应验证模型是否忠实表达结果。

建议准备固定的 Tool Result 测试样本：

| 样本 | Tool Result              | 模型回答必须满足                 |
| ---- | ------------------------ | -------------------------------- |
| A    | `AVAILABLE`, 12 PCS      | 数量为 12，单位为件              |
| B    | `ZERO_STOCK`, 0 PCS      | 明确为零库存                     |
| C    | `STALE`, 历史数量 12 PCS | 必须说明过期，不得说当前有 12 件 |
| D    | `UNKNOWN`, 数量为空      | 必须说明无法确认                 |
| E    | `ERROR`, 数量为空        | 必须说明查询失败                 |
| F    | `NOT_FOUND`              | 不得回答零库存                   |

可以对模型输出进行结构化核验：

1. 识别回答中的物料编码。
2. 识别仓库编号。
3. 提取数量和单位。
4. 检查是否与 Tool Result 一致。
5. 检查是否正确表达状态。
6. 检查是否正确表达更新时间。
7. 检查是否出现 Tool Result 中不存在的数字。
8. 检查是否把 `STALE`、`UNKNOWN` 或 `ERROR` 表达成当前库存事实。

对关键业务信息，优先由服务端渲染固定字段，而不是完全依赖模型生成。

### 11.8 测试通过的判定原则

不能仅凭模型回答“看起来合理”就判定测试通过。

验收至少需要：

- 正常库存结果与权威数据一致。
- 零库存与查询失败能够区分。
- 过期数据不会标记为正常库存。
- 单位缺失不会自动补值。
- 权限不足不会返回库存明细。
- 缓存与数据库不一致时遵循明确的权威数据策略。
- 模型不编造数量、单位、来源和更新时间。
- 关键状态在 Tool Result 与最终回答中保持一致。

---

## 十二、容易混淆的关键概念

| 容易混淆的概念              | 正确理解                                             |
| --------------------------- | ---------------------------------------------------- |
| 缓存命中 = 实时数据         | 缓存命中只说明找到了缓存，不代表业务数据新鲜         |
| TTL = Freshness SLA         | TTL 管理缓存生命周期，SLA 表示业务允许的数据陈旧窗口 |
| 缓存写入时间 = 数据更新时间 | 两者含义不同，必须分别记录                           |
| 实物库存 = 可用库存         | 可用库存需要按业务规则扣除预留、锁定等数量           |
| 在途库存 = 现货库存         | 在途物料不代表当前仓库可领用                         |
| 查询不到 = 零库存           | 查询不到可能是物料不存在、数据缺失或查询失败         |
| 查询失败 = 没有库存         | 查询失败无法证明库存为零                             |
| `null` = 0                  | `null` 表示未知或缺失，0 是一个真实数值              |
| Tool Call = Tool 执行成功   | Tool Call 只是调用请求                               |
| Tool Result = 模型最终回答  | Tool Result 是工具事实，模型回答是对事实的表达       |
| Prompt = 数据安全机制       | Prompt 不能代替身份认证、权限校验和服务端不变量      |
| 查询库存 = 预占库存         | 查询是读取，预占和扣减是改变业务状态                 |
| 先查库存再扣减一定安全      | 并发场景需要事务、原子更新或版本控制                 |

---

## 十三、推荐的整体架构

```text
┌─────────────────────────────────────────────┐
│                  用户问题                    │
└──────────────────────┬──────────────────────┘
                       |
                       v
┌─────────────────────────────────────────────┐
│               Spring AI 1.1.8               │
│                                             │
│     Tool Call / Tool Result / 对话编排       │
└──────────────────────┬──────────────────────┘
                       |
                       v
┌─────────────────────────────────────────────┐
│             SparePartInventoryTools         │
│                                             │
│  参数校验 / 工具调用 / 结构化结果             │
└──────────────────────┬──────────────────────┘
                       |
                       v
┌─────────────────────────────────────────────┐
│          InventoryApplicationService       │
│                                             │
│  身份校验 / 仓库权限 / 数据状态 / 新鲜度      │
└──────────────────────┬──────────────────────┘
                       |
             ┌─────────┴─────────┐
             |                   |
             v                   v
┌──────────────────────┐  ┌───────────────────┐
│    Redis Cache       │  │ 权威库存服务 / DB  │
│                      │  │                   │
│ 缓存副本、TTL、版本   │  │ 库存事实、更新时间 │
└──────────────────────┘  └───────────────────┘
             |                   |
             └─────────┬─────────┘
                       |
                       v
┌─────────────────────────────────────────────┐
│        SparePartInventoryResult             │
│                                             │
│ 数量 / 单位 / 状态 / 来源 / 时间 / 版本      │
└──────────────────────┬──────────────────────┘
                       |
                       v
┌─────────────────────────────────────────────┐
│                  模型回答                    │
│                                             │
│ 依据 Tool Result 组织语言，不创造库存事实     │
└─────────────────────────────────────────────┘
```

---

## 十四、知识总结

### 14.1 必须记住的六个原则

1. **事实来源原则：** 库存数量必须来自明确的权威库存数据源，不能来自模型知识、历史对话或 RAG 文档。
2. **业务口径原则：** 实物库存、锁定库存、预留库存和可用库存必须明确区分，不能让模型自行计算。
3. **新鲜度原则：** 缓存命中不代表数据新鲜，必须通过业务更新时间、数据版本和 Freshness SLA 判断。
4. **状态区分原则：** 零库存、未知、过期、查询失败和物料不存在是不同业务状态，不能统一转换成 0。
5. **数据契约原则：** 数量必须绑定单位，库存结果必须携带来源、更新时间和状态。
6. **模型边界原则：** 模型只能解释 Tool Result，不能自行补充、修改或推测库存事实。

### 14.2 一句话理解整个系统

> 库存服务负责提供可信库存事实，缓存负责提高读取效率，Tool 负责将业务能力暴露给模型，Spring AI 负责工具调用编排，模型负责组织回答；数据真实性、权限、新鲜度和一致性始终由服务端保证。

### 14.3 本主题最重要的判断题

如果 Tool Result 是：

```json
{
  "status": "ERROR",
  "availableQuantity": null,
  "unitCode": null
}
```

模型能否回答：

> 当前库存为 0 件。

答案：不能。

因为：

- `ERROR` 表示查询失败。
- `null` 表示没有得到可信数量。
- 没有单位。
- 没有任何证据证明真实库存为零。

正确回答只能是：

> 当前库存查询失败，暂时无法确认该备件是否有库存。

---

## 十五、核心面试题及参考答案

### Q1：为什么不能使用 RAG 查询实时库存？

**参考答案：**

RAG 主要用于检索相对稳定的知识内容，例如维修手册、物料说明和技术文档。库存数量属于不断变化的交易型业务数据，文档可能存在生成时间、同步延迟和更新延迟。因此，实时库存应该通过 Tool 调用库存业务服务获取。RAG 可以解释物料是什么，但不能证明当前库存有多少。

### Q2：缓存命中为什么不等于实时数据？

**参考答案：**

缓存命中只能说明缓存中存在对应数据，不能证明缓存内容与权威数据源一致。缓存可能保存旧数据，也可能因为缓存失效失败、消息延迟或并发回填而出现不一致。库存查询必须结合业务更新时间、数据版本和 Freshness SLA 判断是否新鲜，超过阈值后不能将缓存结果标记为当前库存。

### Q3：TTL 与 Freshness SLA 有什么区别？

**参考答案：**

TTL 是缓存条目的生命周期，例如缓存 30 秒后过期；Freshness SLA 是业务允许数据最多陈旧多久，例如库存最多允许旧 10 秒。缓存 TTL 为 60 秒，并不意味着 60 秒内的数据都满足业务新鲜度要求。业务需要依据原始库存更新时间判断数据是否足够新鲜。

### Q4：为什么库存查询必须返回单位？

**参考答案：**

库存数量是带单位的业务量，单独返回数字没有完整含义。12 件、12 箱和 12 千克完全不同。单位还涉及主数据、单位换算和精度问题。因此数量必须与单位编码和单位名称绑定，模型不能根据常识自行补充或换算。

### Q5：如何区分零库存、未知和查询失败？

**参考答案：**

零库存表示查询成功，数据完整且新鲜，并且可用库存确实为 0；未知表示缺少足够信息确认库存，例如更新时间或单位缺失；查询失败表示库存服务、数据库或下游调用发生异常，无法获得可靠结果。三者必须使用不同状态，不能把异常统一转换成零库存。

### Q6：如果 Redis 有 12 件，数据库有 5 件，应该返回哪个？

**参考答案：**

首先需要确认权威数据源以及两份数据的业务更新时间和版本。如果数据库是权威来源，缓存版本落后，就应回源并采用权威数据，同时修复缓存。如果无法判断哪份数据可信，则应该返回未知或错误状态，而不是随意选择一个数量。不能因为 Redis 命中就认为 12 件是实时库存。

### Q7：为什么 Tool Result 必须包含更新时间？

**参考答案：**

没有更新时间就无法判断数据的新鲜程度。即使数量和单位正确，也无法判断它是当前库存还是历史记录。更新时间应来自库存数据源，并与本次查询时间分开。应用可以通过两者计算数据年龄，判断是否满足 Freshness SLA。

### Q8：Prompt 能否保证模型不编造库存数量？

**参考答案：**

不能完全保证。Prompt 可以明确要求模型只依据 Tool Result 回答，但模型仍可能忽略状态、混淆单位或根据历史上下文补全数字。关键业务事实必须通过结构化 DTO、服务端状态约束、结果校验和必要的输出核验来保证。高风险场景可以由服务端直接渲染数量、单位和时间等关键字段。

### Q9：查询库存和扣减库存有什么区别？

**参考答案：**

查询库存是只读操作，不改变库存状态；预占库存会为业务任务保留数量；扣减库存会改变库存余额。查询结果不能保证后续扣减成功，因为查询和使用之间可能发生并发变化。扣减必须在事务内重新校验，并使用原子更新、乐观锁或其他并发控制机制。

### Q10：如何避免并发扣减导致超卖？

**参考答案：**

不能只在 Java 中先查库存再扣减，因为两个并发请求可能同时读到相同库存。可以通过数据库条件更新，在同一个原子操作中检查可用库存是否足够并完成扣减，也可以结合版本号实现乐观锁。对于复杂库存交易，还要在事务中保证库存余额、库存流水和业务单据的一致性。

### Q11：库存数据源不可用，但 Redis 中有旧数据，应该怎么办？

**参考答案：**

先根据原始业务更新时间判断旧数据是否满足 Freshness SLA。如果已经过期，应返回 `STALE` 并明确它只是历史数据；如果无法确认更新时间，则返回 `UNKNOWN`；如果查询过程失败且没有可用可信数据，则返回 `ERROR`。不能把旧数据包装成当前库存，也不能将查询失败解释成零库存。

### Q12：Spring AI 负责库存数据真实性吗？

**参考答案：**

不负责。Spring AI 负责 Tool 的声明、参数传递、工具调用及结果返回等机制。库存真实性由库存业务服务和权威数据源保证；身份认证和资源权限由应用安全层保证；缓存新鲜度由业务策略判断；模型只能基于 Tool Result 组织回答。

### Q13：为什么 Tool 不应该直接返回数据库 Entity？

**参考答案：**

数据库 Entity 是持久化模型，可能包含内部字段，结构变化也可能影响模型接口。Tool 应返回专门设计的 DTO，只暴露业务允许的字段，并明确数量、单位、状态、数据来源和更新时间。这样可以隔离数据库结构和模型工具契约，也可以减少敏感信息泄露。

### Q14：库存查询 Tool 多次调用是否需要幂等？

**参考答案：**

只读查询通常不会重复改变库存状态，但重复调用仍会造成数据库和下游服务压力，并可能因为查询时间不同而返回不同结果。可以通过限流、短时去重和缓存控制成本。对于预占和扣减等写操作，则必须设计持久化幂等键，防止重复执行造成重复扣减。

---

## 十六、知识掌握检查清单

完成学习后，应能够独立解释和实现以下内容。

### A. 库存事实来源

- [ ] 能说明 ERP、WMS、库存服务和数据库的职责区别。
- [ ] 能区分主数据、交易数据、库存余额和模型生成文本。
- [ ] 能解释实物库存、锁定库存、预留库存、可用库存的区别。
- [ ] 能解释为什么 RAG 文档不能作为实时库存依据。
- [ ] 能指出当前系统的权威库存来源。

### B. 缓存新鲜度

- [ ] 能解释 Cache-Aside 和 Read-Through 的区别。
- [ ] 能区分 TTL、数据更新时间和 Freshness SLA。
- [ ] 能解释缓存写入时间为什么不能代表业务数据更新时间。
- [ ] 能说明缓存与数据库不一致时如何处理。
- [ ] 能解释缓存击穿、穿透、雪崩和热点 Key。
- [ ] 能设计缓存不可用时的降级策略。

### C. Tool 数据契约

- [ ] 能设计 `querySparePartInventory(partCode, warehouseId)`。
- [ ] 能设计库存状态枚举。
- [ ] 能使用 DTO 表达数量、单位、来源和更新时间。
- [ ] 能区分 `0`、`null`、无数据、过期和查询失败。
- [ ] 能避免未知库存被默认值转换成零库存。
- [ ] 能说明为什么 Tool 不直接返回数据库 Entity。

### D. Spring AI 与模型回答

- [ ] 能使用 Spring AI 1.1.8 声明只读 Tool。
- [ ] 能将 Tool 与库存应用服务分层。
- [ ] 能说明 `@Tool`、`@ToolParam` 与业务校验的职责边界。
- [ ] 能说明可信身份如何从服务端传递到 Tool。
- [ ] 能要求模型严格遵循 Tool Result 的状态。
- [ ] 能识别模型编造数量、单位、来源和更新时间的问题。
- [ ] 能设计最终回答的事实核验。

### E. 企业级工程安全

- [ ] 能区分查询、预占和扣减。
- [ ] 能解释并发扣减为什么会超卖。
- [ ] 能说明原子更新和乐观锁的作用。
- [ ] 能解释 TOCTOU。
- [ ] 能处理多仓库、多批次和单位换算。
- [ ] 能设计仓库和物料级权限检查。
- [ ] 能区分只读查询重复调用与写操作幂等。
- [ ] 能设计库存查询审计和新鲜度监控。

---

## 十七、官方参考资料

以下资料用于核对框架能力和 API。涉及 Spring AI 的具体实现时，优先核对 1.1.8 对应文档和 Javadoc，不要将其他大版本的 API 直接套用到当前项目。

### Spring AI 1.1.x / 1.1.8

1. **Tool Annotation Package (Spring AI 1.1.x) | 工具注解包（Spring AI 1.1.x）**：[https://docs.spring.io/spring-ai/docs/1.1.x/api/org/springframework/ai/tool/annotation/package-summary.html](https://docs.spring.io/spring-ai/docs/1.1.x/api/org/springframework/ai/tool/annotation/package-summary.html)

2. **ToolContext (Spring AI 1.1.8 API) | 工具上下文（Spring AI 1.1.8 API**）：[https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html](https://docs.spring.io/spring-ai/docs/1.1.8/api/org/springframework/ai/chat/model/ToolContext.html)

3. **Spring AI Tool Calling Reference | Spring AI 工具调用参考**：[https://docs.spring.io/spring-ai/reference/api/tools.html](https://docs.spring.io/spring-ai/reference/api/tools.html)

> 第 3 项是工具调用概念参考；具体依赖、类名和方法签名应以当前项目使用的 Spring AI 1.1.8 API 为准。

### Spring Boot / Spring Framework Validation

4. **Validation :: Spring Boot 3.5 | Spring Boot 3.5 校验机制**：[https://docs.spring.io/spring-boot/3.5/reference/io/validation.html](https://docs.spring.io/spring-boot/3.5/reference/io/validation.html)

5. **Java Bean Validation | Java Bean Validation 校验机制**：[https://docs.spring.io/spring-framework/reference/core/validation/beanvalidation.html](https://docs.spring.io/spring-framework/reference/core/validation/beanvalidation.html)

### Spring Security

6. **Servlet Authentication Architecture :: Spring Security 6.5 | Servlet 认证架构（Spring Security 6.5）**：[https://docs.spring.io/spring-security/reference/6.5/servlet/authentication/architecture.html](https://docs.spring.io/spring-security/reference/6.5/servlet/authentication/architecture.html)

7. **Concurrency Support :: Spring Security 6.5 | 并发执行支持（Spring Security 6.5）**：[https://docs.spring.io/spring-security/reference/6.5/features/integrations/concurrency.html](https://docs.spring.io/spring-security/reference/6.5/features/integrations/concurrency.html)

---

**最终验收目标：**

能够独立设计一个只读备件库存 Tool，明确库存权威来源和业务计算口径，判断缓存数据是否满足 Freshness SLA，使用结构化 DTO 表达数量、单位、来源、更新时间和状态，并通过服务端权限与数据校验保证模型不会将过期、未知或查询失败的数据伪装成实时库存事实。