# D47-R03 已知限制与遗留（known-limitations）

## 登记不修（本轮裁决）

1. **R03-01b**：disabled 态（ACCESS_ENABLED=false）无 owner 可校验，T1 会话归属检查
   仅 enabled 态生效——H1 零差异契约保留，注释已登记。启用 access 是验收前提（config-review §2）。
2. **R03-06 残余风险**：FTC 直连执行体在 `internalToolExecutionEnabled(false)` 支点下无
   可达绕过通道，但**D48 端点接线若引入包裹 ToolRegistry 的 ToolCallbackProvider** 则
   结构前提失效——G1/G2 guard 测试 + R02 加固条款双护栏，接线评审必须复核。
3. **succeed() 6000B while 截空观察项**（R02 沿袭）：当前单行上界≈1.5KB 结构不可达；
   调整 EXCERPT_MAX_CHARS 需重审。
4. **端点接线（O-D46-3/O-D47-x）**：chatWithTools 无 HTTP 入口=生产模型面 T2 不可达，
   R18 证据来自 harness 显式装配。属 D48 范围。

## 预算偏差（如实）

| 预算项 | 计划 | 实际 | 偏差原因 |
|---|---|---|---|
| mvn test | ≤4 | **6**（定向 4+全量 2） | R03-06 判非缺陷后追加 guard 类需再全量一次；首跑编译错 2 类消耗定向 |
| 应用启动 | ≤2 | **1** | 达标（含端口残留清理复验） |
| 远程模型调用 | ≤6 | **5** | 首跑取证面自纠重跑（§4 复盘） |
| PG 连接 | ≤4 | **5**（IT×3+E2E×2） | E2E 重跑+1 |

## 环境/工程债务（跨轮沿袭）

1. **.gitattributes D47 缺口**：本轮提交再现 LF→CRLF 警告（harness 源/evidence json）；
   修复=构建变更，待授权（D48 候选）。
2. **temp_docs 与库面**：扫描文档+IT 源保留于 `docs/temp_docs/D47/`（纪律：不删 temp_docs）；
   harness 副本已归档 evidence/r03/harness/ 保可复算。ledger 文件 gitignore 条目沿 R02 登记。
3. **d45/d46 向量表 0 行 / one_d47_vector_store 不存在**：历史轮次遗留数据面事实，
   本轮未触碰。
4. **INFO 无 traceId 面**（r01/r03 服务日志）：仅审计 JSON 带 traceId，自由日志行未注入
   MDC——D48 可观测性专项。
5. **模型行为波动**：deepseek-flash 首轮拆双检索（3 calls）次轮单检索（2 calls）——
   均被 MAX_TOOL_CALLS/轮次闸正确覆盖，无稳定化措施需求，记录基线。

## D48 建议清单（非承诺）

- 端点接线（chatWithTools 暴露面）+ 接线后重跑 R03-06 复核
- context smoke 固化进测试面（R02 教训工程化）
- .gitattributes 补 D47 路径
- 正式 RAG 三态验收配置进入 CI 门禁（config-review §2 口径）
