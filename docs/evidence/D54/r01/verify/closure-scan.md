# D54 封闭性与代际残留扫描（closure-scan）

扫描范围与口径：**逐作用域现算**（同名 pattern 在不同作用域数值不同，合并上报会失真）。
生成脚本：`docs\temp_docs\D54\D54-s32-fix-closure-scan.ps1`（替代 `D54-s26` 的合并口径，旧件占位符未替换的缺陷一并修正）。

## 1. 文件规模（现算）

| 作用域 | java 文件数 |
|---|---|
| `D54\**`（含 main + test + 其它） | 473 |
| `src\main\java` | 391 |
| `src\test\java` | 82，其中 `*Test.java` 80 件 |
| `src\test\java\com\zl\d54\e2e`（本代端到端层） | 7 件 = 6 测试类 + 1 支撑类 |
| 行首 `@Test` 用例数 | **694** |

## 2. 跨线引用（分两把尺，结论不同即必须分列）

| 尺子 | 作用域 | 命中 |
|---|---|---|
| `import com.zl.dNN.*`（NN≠54） | `src\main\java` | **0** |
| `import com.zl.dNN.*`（NN≠54） | `src\test\java` | **0** |
| 全文正则 `com\.zl\.d\d+\.`（NN≠54） | `src\main\java` | **2**（明细见下） |

- ChatSessionPO.java:15  [注释/Javadoc]  * {@link com.zl.d17.history.model.ChatSession} 之间由服务层转换。</p>
- TraceIdFilter.java:34  [代码位字面量]  public static final String REQUEST_ATTRIBUTE = "com.zl.d01.springai.logging.REQUEST_ID";

判定：**编译期跨线依赖为零**，封闭性成立；非 import 命中属代际文字引用与运行期字面契约，
归入 `probe\kp67-scan.md` 发现清单，不作封闭性反例，也不擅自删除（涉及他线契约键名，改动需另行授权）。

## 3. 代际字样残留（分作用域）

| 字样 | main 命中文件数 | test 命中文件数 | 定性 |
|---|---|---|---|
| `D54` | 1 / 391 | 1 / 82 | 本代标记，属预期 |
| `D53` | 1 | 1 | 迁移遗留与「继承自 D53」说明；另有 6 处守卫锚点整句在机械替换中被吃掉（D112 候选） |
| `D52` | 1 | 1 | 集中于台账/审批件名（如 `D52ApprovalContextSliceTest`），属前代净新增能力的测试资产，非残留缺陷 |
| `"D17_DHSA_MTDCA"` | 1 | 0 | 健康检查响应硬编码应用名，骨架继承的代际残留，**无任何测试锁**（已入报告缺陷节） |

> 口径提示：`D54` 字样在 main 的命中数接近文件全量，因每份类注释首行均带本代代际标记；
> 该数**不等于**「419 个文件被本轮改动」——本轮 main 改动面见验收报告 §2（4 件）。

## 4. 包名与目录一致性

`package com.zl.d54.*` 声明与物理目录逐条比对：**错位 0**。

## 5. pom 封闭性

- `D54\pom.xml`：`<artifactId>D54</artifactId>`、`<module>D54_ToolCalling_SA</module>`
- 子模块 `D54_ToolCalling_SA\pom.xml`：`<parent><artifactId>D54</artifactId></parent>`
- 跨代 parent 引用：**0**

## 6. 零命中项（同样入册）

| 扫描项 | 尺子 | 命中 |
|---|---|---|
| `@SpringBootTest(webEnvironment = RANDOM_PORT)` | 既有测试树（迁移前） | 0（本代净新增，见验收报告 §3） |
| `TestRestTemplate` / `@LocalServerPort` | 既有测试树 | 0 → 本代首次引入 |
| 工具直调端点 | `Mapping("...tool|invoke|execute...")` | 0 |
| 故障注入键 | `fault.inject` / `injectFault` / `FAULT_INJECT` | 0 |

---
产物：`D54-s32-fix-closure-scan.ps1` 于 2026-12-08 00:45:30 现算生成；LF、无 BOM。