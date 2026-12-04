# R01 并发留痕 — 工单草稿幂等（镜像层 + 真库层双证）

判定：**需求②双层 PASS**。同一请求重复调用不重复生成有效工单，在**应用层镜像**与**数据库真库唯一约束**
两个层级分别实证，且两层证据各自独立（不互相替代）。

## 1. 镜像层（`InMemoryTicketDraftStore` + `TicketDraftService`，真线程）

命令：`java --source 21 -cp target/classes;<deps> docs\temp_docs\D51\D51ConcurrencyProbe.java`
（日志 `logs/D51/concurrency-probe-02.log`，数据件 `r01/concurrency-draft.json` 2,235 B）

原始输出（六场景逐字）：

```
S1 同键32并发   rows=1  distinct=1  miss=1  hit=31  peak=32  wallMs=140  latMaxMs=136  latMinMs=133
S2 异键32并发   rows=32 distinct=32 miss=32 hit=0   peak=32  wallMs=9    latMaxMs=5    latMinMs=1
S3 混合16+16    rows=17 distinct=17 miss=17 hit=15  peak=32  wallMs=8    latMaxMs=5    latMinMs=1
S4 显式键同串32 rows=1  distinct=1  miss=1  hit=31  peak=32  wallMs=7    latMaxMs=5    latMinMs=1
S5 跨窗同业务   rows=2  distinct=2  miss=2  hit=0   peak=32  wallMs=7    latMaxMs=4    latMinMs=0
S6 显式键同串加闸4 rows=1 distinct=1 miss=1 hit=31 peak=4   wallMs=8    latMaxMs=5    latMinMs=5
```

在飞曲线（1 ms 采样 + 5 ms 桶降采样，点数 S1=30 / S2=2 / S3=2 / S4–S6=1）：

```
S1: t=0ms inFlight=32  ->  t=134ms inFlight=1  ->  t=135ms inFlight=0
```

**S1 的 133–136 ms 不是并发退化**：同一探针进程内 S2–S6 同规模场景仅 1–5 ms。
差值来自 JVM 冷启动 + 首次 `MessageDigest.getInstance("SHA-256")` 的 Provider 初始化。
该解释写进 D51-02 文档的排坑节，禁让读者把 133 ms 读成锁竞争耗时。

镜像层判据：`ConcurrentHashMap.putIfAbsent` 的原子性给出去重终态（S1/S4 恒 1 行），
`hit` 计数与 `rows` 恒满足 `miss + hit == 32` 且 `miss == rows`（S3：17+15=32 ✓ rows=17 ✓）。

## 2. 真库层（本机 MySQL 9.7.0-commercial / ai_db / `one_ticket_draft`）

命令：`java --source 21 -cp target/classes;<deps> docs\temp_docs\D51\D51DbProbe.java`
（日志 `logs/D51/db-probe-01.log`，转录 `probe/kp21-db-exec-transcript.txt`）

原始输出（同键 32 路段，逐字）：

```
=== 4) 真库并发：同 draft_key 32 路并发 INSERT ===
  起跑同步就绪=true 收口=true 峰值在飞=32
  成功插入=1  唯一键拒绝(23000)=31  其它异常=0
    | rows_for_key | distinct_ids | created_min           | created_max           |
    | 1            | 1            | 2026-12-04 11:54:46.441 | 2026-12-04 11:54:46.441 |
  终态该键行数 = 1 -> 判定 = PASS（真库唯一约束终裁成立）

  对照组：32 个互异 key 并发 -> 应 32 行
  就绪=true 收口=true 成功=32 异常=0 库内异键行数=32 -> 判定 = PASS（异键不误吞）
```

判读：

- `成功=1 / 23000 拒绝=31 / 其它异常=0` ⇒ 拒绝**全部**由 `uk_draft_key` 触发，没有一条走成脏写。
- `created_min == created_max`（同为 11:54:46.441）⇒ 落库行唯一，不存在「几乎同时写两行」。
- 对照组 32 异键全成功 ⇒ 唯一约束**不产生误吞**，去重面严格限定在键相等时。
- 这两条合起来才是需求②的完整证据：只测同键会漏掉「约束过宽」，只测异键会漏掉「约束失效」。

## 3. 双层证据的分工（禁互洗）

| 层级 | 证明的命题 | 未证明的命题 |
|---|---|---|
| 镜像层（U3 + 探针） | 应用层「首写入 / 命中回查 / 回包携带既有 draftId」的逻辑正确，且并发下无第二行 | 不证明数据库约束真的存在（内存 Map 与 MySQL 无关） |
| 真库层（探针） | `uk_draft_key` 唯一约束在 9.7 上真实生效，32 路并发终态 1 行 | 不经过 `MybatisTicketDraftStore` 的捕获-回查代码路径 |
| 单元层（X-09/X-10，mapper 桩） | `MybatisTicketDraftStore` 捕 `DuplicateKeyException` 后回查并返回既有行；回查空则原样上抛 | 不证明约束在真库生效 |

三格互不覆盖，本代三格**各自有 PASS**；缺任何一格都不足以说「需求②已验」。

## 4. 未覆盖面（BLOCKED 项，集中列）

| 阻塞点 | 原因 | 处置选项 |
|---|---|---|
| `MybatisTicketDraftStore` 走真库的端到端并发 | 需 Spring/MyBatis 容器装配（`SqlSessionFactory` + 真实 Mapper 代理）；本代无 `@SpringBootTest` 切片，且 A-15 未建 HTTP 端点 | A 下代补 MyBatis 切片测试（用本代已建表）；B 用 `MybatisSqlSessionFactoryBean` 手搓最小 SqlSession 跑探针；C 维持现状（三层组合证据已覆盖命题本身） |
| 运行时链级墙钟峰值 | 需真发 4 次工具调用的完整模型环 | 见 `probe/kp25-chain-wall.md` §4 |

## 5. 并发测试自身的合规性

- 本代并发测试**未引入 awaitility**（H30/KP28 约束）：等待收敛由 `CountDownLatch` 起跑闸 +
  `ExecutorService` 收口完成，见 `D51DraftConcurrencyTest` 与探针。守卫 `G-15` 按代码形态判
  （`import org.awaitility` / `Awaitility\s*\.`），不排除注释——注释里出现 "awaitility" 一词即红，
  故本件措辞刻意避开该标识符（DEF-K 族陷阱，本代踩 4 次）。
