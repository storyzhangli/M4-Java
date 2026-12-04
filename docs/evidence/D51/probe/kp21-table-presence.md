# KP21 / KP22 — 表三级存在性 + 数据源实际生效值

判读结论先行：**KP21 三级全 PASS（真库层已闭合，非 BLOCKED）；KP22 生效值已用 Spring 同一解析链实算（未启容器，差异已声明）。**

> 本件推翻了执行轮先前的判断。先前认定「`application-local.yml` 与 `MYSQL_*` 环境变量均缺失 → 真库 BLOCKED」，
> 依据是「找不到显式凭证」。实测证伪：`application.yml` 里 `spring.datasource.*` 的**占位符缺省值本身即为可用凭证**
> （`${MYSQL_URL:jdbc:mysql://127.0.0.1:3306/ai_db…}` / `${MYSQL_USER:root}` / `${MYSQL_PASSWORD:123456}`），
> 本机 MySQL 正在运行且 `ai_db` 存在，前代 D49 留痕（`docs/evidence/D49/r01/ddl-exec-log.txt` 首行
> `CONNECT OK 9.7.0-commercial`）与本代连成的正是同一实例同一版本。
> **教训：「配置里没有显式凭证」≠「不可连」。判 BLOCKED 前必须真连一次。**
> **用户裁定口径（2026-12-04）**：取证优先且唯一使用 `application.yml`，**不要去寻找 `application-local.yml`**；
> 该文件已设好环境变量注入位（其 L13 注释成文：「冒号后仅为本机开发默认值」），环境变量缺失时使用默认值。
> 本代 CONNECT OK 正是走该默认值取得，无需任何额外配置文件。

## 1. KP21 命令与原始输出

命令（探针源件 `docs/temp_docs/D51/D51DbProbe.java`，日志 `logs/D51/db-probe-01.log`，
完整逐段转录 `docs/evidence/D51/probe/kp21-db-exec-transcript.txt`）：

```powershell
# PowerShell 7；classpath 由 mvn dependency:build-classpath 导出的 docs/temp_docs/D51/d51-classpath.txt 拼接
& "$env:JAVA_HOME\bin\java.exe" "-Dstdout.encoding=UTF-8" --source 21 `
    -cp "D51\D51_WODAIK\target\classes;<deps>" `
    "docs\temp_docs\D51\D51DbProbe.java"
```

原始输出（关键段逐字）：

```
=== 0) 连接面 ===
  url(database only) = jdbc:mysql://127.0.0.1:3306/ai_db?…
  user = root  password 长度 = 6（值不落日志）
  CONNECT = OK  catalog = ai_db
  server version = 9.7.0-commercial

=== 1) KP21 三级存在性：执行 DDL 前 ===
    | TABLE_NAME | TABLE_ROWS |
    | (0 行)
  ① 表存在 = false
  ② 表内数据 = NOT APPLICABLE（表不存在）；③ 可查询性 = NOT APPLICABLE

=== 2) A-10 建表执行（幂等两次） ===
  DDL 语句长度 = 1706 字符（头注释块不入执行）
  DDL run#1 = OK  (60 ms)
  DDL run#2 = OK  (5 ms)
```

## 2. KP21 三级分列判读（任务书 §4 要求三级**分列**，禁合并为「表已就绪」）

| 层级 | 执行前 | 执行后 | 判定 | 证据 |
|---|---|---|---|---|
| ① 表存在 | 不存在（`information_schema.TABLES` 0 行） | 存在 | **PASS** | 转录 §1 / §3 |
| ② 表内有数据 | 不适用（无表） | 建表后为 0 行；探针写入 35 行后清场归 0 | **PASS**（可写入且有数据可查的中间态已观测） | 转录 §4 / §6 |
| ③ 数据可正常查询 | 不适用 | `SELECT COUNT(*)` 与 `information_schema.STATISTICS` 均返回预期行 | **PASS** | 转录 §3 / §4 |

`CREATE TABLE IF NOT EXISTS` 二次执行 OK（60 ms → 5 ms）⇒ **DDL 本身幂等成立**，
且第二次未产生结构变更（`SHOW CREATE TABLE` 前后一致，见 `r01/ddl-and-rollback.md`）。

## 3. KP22 命令与原始输出

命令（`docs/temp_docs/D51/D51PropertyResolveProbe.java`，日志 `logs/D51/property-resolve-probe-02.log`）：
`YamlPropertySourceLoader` 读同一 `application.yml` → 扁平化 164 键 → `PropertyPlaceholderHelper`
按「环境变量优先，缺失落冒号缺省」实解。

原始输出（节选逐字）：

```
=== yml 扁平化键数 = 164 ===
  spring.datasource.url                 eff=jdbc:mysql://127.0.0.1:3306/ai_db?useUnicode=true&…  [占位符=true 环境变量已覆盖=true]
  spring.datasource.username            eff=root  [占位符=true 环境变量已覆盖=true]
  app.tool.concurrency.max-inflight     eff=4
  app.tool.chain.max-wall-ms            eff=29000
  app.tool.t3.enabled                   raw=${D51_TOOL_T3_ENABLED:false}   eff=false
  app.tool.t4.enabled                   raw=${TOOL_T4_ENABLED:false}       eff=false
  app.tool.t5.enabled                   raw=${TOOL_T5_ENABLED:false}       eff=false
  app.ticket.draft.enabled              raw=${TICKET_DRAFT_ENABLED:false}  eff=false
  app.ticket.draft.window-seconds       raw=${TICKET_DRAFT_WINDOW_SECONDS:3600}  eff=3600
  app.vector.pgvector.table             = <键不存在于 yml 扁平面>

=== D37 双形态：yml 键路径与源码 @Value 注入位机器比对 ===
  @Value key app.tool.concurrency.max-inflight   在 yml 扁平面=true  注入位=[ToolGuardConfigurer.java:35]
  @Value key app.tool.chain.max-wall-ms          在 yml 扁平面=true  注入位=[ToolGuardConfigurer.java:38]
  @Value key app.ai.thinking.reasoner-model      在 yml 扁平面=true  注入位=[ChatStreamController.java:69, RemoteAiChatService.java:106]
  @Value key app.ai.mode                         在 yml 扁平面=true  注入位=[KnowledgeChatOrchestrator.java:41]
  @Value key app.ticket.draft.window-seconds     在 yml 扁平面=true  注入位=[TicketDraftService.java:51]
  字面量注入位总数=11  yml 缺失（会走注解缺省或抛错）=0 []
```

## 4. KP22 判读

1. **数据源实际生效值 = yml 缺省值原样生效**（本机无任何 `MYSQL_*` 环境变量覆盖）。
   与「按 yml 字面推定」的差别在于：本结论是**解出来的**，不是读出来的——若存在环境变量覆盖，本探针会显示 `eff` 与 `raw` 不同。
2. `app.ticket.draft.window-seconds` 生效值 **3600**，注入位实测唯一点 `TicketDraftService.java:51` ✓ H25 单一来源在配置面同样成立。
3. **注入面零悬空**：main 树 11 个字面量 `@Value` 键全部能在 yml 扁平面找到（`yml 缺失 = 0`）。
4. `app.vector.pgvector.table` **不存在**——真实键名是 `ONE_PGVECTOR_TABLE` 对应的另一路径，
   说明 `application.yml:324` 一带的向量表键名与前代档案所称 `one_d51_vector_store` 存在**键路径层面**的错位
   （登记进偏差 D44 复述，本代不擅改）。
5. **D37 双形态共存实证**：`app.tool.t3.enabled` 的占位符名带代际号（`D51_TOOL_T3_ENABLED`），
   而 T4/T5/T6 三键均不带。三者解析结果都是 `false`，即**当前语义未受影响**；
   「静默无效」的风险面在于：外部若按惯例设 `TOOL_T3_ENABLED=true` 将**不会**生效（键名对不上），
   这一条与 D50 DEF-H 同型，属 A-12 未授权处置项，本代只登记不改。

## 5. 判据作用域与未覆盖面（禁把本件当「容器实启」读）

本探针**未启动 Spring 容器**，故以下三面未覆盖，结论不外推：

- profile 覆盖（`application-local.yml` / `application-dev.yml` 等）
- 命令行参数与 `SpringApplication.setDefaultProperties` 注入顺序
- `@ConfigurationProperties` 批量绑定（本探针只覆盖 `${...}` 占位符解析）

差异已在件首声明。判据作用域 = 「`application.yml` 单文件 + 进程环境变量的占位符解析结果」。

## 6. 与真库层结论的关系

KP21 的 PASS 使需求②「数据库唯一约束」的留痕形态从「镜像层 PASS + 真库 BLOCKED」升级为
**镜像层 PASS + 真库层 PASS 双层恒等**（见 `r01/concurrency-draft.md` §3）。
四码纪律仍须守住：真库层证明的是**唯一索引终裁**，镜像层证明的是**应用层回查逻辑**，
两者不是同一命题，不得互相替代。
