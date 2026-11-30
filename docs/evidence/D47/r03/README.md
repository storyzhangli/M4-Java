# D47-R03 证据目录 —— Tool Calling 权限链路与会话隔离修复

- 轮次：R03（缺陷整改轮）｜日期：2026-11-30｜基线锚：`891d530`（R02 终提交）
- 任务书：《D47-R03 缺陷整改任务书：Tool Calling 权限链路与会话隔离修复》§1-§17
- 终态：**194/194 F0E0S0**｜R17 启动 PASS｜R18 真实模型 E2E PASS｜R19 pgvector 集成 PASS

## 文件索引

| 文件 | 内容 |
|---|---|
| defect-analysis.md | R03-01~06 六项发现（含 2 项扫描新增、1 项判非缺陷）的根因/影响/修复/提交 |
| design-decisions.md | 身份传播、Top-K 前过滤、边界防绕过等 7 项设计裁决 |
| test-matrix.md | X/A/M/IT/E2E 逐用例：命令、结果、证据位置 |
| security-review.md | 任务书 §13.4 十二问逐项回答（代码+测试引用） |
| config-review.md | R03-03 配置封闭、正式 RAG 验收口径、口径漂移登记 |
| integration-test-report.md | 真 PG 差分（Top-K 前过滤结构证明）+ 隔离五断言 |
| e2e-tool-calling-report.md | 真实 deepseek 模型全链取证（R18） |
| known-limitations.md | 未修复登记项、预算偏差、沿袭债务 |
| commit-record.md | 六段提交完整 SHA + Compare 地址 |
| harness/ | IT/E2E/探针三个 Java 源（可复算归档） |
| it-pg-vector-isolation.json | R19 机器证据 |
| e2e-tool-calling.json | R18 机器证据（零 API Key） |

## 结论速览

R03-01（T1 跨用户会话读取）与 R03-02（虚拟线程身份丢失）两项 P0 修复并有行为锁；
R03-02b（授权异常被吞成 5000）、R03-03（数据源静默降级）修复；
Top-K 前过滤取得 **SQL WHERE 级结构证据**（topK=1 差分）；
真实模型 E2E 全链走通且跨租户诱饵零泄漏。安全硬门槛 R2/R3/R4/R5/R6/R9/R10/R11/R12
全部 PASS（详见 ../../iteration_records/D47_state_R03.md）。
