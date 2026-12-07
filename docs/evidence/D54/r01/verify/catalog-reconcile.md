# D54 目录件对账（catalog-reconcile）

> 口径纪律：两侧数字均脚本现算（`D54-s26` 建件 → `D54-s28` v2 改正 → `D54-s30` v3 定版；v2 的 15/17 一并作废），
> 命令与命中数同文给出；任何「两侧一致」的断言必须能由本文件自身复算。

## 1. 端点与控制器口径

| 口径 | 定义 | 数值 |
|---|---|---|
| 方法级端点 | 五动词 `@*Mapping` 出现次数（对外可调用面） | 59 |
| 类级前缀声明 | 类上 `@RequestMapping("...")` 行数（不是端点，仅作路径拼接源） | 21 |
| 注解总数 | 59 + 21（目录逐条展开口径） | 80 |
| 控制器文件（窄口径） | `*Controller.java` | 21 |
| 控制器文件（宽口径） | 文件名含 Controller | 22，差集唯一 = `ControllerAccessLogAspect.java`（AOP 切面，不承载端点） |
| 类级前缀去重 | 21 行去重后 | 17 个 |

机器锁：`CAT-01 / CAT-02 / CAT-03 / CAT-04 / CAT-07 / CAT-11`。

## 2. 受管理守卫端点——尺子三版沿革（本代最重要的自纠项）

| 版 | 脚本 | 结果 | 缺陷定性 |
|---|---|---|---|
| v1 | `D54-s18-endpoints.ps1` / `D54-s22-artifacts.ps1` | **7** | 取「mapping 后固定 6 行窗口」判字面量：窗口越过方法边界，把 `HybridKeywordIndexController#rebuild` 的守卫算给上一个端点 `#stats`（假阳 1）；且只看看端点体，认不出「私有守卫方法被端点调用」形态（假阴） |
| v2 | `D54-s27` / `D54-s28` | **15** | 引入文件内两级调用闭包（方向正确），但花括号配平**未剥字符串字面量**：`@PostMapping("/{draftId}/approve")` 的 `{` `}` 使配平在注解行即归零 break，凡带路径变量的端点方法体从未被检视 → 系统性假阴（审批 2 端点反被从「是」改回「否」） |
| **v3** | `D54-s29` / `D54-s30-apply-admin-v3.ps1` | **24** | 每行先以 `"(?:[^"\\]|\\.)*"` → `""` 剥字符串、再剥 `//` 行注释，然后配平与调用闭包；端点判定 = 体内含 `requireAdmin` 或调用了集内方法（排除端点自身方法名的自匹配） |

**定版：受管理守卫端点 24 / 59 = 端点体直调 4 + 经私有守卫方法 20；其中含路径变量的 9 个（即 v2 漏掉的那一类）。**

正向对照（防「尺子越改越宽」质疑）：带路径变量但**确实不受**管理守卫的端点 **15** 个，逐条见 `docs\temp_docs\D54\s29-guarded-endpoints.md`；
两端点集合互斥且并集与「带路径变量端点总数」一致，说明 v3 不是无条件判真。

| 动词 | 完整路径 | 代码位 | 守卫形态 | 含路径变量 |
|---|---|---|---|---|
| POST | `/api/v1/ai/prompts` | `PromptTemplateController.java:100` | 经守卫方法 guardAdmin | 否 |
| PUT | `/api/v1/ai/prompts/{templateId}` | `PromptTemplateController.java:110` | 经守卫方法 guardAdmin/update | 是 |
| DELETE | `/api/v1/ai/prompts/{templateId}` | `PromptTemplateController.java:131` | 经守卫方法 guardAdmin | 是 |
| PATCH | `/api/v1/ai/prompts/{templateId}/status` | `PromptTemplateController.java:121` | 经守卫方法 changeStatus/guardAdmin | 是 |
| POST | `/api/v1/documents/{documentId}/tables/extract` | `TableController.java:156` | 经守卫方法 guardAdmin/reExtract | 是 |
| POST | `/api/v1/documents/import` | `DocumentController.java:124` | 经守卫方法 guardAdmin/importFile | 否 |
| POST | `/api/v1/documents/register` | `DocumentController.java:117` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/hybrid/keyword-index/rebuild` | `HybridKeywordIndexController.java:45` | 端点体直调 | 否 |
| DELETE | `/api/v1/one/vector-index/documents/{documentId}` | `OneVectorIndexController.java:96` | 经守卫方法 guardAdmin | 是 |
| POST | `/api/v1/one/vector-index/index` | `OneVectorIndexController.java:87` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/one/vector-index/reconcile` | `OneVectorIndexController.java:117` | 经守卫方法 guardAdmin/reconcile | 否 |
| POST | `/api/v1/sync/consistency` | `DxxSyncController.java:116` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/sync/retry` | `DxxSyncController.java:103` | 经守卫方法 guardAdmin | 否 |
| GET | `/api/v1/sync/status` | `DxxSyncController.java:95` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/ticket/drafts/{draftId}/approve` | `TicketApprovalController.java:66` | 经守卫方法 decide | 是 |
| POST | `/api/v1/ticket/drafts/{draftId}/reject` | `TicketApprovalController.java:72` | 经守卫方法 decide | 是 |
| DELETE | `/api/v1/vector-index/documents/{documentId}` | `VectorIndexController.java:124` | 经守卫方法 guardAdmin | 是 |
| POST | `/api/v1/vector-index/documents/{documentId}/index` | `VectorIndexController.java:114` | 经守卫方法 guardAdmin/indexFromPages | 是 |
| POST | `/api/v1/vector-index/index` | `VectorIndexController.java:102` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/vector-index/reconcile` | `VectorIndexController.java:139` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/vector-index/recover` | `VectorIndexController.java:148` | 经守卫方法 guardAdmin | 否 |
| POST | `/api/v1/vector-store/documents` | `PgVectorController.java:51` | 端点体直调 | 否 |
| POST | `/api/v1/vector-store/search` | `PgVectorController.java:60` | 端点体直调 | 否 |
| GET | `/api/v1/vector-store/stats` | `PgVectorController.java:69` | 端点体直调 | 否 |

### 2.1 守卫装配的两极（端到端实测，非推断）

| 形态 | 代码位 | 默认态（`ACCESS_ENABLED=false`）实测 |
|---|---|---|
| 读面/表面 fail-open（设计意图，注释自证「disabled 零差异跳过」） | `PgVectorController.java:41-46`；各控制器 `guardAdmin()` 首行 `if (policy == null) return;` | `GET /api/v1/vector-store/stats` 回 **200 且带出真实统计** |
| 审批面 fail-closed（刻意反向分支） | `TicketApprovalController.java:107-114`，L110 注释「与本仓读面/表面『未启用即跳过』相反的刻意分支」 | 无凭据批准回 **4030**，并落 `CONTEXT_MISSING` 审计 |

> 含义：默认态下受守卫的 24 个管理面里，除审批 2 端点外一律放行。与 D53 遗留项「`ACCESS_ENABLED=true` 的部署前置」直接呼应，已写入验收报告风险节。

## 3. 声明面（D105 另册）

| 尺子 | 命中 |
|---|---|
| 子串 `requireAdmin`（main 全量） | 16 次 / 10 文件 |
| 词界 `\brequireAdmin\b`（main 全量） | 14 次 |
| 差值来源 | `requireAdminActor` 的声明行与调用行各 1（`TicketApprovalController.java:90,107`） |
| test 面 | 子串 16 / 词界 16（测试代码无 `requireAdminActor` 命名） |

三数（端点面 17、子串 16、词界 14）口径互不相同，引用时必须带口径名。

## 4. 跨线引用（原「import 0」的双口径补全）

| 尺子 | 命中 | 明细 |
|---|---|---|
| `import com.zl.dNN.*`（NN≠54） | **0** | 编译期跨线依赖为零，封闭性成立 |
| 全文正则 `com\.zl\.d\d+\.`（NN≠54） | **2** | `ChatSessionPO.java:15` Javadoc `{@link com.zl.d17.history.model.ChatSession}`（文字引用，非依赖）；`TraceIdFilter.java:34` 常量值 `"com.zl.d01.springai.logging.REQUEST_ID"`（request-attribute 键，与 D01 线的运行期字面对齐） |

结论：**源码依赖零跨线成立**；两处非依赖引用属代际文字/契约字面残留，已进 `probe/kp67-scan.md` 发现清单，不作为封闭性反例。

## 5. 零命中项（同样入册）

| 扫描项 | 尺子 | 命中 |
|---|---|---|
| schema 内 `enum` 允许值位 | 词界匹配 | 0（`D106`） |
| 工具直调 HTTP 入口 | `Mapping("...tool|invoke|execute...")` | 0（`D107`） |
| 故障注入配置键 | `fault.inject` / `injectFault` / `FAULT_INJECT` | 0（`D107`） |

---
产物：`D54-s26` 建件 + `D54-s28` 现算改正；LF、无 BOM。