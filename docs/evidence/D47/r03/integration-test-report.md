# D47-R03 集成测试报告（integration-test-report）—— R19

- 对象：真实 PostgreSQL 18.7 + pgvector 0.8.7（192.168.200.153:5432/spring_ai，表
  `d47_vector_store`，基线 0 行）
- 执行：`javac + java R03PgVectorIsolationIT`（源归档 `harness/`；纯 PgVectorStore/JDBC
  路径，零 Spring 上下文；embedding=生产 `LocalHashingEmbeddingModel` 384 维确定性离线）
- 结果：**PASS**（机器证据 `it-pg-vector-isolation.json`）

## 1. 数据设计（5 行探针，E2E/IT 前缀隔离，跑完即清）

| 行 | tenant | dept | device | 用途 |
|---|---|---|---|---|
| IT-A1 | T-A | D-A | DEV-A | USER-A 唯一可见行 |
| IT-B1 | T-B | D-A | DEV-A | 跨租户诱饵（构造为**全局相似度首位**） |
| IT-A2 | T-A | D-B | DEV-B | 部门+设备双拒 |
| IT-A4 | T-A | D-A | DEV-B | 设备越界拒 |
| IT-M5 | (缺) | D-A | DEV-A | 缺标签双向不可见 |

## 2. 决定性差分（Top-K 前过滤结构证明）

```text
unfilteredOrder(全局序, topK=10) = [IT-B1, IT-A1, IT-A4, IT-M5, IT-A2]
top2Unfiltered = [IT-B1, IT-A1]        ← 不可见行占窗口首位
top1FilteredUserA = [IT-A1]            ← 过滤检索 topK=1 非空且=可见行
```

判据：若权限过滤是**检索后 Java 处理**，topK=1 窗口=[IT-B1]→删除后可见集=∅→必 EMPTY；
实测返回 IT-A1 **非空** ⇔ `tenantId/deptId/deviceId` 谓词编译进 SQL WHERE、在 LIMIT
Top-K **之前**生效。无需 SQL 日志即为结构性证据（判据设计刻意选择「可见行仅 1 条」的
USER-A 集，使补位逻辑不可混淆）。

## 3. 隔离断言（policy.vectorPredicate 真实代数 + 真库执行）

| 断言 | 值 |
|---|---|
| R10_tenant（A 不见 B1、B 不见 A1，对称） | true |
| R11_dept（USER-A 不见 A2 / ADMIN-A 可见） | true |
| R12_device（USER-A 不见 A4） | true |
| M5_missingTenantDenied（缺标签行双向不可见） | true |
| adminSameTenantBypass（ADMIN-A 租户内全见、跨租户仍拒） | true |

## 4. 数据卫生

`cleanupDeletedRows=5`；R03Probe 复核 `rows=0` —— 表恢复基线，零残留。
首轮曾发现 cleanup=0：`metadata` 为**平铺 jsonb**，取值算子须用
`metadata->>'chunkId'`（plain），非 `'$..."` jsonpath 前缀——已修正并复验。

## 5. 环境事实（沿袭登记）

- `d45/d46_vector_store` 亦 0 行；`one_d47_vector_store` 表不存在；`d37-d43` 各 8 行历史夹具。
- PgVectorStore.builder 方法名 `vectorTableName`（非 tableName）；Document.id 必须 UUID
  （表 id 列 UUID 型），业务标识由 `metadata.chunkId` 承载。
