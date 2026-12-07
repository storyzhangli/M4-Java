# PG 口令键审计与 PG 面可达性（probe/pg-password-key-audit）

对应 A-34（配置占位符统一）与 Q4（PG 口令与 corpus/RAG 取舍）。**口径全部现算，且把「旧记录数字不可复现」如实登记**。

## 1. 口令键命中面（现算）

扫描命令（PowerShell，逐文件计数，排除 `target`）：

```powershell
Get-ChildItem 'E:\AI\project\AI-Learning-one\M4-Java\D54' -Recurse -File |
  Where-Object { $_.FullName -notmatch '\\target\\' } |
  ForEach-Object { $c = ([regex]::Matches([IO.File]::ReadAllText($_.FullName), 'PG_VECTOR_PASSWORD')).Count
                   if ($c) { '{0}  x{1}' -f $_.FullName, $c } }
```

| 文件 | 命中 | 性质 |
|---|---|---|
| `src\main\resources\application.yml` | **3** | L279 注释、L309 注释、**L311 实际占位符**（`${PG_VECTOR_PASSWORD:}`） |
| `src\main\java\com\zl\d54\document\vectorstore\PgVectorStoreProperties.java` | 1 | 类注释 L11 |
| `src\main\resources\application-local.yml.example` | 1 | 示例件 L34 |
| `src\test\java\...\D52ApprovalContextSliceTest.java` | 3 | 测试注入 |
| `src\test\java\...\D52ApprovalRollbackTest.java` | 1 | 测试注入 |
| `src\test\java\...\D51ConfigBindingGuardTest.java` | 2 | 配置绑定守卫 |
| `src\test\java\...\D51ContextStartupTest.java` | 3 | 启动切片 |
| `src\test\java\...\D54ConfigConsistencyTest.java` | 4 | 本代新增一致性锁（U6） |
| `src\test\java\...\D54ResilienceContextSliceTest.java` | 3 | 本代端到端 |
| **源码面合计（排除 target）** | **21** | main 5 + test 16 |
| 含 `target\classes` 与 `target\test-classes` 的编译副本 | 另 15 | 编译产物，非改动面 |

**旧记录核对**：前代留痕曾出现「`PG_VECTOR_PASSWORD` 命中 74」这一数字，本次按上述两种口径均无法复现
（21 / 36），且无该数字的原始命令留痕 → **判定为不可追溯的历史数，本代作废**，以本件 21/36 双口径为准（登记 D112）。

## 2. A-34 命中面与改动性质

任务书 D101 记「3 处」，实测命中面为 **4 处**统一到 `PG_VECTOR_PASSWORD`：

| # | 位置 | 改动性质 |
|---|---|---|
| 1 | `application.yml` L279 注释 | 注释文案统一（原写作其它键名） |
| 2 | `application.yml` L309 注释 | 同上 |
| 3 | `PgVectorStoreProperties.java` L11 类注释 | 同上 |
| 4 | `application-local.yml.example` L34 | 示例件键名统一 |

**未改动项（关键）**：`application.yml:311` 的实际占位符 `password: ${PG_VECTOR_PASSWORD:}` **一字未动**。
故 A-34 属「注释/示例面统一」，不改变任何解析语义，风险为零。

yml 净效果：409 行不变，字节 24,780 → **24,776**（−4B，纯注释字数变化）。
行尾实测 CRLF = 0（纯 LF），与本仓 pom/yml 一致性口径相符（历史「pom 为 CRLF」断言已在 D51 证伪）。

## 3. PG 面可达性——D53 的 BLOCKED 前提已变

| 项 | D53 记录 | D54 实测 |
|---|---|---|
| `PG_VECTOR_PASSWORD` 是否已设 | 未设 → 判 BLOCKED | **用户级环境变量已设**（长度 13，不落盘不回显明文） |
| 真连结果 | 未连 | **PostgreSQL 18.7**，扩展 `vector 0.8.7` |
| 目标表 | 推断不存在 | `public.d54_vector_store` **存在，0 行** |
| 结论 | BLOCKED | **可达（PASS）**，D53 的 BLOCKED 属环境态而非代码态，不构成本代前置缺陷 |

留痕：`probe\pg-probe-transcript.txt`（2,109B，驱动 `org.postgresql:postgresql:42.7.11` 显式路径）。

按项目纪律「判真库 BLOCKED 前必须真连一次」，本件即为该纪律在 PG 面的执行记录：
未凭 D53 的历史 BLOCKED 直接跳过，而是实连后改判。

## 4. 对 Q4 的影响（须用户拍板）

原 Q4 命题是「PG 口令拿不到 → corpus 与 RAG 只能二选一」。前提已被实测推翻，Q4 收敛为纯策略选择：

| 选项 | 含义 | 代价 |
|---|---|---|
| A：演示维持 `corpus` | 确定性、可离线、零外部依赖；PG 面仅作可达性证明 | 检索面 200 ≠ RAG 验收通过（本代已按此口径写文档，未冒充） |
| B：端到端改走 `rag_vector_store` | 打通正式 RAG 权限检索链，E1/E3 升级为真链 | 需向 `d54_vector_store` 写入向量数据（当前 0 行）→ 属新增数据面操作，须逐项授权 |
| C：混合分支 `HYBRID_ENABLED=true` | 走 BM25+向量+RRF | 需 PG 有数据且规范指纹匹配（L366 冻结值 `10fc69d5…`），不等即 `CORPUS_DRIFT` fail-fast |

建议：**A + 可达性证明**维持本代交付；B/C 留待 D55，因本代 §8.4 明确不做「RAG 效果验收」。

## 5. 其它同族口令键（零命中，同样入册）

`PG_PASSWORD` / `PGVECTOR_PASSWORD` / `PG_VECTOR_PWD` 在 `application.yml` 命中均为 **0**——
即本仓 PG 口令**只有一个真值源键**，不存在多键并存导致的取值歧义。

---
产物：`D54-s17-pgkey.ps1`（键分布）+ `D54PgProbe2.java`（真连）；本件数字为 2026-12-08 现算值。
