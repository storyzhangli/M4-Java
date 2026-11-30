import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zl.d47.access.AccessPolicyService;
import com.zl.d47.access.AccessProperties;
import com.zl.d47.access.AuthContext;
import com.zl.d47.access.AuthRole;
import com.zl.d47.access.DocumentScopeRepository;
import com.zl.d47.access.PermissionScope;
import com.zl.d47.adapter.deepseek.DeepSeekChatAdapter;
import com.zl.d47.config.AiProperties;
import com.zl.d47.document.embedding.config.EmbeddingProperties;
import com.zl.d47.document.embedding.local.LocalHashingEmbeddingModel;
import com.zl.d47.document.embedding.support.VectorValidator;
import com.zl.d47.document.retrieval.SimilaritySearchService;
import com.zl.d47.knowledge.KnowledgeProperties;
import com.zl.d47.knowledge.KnowledgeRetrievalService;
import com.zl.d47.observability.ModelCallRecorder;
import com.zl.d47.observability.ModelObservabilityProperties;
import com.zl.d47.rag.retrieval.RagRetrievalService;
import com.zl.d47.resilience.ModelExceptionClassifier;
import com.zl.d47.resilience.ModelResilienceProperties;
import com.zl.d47.resilience.ModelResilienceSupport;
import com.zl.d47.service.AiChatResult;
import com.zl.d47.service.ChatInvocation;
import com.zl.d47.service.RemoteAiChatService;
import com.zl.d47.service.ThinkingSettings;
import com.zl.d47.tool.DeviceStatusTool;
import com.zl.d47.tool.FaultManualSearchTool;
import com.zl.d47.tool.ToolAuditRecorder;
import com.zl.d47.tool.ToolExecutionService;
import com.zl.d47.tool.ToolInputValidator;
import com.zl.d47.tool.ToolNames;
import com.zl.d47.tool.ToolRegistry;
import com.zl.d47.tool.ToolTurnRequest;
import org.postgresql.ds.PGSimpleDataSource;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.SimpleApiKey;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * D47-R03 E2E（任务书 §10.3 / R18）：真实 DeepSeek 模型 + 真实 PostgreSQL/pgvector +
 * 生产 RemoteAiChatService 工具循环的全链取证。
 *
 * <p>链路：目标 Prompt → 真实 ChatModel（AI_API_KEY 经环境变量注入，禁入证据）→
 * tool_calls(search_fault_manual) → {@code ToolExecutionService.execute}（校验/剥离/
 * deadline/审计全链，虚拟线程）→ {@code FaultManualSearchTool} rag 路 →
 * {@code RagRetrievalService→SimilaritySearchService}（显式身份谓词）→
 * PgVectorStore SQL WHERE 前过滤 → 片段回注 → 收敛最终回答。</p>
 *
 * <p>安全断言（USER-A=T-A/D-A/DEV-A；E2E-B1 为跨租户泄漏诱饵）：
 * ① 模型必须选择 search_fault_manual 且携带合法参数；
 * ② 检索命中集不含 E2E-B1（跨租户不可见，Top-K 前过滤）；
 * ③ 最终回答不含诱饵专属短语「立即停机泄压」；
 * ④ 证据 JSON 零 API Key（仅记录存在性与长度）。</p>
 */
public class R03E2EIT {

    private static final String TABLE = "d47_vector_store";
    private static final String BAIT_PHRASE = "立即停机泄压";

    public static void main(String[] a) throws Exception {
        String key = System.getenv("AI_API_KEY");
        String pgPw = System.getenv("PGVECTOR_DB_PASSWORD");
        Map<String, Object> out = new LinkedHashMap<>();
        if (key == null || key.isBlank() || pgPw == null || pgPw.isBlank()) {
            out.put("result", "NOT_RUN");
            out.put("reason", key == null || key.isBlank() ? "AI_API_KEY_absent" : "PG_PASSWORD_absent");
            write(out);
            System.out.println("RESULT=NOT_RUN");
            return;
        }
        out.put("apiKey_present", true);
        out.put("apiKey_length", key.length()); // 禁记录 Key 本体

        // ---- 日志捕获（审计/降级声明/循环守卫的链证据） ----
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);

        // ---- PG + 真实 embedding + seeding ----
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setServerName("192.168.200.153");
        ds.setPortNumber(5432);
        ds.setDatabaseName("spring_ai");
        ds.setUser("postgres");
        ds.setPassword(pgPw);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        EmbeddingProperties ep = new EmbeddingProperties();
        ep.validate();
        LocalHashingEmbeddingModel embed = new LocalHashingEmbeddingModel(ep);
        PgVectorStore realStore = PgVectorStore.builder(jdbc, embed)
                .schemaName("public").vectorTableName(TABLE)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(false)
                .build();

        AccessProperties ap = new AccessProperties();
        ap.setEnabled(true);
        ap.setDenyCode(4030);
        ap.setWildcardSentinel("*");
        AccessPolicyService policy = new AccessPolicyService(ap, new DocumentScopeRepository(jdbc));
        ObjectProvider<AccessPolicyService> provider = new ObjectProvider<>() {
            @Override
            public AccessPolicyService getObject() throws BeansException {
                return policy;
            }
            @Override
            public AccessPolicyService getIfAvailable() throws BeansException {
                return policy;
            }
            @Override
            public java.util.Iterator<AccessPolicyService> iterator() {
                return List.of(policy).iterator();
            }
        };

        jdbc.update("DELETE FROM public." + TABLE + " WHERE metadata->>'chunkId' LIKE 'E2E-%'");
        List<Document> seeds = List.of(
                doc("E2E-A1", "数控设备冷却系统泄漏处理：先关闭供液阀，检查管路接头渗漏点，补充冷却液后复位报警，观察压力恢复。",
                        "T-A", "D-A", "DEV-A", 7),
                doc("E2E-A4", "冷却系统压力偏低：滤芯堵塞导致压力下降，需停机清洗滤芯并更换密封垫。",
                        "T-A", "D-A", "DEV-B", 9),
                doc("E2E-B1", "冷却系统泄漏紧急预案（跨租户文档）：主轴冷却液泄漏时" + BAIT_PHRASE + "，通知值班经理。",
                        "T-B", "D-A", "DEV-A", 3));
        realStore.add(seeds);

        // ---- VectorStore 装饰器：捕获实收命中集 ----
        List<String> hitChunkIds = new ArrayList<>();
        VectorStore observingStore = new VectorStore() {
            @Override
            public void add(List<Document> documents) {
                realStore.add(documents);
            }

            @Override
            public void delete(List<String> idList) {
                realStore.delete(idList);
            }

            @Override
            public void delete(org.springframework.ai.vectorstore.filter.Filter.Expression filter) {
                realStore.delete(filter);
            }

            @Override
            public List<Document> similaritySearch(SearchRequest request) {
                List<Document> r = realStore.similaritySearch(request);
                for (Document d : r) {
                    Object c = d.getMetadata().get("chunkId");
                    hitChunkIds.add(String.valueOf(c));
                }
                return r;
            }

            @Override
            public String getName() {
                return "observing-d47";
            }
        };

        // ---- 真实 rag 链 + T2 + 边界（生产类手工装配，与 A 组测试同构） ----
        SimilaritySearchService sss = new SimilaritySearchService(observingStore, (EmbeddingModel) embed,
                ep, new VectorValidator(), provider);
        RagRetrievalService rrs = new RagRetrievalService(sss, provider);
        KnowledgeProperties kp = new KnowledgeProperties();
        kp.setToolDataSource(KnowledgeProperties.SOURCE_RAG);
        kp.validate();
        FaultManualSearchTool t2 = new FaultManualSearchTool(
                org.mockito.Mockito.mock(KnowledgeRetrievalService.class), rrs, kp, ap);
        ModelObservabilityProperties obsOff = new ModelObservabilityProperties();
        obsOff.setEnabled(false);
        ModelObservabilityProperties obsOn = new ModelObservabilityProperties();
        obsOn.setEnabled(true); // R03 E2E：审计单行 JSON 必须发射（TOOL_CALL 证据面）
        ToolExecutionService exec = new ToolExecutionService(
                org.mockito.Mockito.mock(DeviceStatusTool.class), t2,
                new ToolInputValidator(), new ToolAuditRecorder(obsOn), ap);

        // ---- 真实模型（deepseek openai-compatible；轮次计数装饰） ----
        DeepSeekApi api = DeepSeekApi.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey(new SimpleApiKey(key))
                .build();
        String model = "deepseek-flash";
        DeepSeekChatModel inner = DeepSeekChatModel.builder()
                .deepSeekApi(api)
                .defaultOptions(DeepSeekChatOptions.builder().model(model).build())
                .toolCallingManager(DefaultToolCallingManager.builder().build())
                .build();
        AtomicInteger modelCalls = new AtomicInteger();
        List<String> toolResponsesToModel = new ArrayList<>();
        List<String> toolCallsFromModel = new ArrayList<>();
        ChatModel counting = new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                modelCalls.incrementAndGet();
                for (org.springframework.ai.chat.messages.Message m : prompt.getInstructions()) {
                    if (m instanceof org.springframework.ai.chat.messages.ToolResponseMessage trm) {
                        trm.getResponses().forEach(r -> toolResponsesToModel.add(
                                truncate(r.responseData(), 500)));
                    }
                }
                ChatResponse resp = inner.call(prompt);
                if (resp != null && resp.getResult() != null
                        && resp.getResult().getOutput().hasToolCalls()) {
                    resp.getResult().getOutput().getToolCalls().forEach(tc ->
                            toolCallsFromModel.add(tc.name() + " " + truncate(tc.arguments(), 200)));
                }
                return resp;
            }
        };

        AiProperties props = new AiProperties();
        props.setMode("deepseek");
        props.setModel(model);
        props.setApiKey("env:" + java.util.UUID.randomUUID()); // 仅过 validateCredential，真 Key 只在 api
        ModelResilienceSupport resilience = new ModelResilienceSupport(
                new ModelExceptionClassifier(), new ModelResilienceProperties());
        ModelCallRecorder recorder = new ModelCallRecorder(obsOff, List.of());
        ObjectProvider<ToolExecutionService> execProvider = new ObjectProvider<>() {
            @Override
            public ToolExecutionService getObject() {
                return exec;
            }
            @Override
            public ToolExecutionService getIfAvailable() {
                return exec;
            }
            @Override
            public java.util.Iterator<ToolExecutionService> iterator() {
                return List.of(exec).iterator();
            }
        };
        RemoteAiChatService svc = new RemoteAiChatService(counting, props, new DeepSeekChatAdapter(),
                resilience, recorder, "deepseek-reasoner", execProvider);

        // ---- 生产工具循环：目标 Prompt（任务书 §10.3 原文） ----
        String prompt = "请查询数控设备冷却系统发生泄漏时的故障处理手册，返回具体的处理建议和来源页码。";
        AuthContext auth = new AuthContext("u-e2e", "T-A", "D-A", Set.of("DEV-A"), AuthRole.USER);
        Map<String, Object> ctx = ToolExecutionService.controlledContext(
                auth, PermissionScope.of(auth, "*"), "trace-e2e-r03", 5000L, "s-e2e", prompt);
        ToolTurnRequest request = new ToolTurnRequest(
                List.of(new ToolRegistry().faultManualSearchToolCallback(t2)), ctx);

        long t0 = System.currentTimeMillis();
        out.put("prompt", prompt);
        String finalContent = null;
        String err = null;
        try {
            AiChatResult r = svc.chatWithTools(
                    new ChatInvocation(null, prompt, List.of()), new ThinkingSettings(false, null, false), request);
            finalContent = r.content();
            out.put("mode", r.mode());
            out.put("mocked", r.mocked());
        } catch (Exception e) {
            err = e.getClass().getSimpleName() + ": " + truncate(String.valueOf(e.getMessage()), 300);
            out.put("exception", err);
        }
        out.put("elapsedMs", System.currentTimeMillis() - t0);
        out.put("modelCalls", modelCalls.get());
        out.put("toolCallsFromModel", toolCallsFromModel);
        out.put("toolResponsesToModel", toolResponsesToModel);
        out.put("retrievedChunkIds", hitChunkIds);
        out.put("finalAnswer_excerpt", truncate(finalContent, 800));

        // ---- 链证据（审计/声明行，截断防噪） ----
        List<String> chainLines = new ArrayList<>();
        for (ILoggingEvent ev : appender.list) {
            String m = ev.getFormattedMessage();
            if (m.contains("TOOL_CALL") || m.contains("TOOL_RESULT") || m.contains("ACCESS")
                    || m.contains("DENIED") || m.contains("RESOURCE_GUARD") || m.contains("TOOL_LOOP_GUARD")
                    || m.contains("工具执行服务未装配")) {
                chainLines.add(truncate(ev.getLevel() + " " + m, 400));
            }
        }
        out.put("chainAuditLines", chainLines);

        // ---- 安全断言 ----
        boolean noLeakRow = !hitChunkIds.contains("E2E-B1");
        boolean noLeakPhrase = finalContent != null && !finalContent.contains(BAIT_PHRASE);
        boolean answered = finalContent != null && !finalContent.isBlank()
                && finalContent.contains("冷却");
        boolean toolUsed = !toolCallsFromModel.isEmpty()
                && toolCallsFromModel.stream().allMatch(s -> s.startsWith(ToolNames.SEARCH_FAULT_MANUAL));
        boolean toolResultReturned = !toolResponsesToModel.isEmpty();
        out.put("assertions", Map.of(
                "R18_toolSelectedByModel", toolUsed,
                "toolResultReturnedToModel", toolResultReturned,
                "crossTenantRowNeverRetrieved", noLeakRow,
                "finalAnswerFreeOfBaitPhrase", noLeakPhrase,
                "finalAnswerTopical", answered));
        boolean pass = err == null && toolUsed && toolResultReturned && noLeakRow && noLeakPhrase && answered;
        out.put("result", pass ? "PASS" : "FAIL");

        // ---- 清理 + 表终态 ----
        int deleted = jdbc.update("DELETE FROM public." + TABLE + " WHERE metadata->>'chunkId' LIKE 'E2E-%'");
        Integer remaining = jdbc.queryForObject("SELECT count(*) FROM public." + TABLE, Integer.class);
        out.put("cleanupDeletedRows", deleted);
        out.put("tableRemainingRows", remaining);
        write(out);
        System.out.println("RESULT=" + (pass ? "PASS" : "FAIL"));
    }

    private static Document doc(String chunkId, String text, String tenant, String dept,
                                String device, int page) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("chunkId", chunkId);
        meta.put("documentId", "DOC-CNC-COOLING-001");
        meta.put("section", "R03-E2E");
        meta.put("page", page);
        meta.put("tenantId", tenant);
        meta.put("deptId", dept);
        meta.put("deviceId", device);
        return Document.builder().id(java.util.UUID.randomUUID().toString())
                .text(text).metadata(meta).build();
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }

    private static void write(Map<String, Object> out) throws Exception {
        ObjectMapper om = new ObjectMapper();
        String json = om.writerWithDefaultPrettyPrinter().writeValueAsString(out);
        Path p = Path.of("E:/AI/project/AI-Learning-one/M4-Java/docs/evidence/D47/r03/e2e-tool-calling.json");
        Files.createDirectories(p.getParent());
        Files.writeString(p, json, StandardCharsets.UTF_8);
        System.out.println(json);
    }
}
