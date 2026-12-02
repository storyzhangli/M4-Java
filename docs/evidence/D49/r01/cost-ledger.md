# D49-R01 成本账本（cost-ledger）

| 资源 | 预算 | 实际 | 明细 |
|---|---|---|---|
| mvn | 软 14 | 13 | kp2 基线 1 + P1/P2/P3 compile 3 + test-compile 2（含 1 红重跑）+ 定向 test 2（matrix 首跑/复跑）+ 全量 test 2 + package 1 + P0 期 2 |
| 启动 | 10 | 6 | S1 默认 10.6s / S2 false 13.6s / S3 allon+access 13.2s / S4 real 失败（AI_MODE 校验拦截，计 1）/ S4b deepseek 13.6s / L5 探针内嵌 boot 1 |
| MySQL | 软 14 | 8 | P0 盘点 2 + DDL 执行 3（含两轮试错）+ seed 装载 1（VERIFY 并入）+ 清理复验 1 + 探针建连余 1 |
| PG | 6 | 0 | 本轮无 pgvector 动作（登记遗留 D50） |
| 真模型调用 | 20 | 7 | L5 探针 r1 三臂 4 + r2 三臂 3（MODEL_CALL 事件计 7=两轮合计，首轮 logger 截获失败但调用真实发生） |

## 试错成本登记（可复现教训）

1. List 无 println / regex 误伤 System.out.println / schema 文件名连字符映射（DDL 件三轮）。
2. MyBatis batch addBatch+参数 1 起（seed 件三轮）。
3. JsonNode 无 propertyNames()（编译 1 红）。
4. createDirectories(文件路径)=造同名假目录（写盘事故 1 次，已删）。
5. attach-before-boot 截获失效（Spring Boot 重置 logback；D46 范式移植需后移——已登记探针头注）。
6. AI_MODE 合法值=mock|deepseek（非 real），启动校验 fail-closed 属正向。

## 提交与卫生

- 五 commit 链未 push；porcelain=0 于 P4 提交后复验（P6 文档将并入第 6 commit）。
- temp_docs（D49DdlExecutor/D49SeedLoader/D49Cleanup/D49L5Probe/cp.txt/l5-out）与 logs 不入库；ledger 入库卫生沿 two 线 R2.1 修复位，one 线本轮无新增模块级 ledger。
