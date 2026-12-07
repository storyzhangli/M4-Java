# D54-02 Tool Calling 阶段验收 · 说明与操作实践指南

> 全部命令均为 **PowerShell 7**（本机 Bash 不可用）；Java 侧命令用 `cmd /c` 包裹以规避 PS 参数解析差异。
> 前提：`JAVA_HOME=D:\SoftwareInstall\JDK\JDK21`；Maven `D:\SoftwareInstall\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd`；
> 离线仓 `D:\SoftwareInstall\Apache\repository`；**禁传 `-Dmaven.repo.local`**。

---

## 1. 这份文档解决什么

D54-01 讲「本代交付了什么、证据在哪」；本文讲「**你自己在机器上复现一遍怎么做**」——
包括起容器、跑端到端演示、跑全量回归、查失败原因，以及本代踩过的坑对应的排错动作。

---

## 2. 如何自己跑一次端到端演示（完整操作段）

### 2.0 一次性前置（只需做一次）

```powershell
# PowerShell 7 —— 编译只读 SQL 执行器与 DB 探针（供回读与 preflight 使用）
$td = 'E:\AI\project\AI-Learning-one\M4-Java\docs\temp_docs\D54'
$env:JAVA_HOME = 'D:\SoftwareInstall\JDK\JDK21'
& "$env:JAVA_HOME\bin\javac.exe" -encoding UTF-8 (Join-Path $td 'D54Sql.java')
& "$env:JAVA_HOME\bin\javac.exe" -encoding UTF-8 (Join-Path $td 'D54DbProbe2.java')
# 夹具入真库（.sql 是唯一真源，Java 执行器只放行 SELECT/INSERT）
cmd /c "$env:JAVA_HOME\bin\java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp `"$td;D:\SoftwareInstall\Apache\repository\com\mysql\mysql-connector-j\8.0.33\mysql-connector-j-8.0.33.jar`" D54FixtureSeed"
```

预期：主体 4 行 + 草稿 3 行插入成功。**同一份 `.sql` 原样复跑会被 `one_auth_principal.PRIMARY` 以 sqlState `23000` 拒绝**——
这正是幂等性的证明，不是错误。

### 2.1 步骤一 · 前置自检（必须先跑，FAIL 即停）

```powershell
# PowerShell 7
$env:JAVA_HOME = 'D:\SoftwareInstall\JDK\JDK21'
$env:ACCESS_ENABLED = 'true'
$env:AI_MODE = 'mock'
$env:D54_TOOL_KB_SOURCE = 'corpus'
$env:D54_TOOL_T3_ENABLED = 'true'
$env:TOOL_T4_ENABLED = 'true'
$env:TOOL_T5_ENABLED = 'true'
$env:TICKET_DRAFT_ENABLED = 'true'
pwsh -NoProfile -File E:\AI\project\AI-Learning-one\M4-Java\docs\evidence\D54\r01\demo\demo-preflight.ps1
Write-Output "exit=$LASTEXITCODE"
```

判据：**27 项校验全 `[PASS]` 且 exit=0** 才进入下一步。
校验构成：工具链 2 + 端口 1 + 模块 3 + yml 锚 3 + 演示开关 6 + 驱动与执行器 3 + 真库连通 1 + 主体/草稿存在 2 + PG 探测件 1 + 模型 key 存在性 2（只判存在、不回显值）+ mock 态 1 + 证据件在位 3。

### 2.2 步骤二 · 起真容器

```powershell
# PowerShell 7（沿用 2.1 的开关环境，同一会话内直接执行）
Start-Process pwsh -ArgumentList '-NoProfile','-Command',
  '$env:JAVA_HOME=''D:\SoftwareInstall\JDK\JDK21'';
   $env:ACCESS_ENABLED=''true'';$env:AI_MODE=''mock'';$env:D54_TOOL_KB_SOURCE=''corpus'';
   $env:D54_TOOL_T3_ENABLED=''true'';$env:TOOL_T4_ENABLED=''true'';$env:TOOL_T5_ENABLED=''true'';
   $env:TICKET_DRAFT_ENABLED=''true'';
   mvn -f E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml spring-boot:run -pl D54_ToolCalling_SA --no-transfer-progress *>>
   E:\AI\project\AI-Learning-one\M4-Java\logs\D54\boot-verify.out.txt' -WindowStyle Hidden
```

### 2.3 步骤三 · 确认真启动（**四要素缺一不算起过**，KP56）

```powershell
# PowerShell 7
$log = 'E:\AI\project\AI-Learning-one\M4-Java\logs\D54\boot-verify.out.txt'
$txt = [IO.File]::Open($log,'Open','Read','ReadWrite') | ForEach-Object { (New-Object IO.StreamReader($_)).ReadToEnd() }
@('Tomcat started on port','Started D54SpringAiApplication','HikariPool-1 - Start completed','Registering transaction synchronization') |
  ForEach-Object { "{0,-52} {1}" -f $_, [bool]($txt -match [regex]::Escape($_)) }
(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Measure-Object).Count
```

实测基准：`Started D54SpringAiApplication in 8.566 seconds`、监听数 = 1。

### 2.4 步骤四 · 八条真 HTTP 调用（零脚本语言依赖）

```powershell
# PowerShell 7
$b   = 'http://127.0.0.1:8080/api/v1'
$hA  = @{ Authorization = 'Bearer <admin 令牌>' }      # 明文令牌只落 docs\temp_docs\D54\auth\fixture-tokens.json
$hU  = @{ Authorization = 'Bearer <user 令牌>' }
$jj  = 'application/json;charset=UTF-8'                 # 必须显式声明，否则 415
$r1 = Invoke-RestMethod "$b/ticket/drafts/D54E2EDRAFT0001/approve" -Method Post -Headers $hA -ContentType $jj
$r2 = Invoke-RestMethod "$b/ticket/drafts/D54E2EDRAFT0002/approve" -Method Post -ContentType $jj        # 无凭据
$r3 = Invoke-RestMethod "$b/ticket/drafts/D54E2EDRAFT0002/approve" -Method Post -Headers $hU -ContentType $jj  # 越权
$r4 = Invoke-RestMethod "$b/ticket/drafts/D54E2EDRAFT0002/reject"  -Method Post -Headers $hA -ContentType $jj
$r5 = Invoke-RestMethod "$b/ticket/drafts/D54E2EDRAFT0001/approve" -Method Post -Headers $hA -ContentType $jj  # 重复
"@($($r1.code)) ($($r1.data.result)) | $(($r2.code)) | $(($r3.code)) | $(($r4.data.decision)) | $(($r5.code))"
```

期望序列：`200 APPROVED` → `4030` → `4030` → `REJECTED` → `4090 ALREADY_DECIDED`。

### 2.5 步骤五 · 库侧回读（**证明「端点过了」与「数据真变了」是两件事**）

```powershell
# PowerShell 7
$td  = 'E:\AI\project\AI-Learning-one\M4-Java\docs\temp_docs\D54'
$jar = 'D:\SoftwareInstall\Apache\repository\com\mysql\mysql-connector-j\8.0.33\mysql-connector-j-8.0.33.jar'
cmd /c "$env:JAVA_HOME\bin\java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp `"$td;$jar`" D54Sql `"SELECT draft_id, draft_status FROM one_ticket_draft ORDER BY draft_id`""
cmd /c "$env:JAVA_HOME\bin\java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp `"$td;$jar`" D54Sql `"SELECT result, COUNT(*) AS n FROM one_ticket_approval_audit GROUP BY result`""
cmd /c "$env:JAVA_HOME\bin\java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp `"$td;$jar`" D54Sql `"SELECT COUNT(*) AS n FROM one_ticket_draft`""
```

期望：终态 `0001=APPROVED / 0002=REJECTED / 0003=APPROVED`；草稿行数**恒定不变**；审计 `ALLOWED / DENIED` 分组计数可读。

### 2.6 步骤六 · 收尾

```powershell
# PowerShell 7 —— 停容器并确认真的停了
Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
  Where-Object { $_.CommandLine -like '*spring-boot:run*' } |
  ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue | Measure-Object).Count   # 期望 0
```

### 2.7 回归确认

```powershell
# PowerShell 7 —— 择跑端到端六类（约 2 分钟，需 MySQL 在跑）
mvn -f E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml -pl D54_ToolCalling_SA test `
  "-Dtest=D54EndToEnd*Test" -DfailIfNoTests=false --no-transfer-progress
# 全量（含 621 继承件）
mvn -f E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml -pl D54_ToolCalling_SA clean test --no-transfer-progress
# 随机类序复跑（防跨类顺序耦合，D53 的 D51NegativeGateTest 即此类）
mvn -f E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml -pl D54_ToolCalling_SA test "-Dsurefire.runOrder=random" --no-transfer-progress
```

---

## 3. 开关矩阵与含义（缺省即"不开"是本轮最大坑）

| 环境变量 | yml 键 | 默认 | 演示要求 | 不开会怎样 |
|---|---|---|---|---|
| `ACCESS_ENABLED` | `app.access.enabled` | **false** | `true` | 鉴权链整体不生效，无凭据也能调（但审批仍 4030，见 §4 排错 8） |
| `AI_MODE` | `app.ai.mode` | mock | `mock` | 设 `real` 则触发真模型调用（A-35 未授权，涉费用） |
| `D54_TOOL_KB_SOURCE` | `app.tool.kb-source` | corpus | `corpus` | 设其他值走非语料分支 |
| `D54_TOOL_T3_ENABLED` | `app.tool.t3.enabled` | **false** | `true` | T3 直接 `DISABLED` |
| `TOOL_T4_ENABLED` / `TOOL_T5_ENABLED` | `app.tool.t4/t5.enabled` | **false** | `true` | 同上 |
| `TICKET_DRAFT_ENABLED` | `app.ticket.draft.enabled` | **false** | `true` | 草稿链整体禁用，审批无从谈起 |
| `PG_VECTOR_PASSWORD` | `spring.datasource.pgvector.password`（L311） | 空 | 可选 | PG 面连不上（本代实测该变量已设，长度 13 → **PG 可达**） |
| `HYBRID_ENABLED` | `app.hybrid.enabled` | **false** | — | `HybridSearchController` 不注册（**无 `matchIfMissing`**）→ 默认态该组端点 404 族 |
| `TOOL_CONCURRENCY_MAX_IN_FLIGHT` | L274 | 4 | — | 注意它是**派生值**：`ToolConcurrencyGate.java:40` = `MAX_TOOL_CALLS_PER_TURN` |
| `TOOL_CHAIN_MAX_WALL_MS` | L276 | 29000 | — | 继承 D53 定档，勿擅改 |

---

## 4. 失败排查（每条都是本代真实踩过的）

| # | 症状 | 真实根因 | 处置 |
|---|---|---|---|
| 1 | HTTP 415 Unsupported Media Type，或对外看到 `code=5000 系统繁忙` | `TestRestTemplate`/`Invoke-RestMethod` 发 String body 默认 `text/plain` → 服务端 415 → 被兜底 advice 折成 5000 | 显式 `-ContentType 'application/json;charset=UTF-8'`；**这是夹具错，不是系统错** |
| 2 | `POST /vector-store/stats` 回 `5000` | 该端点实为 **GET**；`HttpRequestMethodNotSupportedException` 同样被折成 5000 | 用对方法；**不可**据此断言 `requireAdmin` 失效（DEF-Z1 的典型误导） |
| 3 | 断言恒 0 但不报错（假绿/假红） | `Class.forName(...)` 少 `Pattern.MULTILINE`；或正则写 `\s4\s` 而实际是换行输出 | 用 `(?m)` 行锚；计数类断言**必须先看原始输出**再定尺 |
| 4 | `@Test` 计数与 mvn 汇总不一致 | 三口径：行首+词界 621（权威）/ 词界 623 / 任意子串 624 | 以行首+词界为准，差值逐条列出（D110），**禁凭口径差判「漏测」** |
| 5 | 编辑 `.java` 被工具拒绝、提示二进制 | 文件里混进 **1 个 NUL 字节**（here-string 替换的副产物） | 按字节定位清除；改完回读 bytes/行/BOM/CRLF/NUL |
| 6 | mvn 报 pom 字节锚不符 | 迁移时代际字样替换动到 pom 注释 | **先做依赖面集合对账**（两侧差集全 0）再逐行闭合字节，把锚重定并写清算式（RG-15 → 8,852/6,244） |
| 7 | 某测试单独跑绿、全量跑红 | 跨类顺序耦合（前代 `D51NegativeGateTest`）或上下文缓存未命中（properties 块不一致） | 随机序复跑定位；四个 e2e 上下文的 properties 块保持**逐字相同** |
| 8 | 默认态（开关全未设）调用管理面端点竟然放行 | `getIfAvailable()==null → 跳过` 的设计意图（`PgVectorController.java:41-46`），22/24 个端点如此 | 生产必须 `ACCESS_ENABLED=true`；审批两端点是唯一 fail-closed 例外 |
| 9 | 越权调用返回 `4030` 而非 `4031` | 控制器 `requireAdminActor` 先抛 `AccessDeniedException`，`4031` 只在服务层 `decide()` 可达 | 属设计（防枚举）；写文档说明，勿改代码凑语义（DEF-Z2） |
| 10 | 日志写进了隔壁仓 | `logback-spring.xml` 的 `LOG_HOME` 默认值曾硬编码指向 `M3-Java/logs`（实测被写入 432,745B） | 本代已改指 `M4-Java/logs` 并加 `CFG-10` 机器锁 |
| 11 | 审计臂"静默丢失" | `AdminAuditPO.java:19` 指向不存在的 `d54_admin_audit`（虚表） | 处置待用户拍板 Q2；本轮只取证不改行为 |
| 12 | 非 UTF-8 环境跑出乱码/断言错 | `Get-Content` 的编码差异 | 读盘一律 `[IO.File]::ReadAllText`；跑 java 探针带 `-Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8` |

---

## 5. 实操要点提炼

1. **开关决定证据性质**：同一份代码在默认态下测的是「不拦截」，在开启态下测的才是「拦截」。跑端到端前先确认 `ACCESS_ENABLED=true`——本代现场实测默认**全未设**，若直接跑就是**空跑**。
2. **端点过了 ≠ 数据变了**：必须补一条 `SELECT` 回读；建表/插入成功 ≠ 数据可正常查询，本代一律核对执行前后状态。
3. **红点先归因再改码**：R01 冷态 39 处红、R05 三轮 13 处红，最终**全部**归因到迁移/夹具/判据，零系统缺陷。跳过归因直接改系统代码 = 制造新缺陷。
4. **锚不许「改锚即过」**：字节锚漂移必须先做集合对账（依赖面差集、行集差集）再重定锚，且把算式写进注释。
5. **能力边界如实声明**：录屏录不了就写 `NOT RUN（Agent 无录屏能力）`，用台本 + 机器转录 + preflight 三件做替身包，不拿截图冒充。
