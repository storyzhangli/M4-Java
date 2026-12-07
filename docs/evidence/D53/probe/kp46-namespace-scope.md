# KP46 配置取值限定命名空间作用域（D53）

- 取证件：`src/main/resources/application.yml`（唯一数据源口径，环境变量缺失即取冒号后默认值）
- 动因：D52 R18b 曾因不限定块作用域，把 prompt-cache 的 `ttl-seconds: 1800` 当成工具链级值，得出假恒等。

## 1. `app.tool` 块内实际键行（逐行原文，含行号）

  - L258 `t3:`
  - L259 `enabled: ${D53_TOOL_T3_ENABLED:false}`
  - L260 `t4:`
  - L261 `enabled: ${TOOL_T4_ENABLED:false}`
  - L262 `t5:`
  - L263 `enabled: ${TOOL_T5_ENABLED:false}`
  - L264 `# ------------------------------------------------------------------`
  - L265 `# H17/H18 新增：并发在飞上限与链级工具墙钟预算（ 两个真实缺口的配置注入面）。`
  - L266 `# 键名按 H12 命名令**不带代际号**；缺省值唯一真值源在代码常量，此处只做注入与覆盖。`
  - L267 `#   max-inflight      缺省 4 = maxToolCallsPerTurn 同源（禁在本文件另立第二个数字，H16）。`
  - L268 `#   max-wall-ms       链级工具墙钟总额，由 D45 冻结参数推导：`
  - L269 `#                     totalDeadline 60000 − modelTurnReservedMs 30000 = 30000 可用，`
  - L270 `#                     可达最坏组合 3*R2(8000) + 1*R1(5000) = 29000，故取 29000（对 60000 余 1000，H18）。`
  - L271 `#   max-wall-ms=0     语义为「链级闸不启用」，保持上一代行为恒等——非「预算 0 全拒」。`
  - L272 `# ------------------------------------------------------------------`
  - L273 `concurrency:`
  - L274 `max-inflight: ${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}`
  - L275 `chain:`
  - L276 `max-wall-ms: ${TOOL_CHAIN_MAX_WALL_MS:29000}`

## 2. 同名/近名键在全文件的分布（证明「不限定块就会抓错」）

  - L74 `ttl-seconds: ${PROMPT_CACHE_TTL_SECONDS:1800}`
  - L75 `null-ttl-seconds: ${PROMPT_CACHE_NULL_TTL_SECONDS:60}`
  - L82 `ttl-seconds: ${CONV_TTL_SECONDS:1800}`
  - L267 `#   max-inflight      缺省 4 = maxToolCallsPerTurn 同源（禁在本文件另立第二个数字，H16）。`
  - L268 `#   max-wall-ms       链级工具墙钟总额，由 D45 冻结参数推导：`
  - L271 `#   max-wall-ms=0     语义为「链级闸不启用」，保持上一代行为恒等——非「预算 0 全拒」。`
  - L274 `max-inflight: ${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}`
  - L276 `max-wall-ms: ${TOOL_CHAIN_MAX_WALL_MS:29000}`
  - L289 `# ttl-seconds：待裁决草稿的可裁决时长，过期为读时派生态、不落库（禁在此之外再存一份数字）`
  - L296 `ttl-seconds: ${TICKET_APPROVAL_TTL_SECONDS:86400}`

## 3. 判定

- 链级预算取值路径：`app.tool.chain.max-wall-ms` = `${TOOL_CHAIN_MAX_WALL_MS:29000}`，命中行见上。
- 在飞许可取值路径：`app.tool.concurrency.max-inflight` = `${TOOL_CONCURRENCY_MAX_IN_FLIGHT:4}`。
- 本代全部断言均经 `Environment.getProperty("app.tool.*")` 全限定键读取（U1 DG-04 / U6 CTS-02、CTS-03），无一处按叶键名 `max-wall-ms` 模糊查找。
- 结果：**PASS**（作用域已限定，抓错命名空间的路径被测试写法本身封死）。
