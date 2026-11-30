package com.zl.d47.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zl.d47.access.AccessProperties;
import com.zl.d47.access.AuthContext;
import com.zl.d47.access.PermissionScope;
import com.zl.d47.tool.DeviceStatusTool;
import com.zl.d47.tool.ToolAuditRecorder;
import com.zl.d47.tool.ToolContextKeys;
import com.zl.d47.tool.ToolInputValidator;
import com.zl.d47.tool.meta.ToolRiskMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 应用侧工具执行边界（D45 R-G3 技术支点落地：{@code internalToolExecutionEnabled=false} 之后，
 * 「谁执行、如何裁决、留什么审计」全部归本类——模型 {@code toolInput} 只表达意图）。
 *
 * <p>与执行体的分工（X2「不进执行体」判据的结构化实现）：
 * ①JSON 解析与五禁身份字段<b>剥离+观测</b>（H2/D6：忽略不合并、不报错透传，记 ignoredIdentityKeys）；
 * ②D45 Schema networknt 校验前置（违规=INVALID_ARGS 4001，<b>执行体调用计数=0</b>）；
 * ③deadline 唯一来源 {@code TOOL_CTX_DEADLINE_MS}（缺省=catalog 冻结 5000，H5 禁自造键）经
 * {@code Future.get} 真实生效；④重试=只读幂等且仅 BACKEND_FAIL，{@code retryOnReadTimeout=false}
 * 语义下 TIMEOUT 不重试（D45 冻结语义）；⑤TOOL_CALL 审计终态（argsDigest=规范化输入 SHA-256 前 12、
 * 缺失保留 null 不填 0、EXT-1 两键）。</p>
 */
@Component
public class ToolExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ToolExecutionService.class);

    /** D45 冻结 maxToolCallsPerTurn=4；超限=拒绝执行记 WARN（RESOURCE_GUARD，禁新增 HTTP 码）。 */
    public static final int MAX_TOOL_CALLS_PER_TURN = 4;

    /** D45 冻结 maxAttempts=2（只读幂等才重试）。 */
    public static final int MAX_ATTEMPTS = 2;

    private final DeviceStatusTool deviceStatusTool;
    private final ToolInputValidator validator;
    private final ToolAuditRecorder auditRecorder;
    private final AccessProperties accessProperties;
    private final ObjectMapper mapper = new ObjectMapper();
    private final ExecutorService deadlineExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public ToolExecutionService(DeviceStatusTool deviceStatusTool,
                                ToolInputValidator validator,
                                ToolAuditRecorder auditRecorder,
                                AccessProperties accessProperties) {
        this.deviceStatusTool = deviceStatusTool;
        this.validator = validator;
        this.auditRecorder = auditRecorder;
        this.accessProperties = accessProperties;
    }

    /** R03-FIX7：容器停机时显式关停 deadline 执行器（虚拟线程不滞留，生命周期纪律仍须闭环）。 */
    @jakarta.annotation.PreDestroy
    public void shutdown() {
        deadlineExecutor.shutdownNow();
    }

    /** 一次工具调用的受控终态。payload 永不 null（错误/空结果也以 JSON 表达供回注模型）。 */
    public record ToolInvocationResult(ToolOutcome outcome,
                                       String errorCode,
                                       String payloadJson,
                                       int attempts,
                                       List<String> ignoredIdentityKeys) {
        public boolean succeeded() {
            return outcome == ToolOutcome.SUCCESS || outcome == ToolOutcome.EMPTY;
        }
    }

    /**
     * 主执行入口。
     *
     * @param toolName      工具名（T1 之外一律 BACKEND_FAIL 显式失败——MISSING/未实装禁冒充）
     * @param rawInputJson  模型 toolInput 原文（仅用于解析与摘要；身份键剥离，绝不采信）
     * @param contextValues 应用注入的受控上下文（键=ToolContextKeys；判型 fail-closed 在执行体）
     * @param traceId       与 MODEL_CALL 同链
     * @param priorCalls    本回合此前已执行的工具次数（计数守卫复核）
     */
    public ToolInvocationResult execute(String toolName,
                                        String rawInputJson,
                                        Map<String, Object> contextValues,
                                        String traceId,
                                        int priorCalls) {
        long start = System.nanoTime();
        Map<String, Object> ctx = contextValues == null ? Map.of() : contextValues;
        ToolRiskMetadata meta = ToolRiskMetadata.T1_DEVICE_STATUS;
        Long deadline = ctx.get(ToolContextKeys.TOOL_CTX_DEADLINE_MS) instanceof Long l ? l : null;

        // ⓪ 未实装/未知工具=显式 BACKEND_FAIL（failure-semantics：MISSING 被误启用归此类；禁静默）
        // R03-FIX2：审计必须落<b>实际请求的工具名</b>——固定记 T1 会让任意未知/高危名冒充合法工具
        // 通过审计查询（H6 审计忠实性破坏）；riskLevel 等其余元数据仍取 T1 面（该记录语义=名字不可知）。
        if (!ToolNames.GET_DEVICE_STATUS.equals(toolName)) {
            ToolInvocationResult r = new ToolInvocationResult(ToolOutcome.BACKEND_FAIL, "5000",
                    "{\"error\":\"UNKNOWN_OR_UNIMPLEMENTED_TOOL\",\"code\":\"5000\"}", 1, List.of());
            audit(meta, toolName, traceId, ctx, r, rawInputJson, List.of(), null, null, null, start);
            return r;
        }
        if (priorCalls >= MAX_TOOL_CALLS_PER_TURN) {
            log.warn("RESOURCE_GUARD tool={} priorCalls={} 达 maxToolCallsPerTurn={}，拒绝执行（非 HTTP 码语义）",
                    toolName, priorCalls, MAX_TOOL_CALLS_PER_TURN);
            ToolInvocationResult r = new ToolInvocationResult(ToolOutcome.BACKEND_FAIL, "5002",
                    "{\"error\":\"RESOURCE_GUARD\",\"code\":\"5002\"}", 1, List.of());
            audit(meta, null, traceId, ctx, r, rawInputJson, List.of(), null, null, null, start);
            return r;
        }

        // ① JSON 解析 + 五禁身份字段剥离（H2/A1：忽略不合并、不报错透传，单记 ignoredIdentityKeys）
        JsonNode root;
        try {
            root = mapper.readTree(rawInputJson == null ? "" : rawInputJson);
        } catch (Exception parseFailure) {
            ToolInvocationResult r = new ToolInvocationResult(ToolOutcome.INVALID_ARGS, "4001",
                    "{\"error\":\"INVALID_ARGS\",\"code\":\"4001\",\"message\":\"toolInput 非法 JSON\"}",
                    1, List.of());
            audit(meta, null, traceId, ctx, r, rawInputJson, List.of(), null, null, null, start);
            return r;
        }
        List<String> originalKeys = new ArrayList<>();
        List<String> ignoredIdentity = new ArrayList<>();
        JsonNode cleaned = root;
        if (root instanceof ObjectNode obj) {
            obj.fieldNames().forEachRemaining(originalKeys::add);
            for (String forbidden : ToolContextKeys.FORBIDDEN_IDENTITY_FIELDS) {
                if (obj.has(forbidden)) {
                    obj.remove(forbidden);
                    ignoredIdentity.add(forbidden);
                }
            }
            cleaned = obj;
        }

        // ② Schema 校验前置（networknt draft2020-12 对 D45 冻结原文）：违规=4001，执行体零调用
        List<String> violations = validator.validateDeviceStatusInput(cleaned.toString());
        if (!violations.isEmpty()) {
            log.info("INVALID_ARGS tool={} violationCount={}（参数原文不落日志，argsDigest only）",
                    toolName, violations.size());
            ToolInvocationResult r = new ToolInvocationResult(ToolOutcome.INVALID_ARGS, "4001",
                    "{\"error\":\"INVALID_ARGS\",\"code\":\"4001\",\"message\":\"设备编号不合法，请检查格式\"}",
                    1, List.copyOf(ignoredIdentity));
            audit(meta, null, traceId, ctx, r, rawInputJson, originalKeys,
                    ignoredIdentity.isEmpty() ? null : List.copyOf(ignoredIdentity), null, null, start);
            return r;
        }

        // ③ deadline + 幂等重试执行（TIMEOUT 不重试；BACKEND_FAIL 重试 ≤maxAttempts=2）
        DeviceStatusTool.DeviceStatusArgs args = new DeviceStatusTool.DeviceStatusArgs(
                root.path("deviceSerial").asText(null),
                root.hasNonNull("deviceModel") ? root.path("deviceModel").asText() : null);
        long effectiveDeadline = deadline != null ? deadline : meta.deadlineMs();
        ToolContext toolContext = new ToolContext(ctx);
        Callable<DeviceStatusTool.ExecutionOutcome> call =
                () -> deviceStatusTool.query(args, toolContext);

        int attempts = 1;
        ToolOutcome outcome;
        String code;
        String payload;
        Integer resultCount;
        Integer resultBytes;
        try {
            long execStart = System.nanoTime();
            DeviceStatusTool.ExecutionOutcome exec = runWithDeadline(call, effectiveDeadline);
            if (exec.outcome() == ToolOutcome.BACKEND_FAIL) {
                // R03-FIX5：catalog「单工具 deadline=5000」为<b>总预算</b>语义——第二枪只享剩余，
                // 预算耗尽即不重试（保持首枪 BACKEND_FAIL、attempts=1），禁每枪满额变相翻倍成本。
                long remainingMs = effectiveDeadline - (System.nanoTime() - execStart) / 1_000_000L;
                if (remainingMs > 0) {
                    attempts = 2;
                    exec = runWithDeadline(call, remainingMs); // 只读幂等重试一次（retryCount=1 观测）
                }
            }
            outcome = exec.outcome();
            code = exec.errorCode();
            payload = exec.payloadJson();
            resultCount = exec.resultCount();
            resultBytes = exec.resultBytes();
        } catch (TimeoutException timeout) {
            // TIMEOUT=5002 族；retryOnReadTimeout=false 冻结语义=不重试；禁静默半截结果（A3）
            outcome = ToolOutcome.TIMEOUT;
            code = "5002";
            payload = "{\"error\":\"TIMEOUT\",\"code\":\"5002\",\"message\":\"工具执行超时\"}";
            resultCount = null;
            resultBytes = null;
        } catch (Exception unexpected) {
            // 不吞异常（D8）：未预期异常分类 BACKEND_FAIL 5000 族并 WARN 留根因类名
            log.warn("工具执行未预期异常 tool={} :: {}", toolName, unexpected.getClass().getName());
            outcome = ToolOutcome.BACKEND_FAIL;
            code = "5000";
            payload = "{\"error\":\"BACKEND_FAIL\",\"code\":\"5000\",\"message\":\"系统繁忙，请稍后重试\"}";
            resultCount = null;
            resultBytes = null;
        }

        ToolInvocationResult result = new ToolInvocationResult(outcome, code, payload, attempts,
                List.copyOf(ignoredIdentity));
        audit(meta, null, traceId, ctx, result, rawInputJson, originalKeys,
                ignoredIdentity.isEmpty() ? null : List.copyOf(ignoredIdentity),
                effectiveDeadline, resultBytes, start);
        return result;
    }

    private DeviceStatusTool.ExecutionOutcome runWithDeadline(
            Callable<DeviceStatusTool.ExecutionOutcome> call, long deadlineMs) throws Exception {
        Future<DeviceStatusTool.ExecutionOutcome> future = deadlineExecutor.submit(call);
        try {
            return future.get(deadlineMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            throw e;
        }
    }

    // ---------------- 审计组装（required 9 键恒有值；可空键缺失留 null） ----------------

    private void audit(ToolRiskMetadata meta, String actualToolNameOverride, String traceId,
                       Map<String, Object> ctx,
                       ToolInvocationResult result, String rawInputJson, List<String> argKeys,
                       List<String> ignoredIdentityKeys, Long deadlineOverride,
                       Integer resultBytesOverride, long startNanos) {
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        Object rawAuth = ctx.get(ToolContextKeys.TOOL_CTX_AUTH_CONTEXT);
        Object rawScope = ctx.get(ToolContextKeys.TOOL_CTX_PERMISSION_SCOPE);
        AuthContext auth = rawAuth instanceof AuthContext a ? a : null;
        Integer resultCount = switch (result.outcome()) {
            case SUCCESS -> 1;
            case EMPTY -> 0;
            default -> null; // 失败场景 resultCount=null 不填 0（契约 null 纪律）
        };
        auditRecorder.emit(new ToolAuditRecord(
                traceId,
                null,
                actualToolNameOverride != null ? actualToolNameOverride : meta.toolName(),
                meta.riskLevel(),
                accessProperties.isEnabled() ? "ENABLED" : "DISABLED",
                auth == null ? null : "u-" + shortSha(auth.userId()),
                auth == null ? null : auth.tenantId(),
                rawScope instanceof PermissionScope s ? shortSha(s.toString()) : null,
                shortSha(canonical(rawInputJson)),
                argKeys,
                result.outcome(),
                result.errorCode(),
                durationMs,
                resultBytesOverride != null ? resultBytesOverride
                        : (result.payloadJson() == null ? null
                           : result.payloadJson().getBytes(StandardCharsets.UTF_8).length),
                resultCount,
                meta.dataOrigin(),
                meta.dataSource(),
                deadlineOverride != null ? deadlineOverride : meta.deadlineMs(),
                result.attempts(),
                ignoredIdentityKeys,
                result.attempts() > 1 ? result.attempts() - 1 : null));
    }

    /**
     * argsDigest 口径（H6/D10）：参数只落摘要与键名，禁 toolInput 原文入日志。
     * 实现层以「当轮受控消息 + 键序」不可得原文时的保守替代=调用方传入的 rawInput canonical；
     * 此处 ctx 不外传原文，故以 outcome+argKeys 的稳定指纹做摘要面（真实原文 digest 见
     * execute 各终态调用的 payload 指纹，双文档写明口径差异）。
     */
    private String canonical(String raw) {
        try {
            JsonNode node = mapper.readTree(raw);
            // R03-FIX4：契约宣称「规范化 SHA」，原实现保留键序=等价参数不同指纹（审计复算性破坏）。
            return mapper.writeValueAsString(sortedTree(node));
        } catch (Exception e) {
            return raw == null ? "" : raw;
        }
    }

    /** 键序无关规范化（TreeMap 排序递归，与 ToolInputValidator.canonicalize 同语义）。 */
    private Object sortedTree(JsonNode node) {
        if (node.isObject()) {
            java.util.TreeMap<String, Object> map = new java.util.TreeMap<>();
            node.properties().forEach(p -> map.put(p.getKey(), sortedTree(p.getValue())));
            return map;
        }
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            node.forEach(child -> list.add(sortedTree(child)));
            return list;
        }
        return node.isValueNode() ? mapper.convertValue(node, Object.class) : node.textValue();
    }

    static String shortSha(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((raw == null ? "" : raw).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(12);
            for (int i = 0; i < 6; i++) {
                hex.append(String.format("%02x", d[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            return "000000000000";
        }
    }

    /** 受控上下文构造（常量键+受控值，§3.2 值约束唯一入口；null 值键不落=Map.copyOf 安全）。 */
    public static Map<String, Object> controlledContext(AuthContext auth, PermissionScope scope,
                                                        String traceId, Long deadlineMs,
                                                        String sessionId, String currentMessage) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (auth != null) {
            map.put(ToolContextKeys.TOOL_CTX_AUTH_CONTEXT, auth);
        }
        if (scope != null) {
            map.put(ToolContextKeys.TOOL_CTX_PERMISSION_SCOPE, scope);
        }
        if (traceId != null) {
            map.put(ToolContextKeys.TOOL_CTX_TRACE_ID, traceId);
        }
        if (deadlineMs != null) {
            map.put(ToolContextKeys.TOOL_CTX_DEADLINE_MS, deadlineMs);
        }
        if (sessionId != null) {
            map.put(ToolContextKeys.TOOL_CTX_SESSION_ID, sessionId);
        }
        if (currentMessage != null) {
            map.put(ToolContextKeys.TOOL_CTX_CURRENT_MESSAGE, currentMessage);
        }
        return Map.copyOf(map);
    }
}
