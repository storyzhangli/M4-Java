# D47-R03 测试矩阵（test-matrix）

统一命令基座：
`& "D:\SoftwareInstall\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd" -B -o -f "E:\AI\project\AI-Learning-one\M4-Java\D47\pom.xml" -pl D47_ROFKRT test`
（定向复验加 `-Dtest=类名`；日志 `logs/D47/r03-*.log`）

## X 组 —— T1 会话归属（DeviceStatusSessionOwnershipTest，4 用例）

| 编号 | 内容 | 结果 | 证据 |
|---|---|---|---|
| X1 | 本人会话正常读取 | PASS | r03-xam.log |
| X2 | 他人会话 DENIED 4030 且 `never()` getContextWindow（读取前拒绝） | PASS | 同上 |
| X3 | 不存在会话=与他人会话同一消息（不泄漏存在性） | PASS | 同上 |
| X4 | disabled 态零差异（无 auth 键不校验归属，H1 契约） | PASS | 同上 |

## A 组 —— 虚拟线程身份传播（RagAuthContextPropagationTest，6 用例）

| 编号 | 内容 | 结果 | 证据 |
|---|---|---|---|
| A1 | Holder 污染伪造身份下全链执行成功（虚拟线程显式路） | PASS | r03-a3.log / r03-full-2 |
| A1b | VectorStore 实收谓词=T-A 且不含 TENANT-B（三键齐） | PASS | 同上 |
| A2 | null 身份=抛 CONTEXT_MISSING（真实实例）+ ctx 缺键=DENIED 4030 零向量调用 | PASS | 首跑红1（夹具自纠） |
| A3 | policy 缺失 POLICY_BROKEN→DENIED 非 5000，向量零下发 | PASS | r03-a3.log |
| A4 | 模型伪造身份字段被剥离，谓词恒来自服务端 AuthContext | PASS | r03-full-2 |
| A5 | 旧单参重载 disabled 态行为恒等（无谓词、EMPTY 语义） | PASS | r03-xam.log |

## M 组 —— 权限矩阵（PermissionMatrixM1M10Test，10 用例）

| 编号 | 场景 | 结果 |
|---|---|---|
| M1 | 同租户+部门+设备全匹配 → 谓词允许 | PASS |
| M2 | 部门+设备双拒 | PASS |
| M3 | 跨租户拒（谓词含 tenantId=T-A 不匹配 T-B 行） | PASS |
| M4 | 设备越界拒 | PASS |
| M5 | metadata 缺 tenantId 标签 → 不可见 | PASS |
| M6 | USER vs ADMIN 角色语义（admin=tenant 单键） | PASS |
| M7 | 通配符哨兵 `*` 域 | PASS |
| M8 | 业务过滤谓词与权限谓词 AND 共存（不互斥覆盖） | PASS |
| M9 | disabled 态零谓词（C05 恒等） | PASS |
| M10 | 配置值域封闭：非法 tool-data-source fail-fast + corpus WARN 留痕 | PASS |

## R03-06 护栏（ToolCallbackBoundaryGuardTest，2 用例）

| 编号 | 内容 | 结果 |
|---|---|---|
| G1 | requestToolOptions 必须 internalToolExecutionEnabled=false | PASS |
| G2 | 装配面 inputSchema 含 additionalProperties 封闭原文 | PASS |

## 集成与端到端（javac harness，非 surefire）

| 编号 | 内容 | 执行方式 | 结果 | 证据 |
|---|---|---|---|---|
| IT1 | 真 PG+pgvector：Top-K 前过滤差分+隔离五断言 | `java R03PgVectorIsolationIT`（192.168.200.153/spring_ai） | **PASS**（preTopKProof=PASS；R10/R11/R12/M5/ADMIN=true；cleanup=5；表终态 0 行） | it-pg-vector-isolation.json |
| E2E1 | 真实 deepseek-flash 全链（目标 Prompt §10.3） | `java R03E2EIT` | **PASS**（modelCalls=2；模型自选 search_fault_manual 合法参数；命中集无跨租户行；诱饵短语零出现；TOOL_CALL 审计 22 键落证；cleanup=3；表 0 行；API Key 零入文件） | e2e-tool-calling.json |

## 全量与启动

| 项 | 命令 | 结果 |
|---|---|---|
| 全量回归 | mvn test（基座命令） | **194/194 F0E0S0 BUILD SUCCESS**（r03-full-2.log）=172 沿袭+22 新增，零删除零禁用零弱化 |
| Spring 启动 | `mvn spring-boot:run` profile=tool 缺省 | **PASS**：`Started ... in 6.717s`、端口 9090、GET prompt-templates=200、停机后 java fork 子进程按端口清理复验 listen=0（r03-boot.log） |

## 首跑红与夹具自纠（如实记录）

1. X/A 合跑编译错 2 类：`similaritySearch(any())` 双载歧义→`any(SearchRequest.class)`；
   `kp.validate()` 包私有跨包不可调→改 public（主码可见性修正，随③提交）。
2. A2 首跑红：用 mock 实例测真实 fail-closed=夹具错误→换真实实例+verify 向量零调用。主码无责。
3. E2E 首跑 FAIL：harness 用 obsOff 装配审计器→TOOL_CALL 证据面空→改 obsOn 重跑 PASS。
   模型调用 3+2=5 次（预算 6 内）。主码无责（链本身首跑即通，仅取证面缺失）。
