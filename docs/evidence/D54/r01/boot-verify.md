# KP56 容器真起四要素留痕（H55 前提件）

本件回答一个问题：**端到端结论是不是从真容器上跑出来的**。四要素缺一，本代所有端到端场景一律降为 `NOT RUN`。

## 1. 启动命令原文（环境变量全集）

```powershell
# Shell: PowerShell 7（pwsh）
$env:JAVA_HOME='D:\SoftwareInstall\JDK\JDK21'
$env:ACCESS_ENABLED='true'          # yml L377 缺省 false —— 不开则鉴权全套 Bean 不装配
$env:D54_TOOL_T3_ENABLED='true'     # yml L259 缺省 false
$env:TOOL_T4_ENABLED='true'         # yml L261 缺省 false
$env:TOOL_T5_ENABLED='true'         # yml L263 缺省 false
$env:TICKET_DRAFT_ENABLED='true'    # yml L285 缺省 false
$env:D54_TOOL_KB_SOURCE='corpus'    # yml L117 缺省 corpus（本代未切 rag_vector_store，见 §5）
& 'D:\SoftwareInstall\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' `
  -f 'E:\AI\project\AI-Learning-one\M4-Java\D54\pom.xml' -pl D54_ToolCalling_SA spring-boot:run
```

留痕全文：`logs\D54\boot-r01.out.txt`（66,000B，运行期间被 `Out-File` 句柄持有，读取须用共享读方式，见 §6）。

## 2. 端口监听实测

```powershell
Get-NetTCPConnection -LocalPort 8080 -State Listen | Measure-Object | Select-Object -ExpandProperty Count
```

实测返回 `1`。同次运行内 Spring 自述：

```
Tomcat started on port 8080 (http) with context path '/'
Started D54SpringAiApplication in 8.566 seconds (process running for 9.476)
```

两行均在 `boot-r01.out.txt` 原文中（正则 `Started D54SpringAiApplication` 与 `Tomcat started on port` 各命中 1 次）。

## 3. 只读端点真 HTTP 回包

`GET http://127.0.0.1:8080/api/v1/ai/health` 携带合法 admin Bearer → HTTP 200、`code=200`、`latencyMs=9`，响应体含 `"mode":"mock"`（tag `E3-health`）。
同一端点不带凭据 → HTTP 200、`code=4030`（tag `E3-noauth-health`），证明过滤器真的在链上而非测试侧模拟。

全部 24 次调用的请求/响应/traceId 逐条见 `e2e-http-transcript.jsonl`（9,416B / 24 行）。

## 4. 服务端日志与 traceId 串联

`AuthContextFilter` 的 WARN 行带 `[requestId=...]`，与 HTTP 响应的 `requestId` 同源（`TraceIdFilter` 写 MDC，logback pattern `%X{requestId}` 输出）。
本代实测样本：

```
WARN ... [requestId=0aded319d51b4096bc301f44b77b3774] com.zl.d54.access.AuthContextFilter - 认证拒绝: reason=CREDENTIAL_EXPIRED, path=/api/v1/ticket/drafts/D5...
WARN ... [requestId=0aded319d51b4096bc301f44b77b3774] c.zl.d54.access.AccessDeniedAdvice  - 授权拒绝: reason=ADMIN_REQUIRED
```

同一 requestId 串起「过滤器拒绝 → advice 折叠 → 对外统一码」三跳，这是单测层拿不到的形态。

## 5. 开关生效的反证

启动日志出现 `FaultManualSearchTool` 的 WARN：

```
ACCESS_ENABLED=true 但 tool-data-source=corpus —— T2 正式 RAG 权限检索链未启用，当前为离线辅助链（验收需显式 D54_TOOL_KB_SOURCE=rag_vector_store）
```

即：本容器确实在「鉴权开、工具开、草稿开、检索走离线语料」的组合下运行，与 `probe\demo-matrix.md` 登记值逐字段一致（KP63）。

## 6. 本件遗留

- 录屏未做：`NOT RUN（Agent 无录屏能力）`，替身包见 `r01\demo\`（H61）。
- 日志目录整改：`logback-spring.xml` 原默认把访问日志写向同级仓 `M3-Java/logs`，本代已改指 `M4-Java/logs`，详见验收报告 §5 偏差 D112 段与 `D54ConfigConsistencyTest#logHomeStaysInThisLine`。
