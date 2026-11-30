# D47-R03 配置评审（config-review）

## 1. R03-03 修复后的配置封闭面

| 配置项 | 值 | 行为 |
|---|---|---|
| `app.knowledge.tool-data-source` | `${D47_TOOL_KB_SOURCE:corpus}` | `KnowledgeProperties.@PostConstruct validate()` 值域封闭 `{corpus, rag_vector_store}`；未知/拼错值 **启动期 fail-fast**（非静默降级） |
| ACCESS_ENABLED=true 且 source=corpus | — | 工具构造 WARN 留痕「辅助链非正式 RAG」（不阻断，语义显式化） |
| yml L112-114 注释 | 已同步 | 删除「非法值按 corpus 处理」承诺（注释与行为一致性教训条款） |

**默认值保持 corpus 的理由**：改缺省=r 生产行为变更，越出 R03 修复范围（最小改动原则）；
正式 RAG 验收通过显式环境变量组合达成（下表），文档口径固定。

## 2. 正式 RAG 链路验收配置口径（D48 起为准入门槛）

```powershell
$env:D47_TOOL_KB_SOURCE = "rag_vector_store"   # T2 走正式向量检索链
$env:ACCESS_ENABLED    = "true"                # 权限谓词激活（否则 A 组语义不成立）
$env:PGVECTOR_DB_PASSWORD = [Environment]::GetEnvironmentVariable("PG_VECTOR_PASSWORD","User")
```

三态自证：`dataSource` 字段（corpus / rag_vector_store）+ WARN 行 + 审计 `authzMode` 键
三者一致才算「正式 RAG 已生效」；任一缺失按辅助链/停用态处理。

## 3. profile 与线程模型口径

- 工具轨 e2e profile 必须 `pgvector=true + rerank=false` 组合可启动（本轮启动实证
  `Started 6.717s` 为该口径覆盖）；O-07（one 线历史 context 组合失败项）在本仓不构成阻塞。
- 虚拟线程执行器（ToolExecutionService）+ 显式身份 = 配置面无新增开关（零 feature flag
  蔓延）；`app.model-observability.enabled` 控制审计发射（E2E 取证时 harness 内开启，
  生产 yml 缺省不动）。

## 4. 凭据与外置纪律（H9 沿袭）

- 全部密钥仅环境变量：AI_API_KEY（chat，35 字符，User 级）、DASHSCOPE_API_KEY
  （rerank 专用，116 字符）、PG_VECTOR_PASSWORD→PGVECTOR_DB_PASSWORD 映射（13 位）。
  零硬编码零日志零提交；E2E 证据文件仅记录 Key 存在性与长度。
- deepseek base-url=https://api.deepseek.com、model=deepseek-flash（yml 缺省，本轮
  E2E 实证模型名可用且完成工具选择）；AI_MODE 未设=生产 mock（真实臂仅 harness 显式装配）。

## 5. 口径漂移登记

- 审计台账列数：**22 键**（R01 提交版 jsonl 实测；`ToolAuditSamplesTest.keysPerSample=22`）。
  R02 期间「21 列」表述为两线口径混入，本轮起 one 线统一 22。
- index.json 的 keysPerSample 字段为本轮测试回写补记（非主码变更），随 ⑤ 提交入库。
- 任务书建议包 `rag/`、`integration/`：按 §12.2「沿用仓库现有约定」落
  `com/zl/d47/tool/`（既有工具测试族），IT/E2E 以 harness 形态归档 evidence/r03/harness/。
