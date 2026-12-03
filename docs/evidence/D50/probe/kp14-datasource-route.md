# KP14 数据源路由实证（D50 R01）

## 本件定位（诚实声明）

任务书要求「数据路实证」。全仓 **0 个 `@SpringBootTest`**，故无法在不新增测试基座
（属 L2 且需真实凭证）的前提下取到 SQL 级证据。本件给出**已执行**的网络层与静态接线
实证，并明确标出仍未证到的部分——不以「NOT RUN」作为终态交差（H14）。

## 已执行：TCP 可达性探测（PowerShell 7，本轮实测）

```powershell
Test-NetConnection -ComputerName 192.168.200.153 -Port 5432   # pgvector
Test-NetConnection -ComputerName 127.0.0.1 -Port 3306         # MySQL 主源
```

| 目标 | TcpTestSucceeded | 耗时 |
|---|---|---|
| PG `192.168.200.153:5432` | True/9592ms | 见左（含 TCP 握手与超时判定） |
| MySQL `127.0.0.1:3306` | True/15231ms | 见左 |

注：PG 主机 `PingSucceeded=False`（ICMP 被过滤），但 TCP 连通——**不得**以 ping 失败推定服务不可达。

## 已执行：驱动与路由的静态接线证据

| 路由要素 | 证据 |
|---|---|
| PG 侧驱动 | `probe/kp17-effective-pom.txt` 与 `r01/dep-tree-after.txt` 中的 postgresql 坐标 |
| MySQL 侧驱动 | `mysql-connector-java:8.0.33`（relocation 至 `com.mysql:mysql-connector-j`，见 KP12 件） |
| 双源并存声明 | `application.yml` `app.pgvector.*`（L281 起）与主源 `spring.datasource.url` 分列，注释原文「与 MySQL 主数据源隔离」 |
| 表→库归属 | `r01/fixture-truth.json`（`source` 字段原貌，见 `docs/temp_docs/D50/D50-taskbook-scan-facts.md` L414 登记） |
| 工具侧数据源字段 | 各支路 `dataSource` 取值（如审计事件里的 `mysql:one_spare_stock`、`corpus`），见 `chain/chain-events.jsonl` |

## 仍未证到（阻塞点，需用户处置）

1. **SQL 级路由**（某表实际落在哪个库、查询是否返回预期行数）——需真实凭证。
   密码经 `PGVECTOR_DB_PASSWORD` 等环境变量注入，本代不持有任何明文凭证，
   也不得写入证据件（项目规则 §3.1）。
2. **启动期占位符解析**（`ToolGuardConfigurer` 的 `@Value` 无缺省键在缺配置时是否真 fail-fast）——
   需启动冒烟，本代启动冒烟实跑 **0 次**（预算 ≤10 未用满）。

处置选项（择一授权）：A. 提供测试库连接串与只读凭证，我补 `@SpringBootTest` 切片；
B. 授权以 `-Dspring-boot.run.arguments` 做一次最小启动冒烟并留 `logs/`；
C. 承认本项为「网络+静态层已证、SQL 层未证」并写入质量报告的遗留项，不留假绿。
