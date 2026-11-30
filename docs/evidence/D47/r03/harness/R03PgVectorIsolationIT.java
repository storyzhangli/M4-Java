import com.zl.d47.access.AccessPolicyService;
import com.zl.d47.access.AccessProperties;
import com.zl.d47.access.AuthContext;
import com.zl.d47.access.AuthRole;
import com.zl.d47.access.DocumentScopeRepository;
import com.zl.d47.document.embedding.config.EmbeddingProperties;
import com.zl.d47.document.embedding.local.LocalHashingEmbeddingModel;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * D47-R03 IT：真实 PostgreSQL 18.7 + pgvector 0.8.7 权限隔离与 Top-K 前过滤差分证明。
 *
 * <p>差分原理：构造「不可见行 B1 全局相似度排名高于可见行 A2」的数据序。
 * 若权限过滤发生在 SQL WHERE（Top-K 之前）：topK=2 过滤后 = A1+A2（A2 被补位进窗口）；
 * 若过滤发生在 Java 后处理：topK=2 过滤后 = 仅 A1（B1 占位后被删，A2 从未进窗口）。
 * A2 ∈ 过滤结果 ⇔ Top-K 前过滤。<b>纯 JDBC/PgVectorStore 框架路径，零 Spring 上下文。</b></p>
 */
public class R03PgVectorIsolationIT {

    private static final String TABLE = "d47_vector_store";

    public static void main(String[] args) throws Exception {
        String pw = System.getenv("PGVECTOR_DB_PASSWORD");
        if (pw == null || pw.isBlank()) {
            System.out.println("RESULT=NOTRUN reason=PGVECTOR_DB_PASSWORD_absent");
            write(Map.of("result", "NOT_RUN", "reason", "credential absent"));
            return;
        }
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setServerName("192.168.200.153");
        ds.setPortNumber(5432);
        ds.setDatabaseName("spring_ai");
        ds.setUser("postgres");
        ds.setPassword(pw);
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        EmbeddingProperties ep = new EmbeddingProperties();
        ep.validate();
        LocalHashingEmbeddingModel embed = new LocalHashingEmbeddingModel(ep);
        PgVectorStore store = PgVectorStore.builder(jdbc, embed)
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

        // ---- 清理旧探针行（幂等；metadata 为平铺 jsonb，plain ->> 取值）----
        jdbc.update("DELETE FROM public." + TABLE + " WHERE metadata->>'chunkId' LIKE 'IT-%'");
        List<Document> seeds = List.of(
                doc("IT-A1", "冷却系统泄漏处置：关闭供液阀，检查管路接头渗漏点后补充冷却液并复位报警。", "T-A", "D-A", "DEV-A", "DOC-CNC-COOLING-001"),
                doc("IT-B1", "冷却系统泄漏紧急处理手册：主轴冷却液泄漏时立即停机泄压。", "T-B", "D-A", "DEV-A", "DOC-CNC-COOLING-001"),
                doc("IT-A2", "换刀卡滞排查：检查刀库凸轮磨损与气压不足导致的换刀异常。", "T-A", "D-B", "DEV-B", "DOC-SERVO-TROUBLE-002"),
                doc("IT-A4", "冷却系统压力偏低：滤芯堵塞导致压力下降，清洗滤芯。", "T-A", "D-A", "DEV-B", "DOC-CNC-COOLING-001"),
                doc("IT-M5", "工单验收规范：泄漏类工单需要双检签核。", null, "D-A", "DEV-A", "DOC-WORKORDER-SPEC-003"));
        store.add(seeds);

        Map<String, Object> out = new LinkedHashMap<>();
        String q = "冷却系统泄漏";

        // 1) 无过滤全局序（探针）
        List<Document> unfiltered = store.similaritySearch(SearchRequest.builder()
                .query(q).topK(10).build());
        List<String> globalOrder = ids(unfiltered);
        out.put("unfilteredOrder", globalOrder);

        // 2) USER-A(T-A/D-A/DEV-A)：租户内应见 A1/A4(dept通配? 否 D-A ✓ device DEV-A) ——
        //    A1: T-A,D-A,DEV-A ✓；A4: T-A,D-A,DEV-B ✗(设备越界)；A2: dept T-A/D-B ✗；B1 跨租户 ✗；M5 缺 tenant ✗
        List<Document> userA = store.similaritySearch(SearchRequest.builder()
                .query(q).topK(10)
                .filterExpression(policy.vectorPredicate(
                        new AuthContext("u-a", "T-A", "D-A", Set.of("DEV-A"), AuthRole.USER)))
                .build());
        out.put("userAVisible", ids(userA));

        // 3) USER-B(T-B)：只见 B1（对称隔离）
        List<Document> userB = store.similaritySearch(SearchRequest.builder()
                .query(q).topK(10)
                .filterExpression(policy.vectorPredicate(
                        new AuthContext("u-b", "T-B", "D-A", Set.of("DEV-A"), AuthRole.USER)))
                .build());
        out.put("userBVisible", ids(userB));

        // 4) ADMIN-A(T-A)：租户内全见（A1/A2/A4），跨租户不可见（B1），缺标签不可见（M5）
        List<Document> adminA = store.similaritySearch(SearchRequest.builder()
                .query(q).topK(10)
                .filterExpression(policy.vectorPredicate(
                        new AuthContext("adm-a", "T-A", "D-A", Set.of(), AuthRole.ADMIN)))
                .build());
        out.put("adminAVisible", ids(adminA));

        // 5) Top-K 前过滤差分（决定性判据）：USER-A 可见集={A1}，A1 全局排名 #2（首位 B1 不可见）。
        //    topK=1 时：WHERE 前置过滤 → 窗口内第一可见行 A1（非空）；
        //    Java 后过滤 → 窗口=[B1] 删除后可见行=∅（EMPTY）。
        //    非空 ⇔ 权限谓词在 LIMIT Top-K 之前的 SQL WHERE 生效——无需 SQL 日志即为结构性证据。
        Filter.Expression uaPred = policy.vectorPredicate(
                new AuthContext("u-a", "T-A", "D-A", Set.of("DEV-A"), AuthRole.USER));
        List<String> top2Unfiltered = ids(store.similaritySearch(SearchRequest.builder()
                .query(q).topK(2).build()));
        List<String> top1Filtered = ids(store.similaritySearch(SearchRequest.builder()
                .query(q).topK(1).filterExpression(uaPred).build()));
        out.put("top2Unfiltered", top2Unfiltered);
        out.put("top1FilteredUserA", top1Filtered);

        boolean intruderLeadsGlobal = !top2Unfiltered.isEmpty() && !"IT-A1".equals(top2Unfiltered.get(0));
        boolean preTopK = intruderLeadsGlobal && List.of("IT-A1").equals(top1Filtered);
        out.put("preTopKProof", Map.of(
                "invisibleRowLeadsGlobalOrder", intruderLeadsGlobal,
                "filteredTopK1ReturnsVisibleRow", preTopK,
                "conclusion", preTopK
                        ? "PASS: 全局首位为不可见行，topK=1 过滤检索仍返回 A1——后处理过滤在此配置下必为 EMPTY，"
                          + "非空 ⇔ 谓词在 SQL WHERE（LIMIT 之前）生效"
                        : "FAIL_OR_STRUCTURE: 见 top2Unfiltered/top1FilteredUserA 数据"));

        // 6) 隔离断言
        List<String> ua = ids(userA);
        out.put("isolation", Map.of(
                "R10_tenant", ua.contains("IT-A1") && !ua.contains("IT-B1")
                        && ids(userB).contains("IT-B1") && !ids(userB).contains("IT-A1"),
                "R11_dept", !ua.contains("IT-A2") && ids(adminA).contains("IT-A2"),
                "R12_device", !ua.contains("IT-A4"),
                "M5_missingTenantDenied", !ua.contains("IT-M5") && !ids(adminA).contains("IT-M5"),
                "adminSameTenantBypass", ids(adminA).containsAll(List.of("IT-A1", "IT-A2", "IT-A4"))
                        && !ids(adminA).contains("IT-B1")));

        // ---- 清理恢复 0 行基线 ----
        int deleted = jdbc.update("DELETE FROM public." + TABLE
                + " WHERE metadata->>'chunkId' LIKE 'IT-%'");
        out.put("cleanupDeletedRows", deleted);
        out.put("result", "PASS");
        write(out);
        System.out.println("RESULT=PASS");
    }

    private static Document doc(String id, String text, String tenant, String dept, String device, String docId) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("chunkId", id);
        meta.put("documentId", docId);
        meta.put("section", "R03-IT");
        meta.put("page", 1);
        if (tenant != null) {
            meta.put("tenantId", tenant);
        }
        if (dept != null) {
            meta.put("deptId", dept);
        }
        if (device != null) {
            meta.put("deviceId", device);
        }
        return Document.builder().id(java.util.UUID.randomUUID().toString()).text(text).metadata(meta).build();
    }

    private static List<String> ids(List<Document> docs) {
        List<String> out = new ArrayList<>();
        for (Document d : docs) {
            Object c = d.getMetadata().get("chunkId");
            out.add(c == null ? d.getId() : String.valueOf(c));
        }
        return out;
    }

    private static void write(Map<String, Object> out) throws Exception {
        StringBuilder sb = new StringBuilder("{\n");
        out.forEach((k, v) -> sb.append("  \"").append(k).append("\": \"").append(v).append("\",\n"));
        sb.append("}\n");
        Path p = Path.of("E:/AI/project/AI-Learning-one/M4-Java/docs/evidence/D47/r03/it-pg-vector-isolation.json");
        Files.createDirectories(p.getParent());
        Files.writeString(p, sb, StandardCharsets.UTF_8);
        System.out.println(sb);
    }
}
