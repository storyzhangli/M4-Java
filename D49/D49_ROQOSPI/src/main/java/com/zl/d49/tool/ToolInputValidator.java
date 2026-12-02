package com.zl.d49.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.zl.d49.tool.ToolDefinitionFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.TreeMap;

/**
 * 工具入参校验器（KP3 裁决落地：networknt json-schema-validator 2.0.0 现役件、
 * draft 2020-12 meta 校验真跑，闭合 D45「v1.3 结构断言器未做 meta 校验」声明缺口，零新增依赖）。
 *
 * <p>离线保证：meta schema 与 D45 契约 Schema 均由本地资源/内嵌 dialect 解析，不发起网络请求。
 * 2.0.0 API 实测形态：{@code SchemaRegistry.withDefaultDialect(SpecificationVersion)} +
 * {@code getSchema(String, InputFormat)}（内容入口）+ {@code getSchema(SchemaLocation)}（URI 入口，
 * meta 专用；字符串单参入口是内容不是 URI，探针已证）。</p>
 */
@Component
public class ToolInputValidator {

    /** draft 2020-12 官方 meta schema URI（networknt 内嵌 dialect 离线解析，探针实证）。 */
    public static final String META_SCHEMA_URI = "https://json-schema.org/draft/2020-12/schema";

    private final ObjectMapper mapper = new ObjectMapper();

    private final SchemaRegistry registry =
            SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);

    /** T1 载荷校验入口（懒加载一次；Schema 原文=classpath 逐字节副本）。 */
    private volatile Schema t1Schema;

    /** T2 载荷校验入口（DR01；与 T1 同 registry、同 draft 2020-12 语义）。 */
    private volatile Schema t2SchemaField;

    /** T3 载荷校验入口（anyOf 防全量枚举谓词约束由此 Schema 前置生效）。 */
    private volatile Schema t3SchemaField;

    /** T4 载荷校验入口（D49：required=partKeyword + faultCode pattern 全量前置）。 */
    private volatile Schema t4SchemaField;

    /** T5 载荷校验入口（D49：oneOf 二选一谓词约束的运行面强制）。 */
    private volatile Schema t5SchemaField;

    /**
     * 校验 toolInput 是否通过 T1 冻结 Schema；返回错误消息列表（空=通过）。
     * JSON 本身不可解析同样计为校验失败（INVALID_ARGS 前置，禁进执行体）。
     */
    public List<String> validateDeviceStatusInput(String inputJson) {
        try {
            JsonNode node = mapper.readTree(inputJson);
            return schema().validate(node).stream().map(Error::toString).toList();
        } catch (Exception parseFailure) {
            return List.of("toolInput 不是合法 JSON: " + parseFailure.getClass().getSimpleName());
        }
    }

    /**
     * T2 校验入口（R01）：D45 search_fault_manual 冻结 Schema（enum/pattern/minLength/
     * maxLength/topK 界/additionalProperties=false 全量生效），违规=4001 前置不进执行体（A3）。
     */
    public List<String> validateFaultManualInput(String inputJson) {
        try {
            JsonNode node = mapper.readTree(inputJson);
            return t2Schema().validate(node).stream().map(Error::toString).toList();
        } catch (Exception parseFailure) {
            return List.of("toolInput 不是合法 JSON: " + parseFailure.getClass().getSimpleName());
        }
    }

    /**
     * meta 校验（C05/C06 证据入口）：把任意 Schema 文本作为数据对照 2020-12 meta schema 校验。
     */
    public List<String> validateSchemaAgainstMeta(String schemaJson) {
        try {
            JsonNode node = mapper.readTree(schemaJson);
            Schema meta = registry.getSchema(SchemaLocation.of(META_SCHEMA_URI));
            return meta.validate(node).stream().map(Error::toString).toList();
        } catch (Exception e) {
            return List.of("meta 校验执行失败: " + e);
        }
    }

    /**
     * T3 校验入口：D45 query_maintenance_ticket 冻结 Schema（KP3 逐字节 SHA 恒等；
     * pattern/additionalProperties=false/anyOf 至少一过滤条件全量生效），违规=4001 前置
     * 不进执行体（防全量枚举=LLM06 谓词约束的运行面强制）。
     */
    public List<String> validateMaintenanceTicketInput(String inputJson) {
        try {
            JsonNode node = mapper.readTree(inputJson);
            return t3Schema().validate(node).stream().map(Error::toString).toList();
        } catch (Exception parseFailure) {
            return List.of("toolInput 不是合法 JSON: " + parseFailure.getClass().getSimpleName());
        }
    }

    /**
     * toolInput 规范化（key 排序+去空白，Jackson 树重序列化）：digest 前的稳定形态。
     */
    public String canonicalize(String inputJson) {
        try {
            JsonNode root = mapper.readTree(inputJson);
            return mapper.writeValueAsString(sortedCopy(root));
        } catch (Exception e) {
            return inputJson;
        }
    }

    private Object sortedCopy(JsonNode node) {
        if (node.isObject()) {
            TreeMap<String, Object> map = new TreeMap<>();
            node.properties().forEach(p -> map.put(p.getKey(), sortedCopy(p.getValue())));
            return map;
        }
        if (node.isArray()) {
            List<Object> list = new java.util.ArrayList<>();
            node.forEach(child -> list.add(sortedCopy(child)));
            return list;
        }
        return node.isValueNode() ? mapper.convertValue(node, Object.class) : node.textValue();
    }

    private Schema schema() {
        Schema local = t1Schema;
        if (local == null) {
            local = registry.getSchema(ToolDefinitionFactory.rawT1Schema(), InputFormat.JSON);
            t1Schema = local;
        }
        return local;
    }

    private Schema t2Schema() {
        Schema local = t2SchemaField;
        if (local == null) {
            local = registry.getSchema(ToolDefinitionFactory.rawT2Schema(), InputFormat.JSON);
            t2SchemaField = local;
        }
        return local;
    }

    private Schema t3Schema() {
        Schema local = t3SchemaField;
        if (local == null) {
            local = registry.getSchema(ToolDefinitionFactory.rawT3Schema(), InputFormat.JSON);
            t3SchemaField = local;
        }
        return local;
    }

    /**
     * T4 校验入口（D49 P2）：query_spare_part 冻结 Schema（partKeyword required+长度界、
     * faultCode pattern、additionalProperties=false 全量生效），违规=4001 前置不进执行体。
     */
    public List<String> validateSparePartInput(String inputJson) {
        try {
            JsonNode node = mapper.readTree(inputJson);
            return t4Schema().validate(node).stream().map(Error::toString).toList();
        } catch (Exception parseFailure) {
            return List.of("toolInput 不是合法 JSON: " + parseFailure.getClass().getSimpleName());
        }
    }

    /**
     * T5 校验入口（D49 P3）：query_spare_stock Schema——<b>oneOf 二选一</b>（partCode /
     * deviceModel 恰选其一）在本层即拒绝同缺同填（NEG 用例锚点），违规=4001 前置。
     */
    public List<String> validateSpareStockInput(String inputJson) {
        try {
            JsonNode node = mapper.readTree(inputJson);
            return t5Schema().validate(node).stream().map(Error::toString).toList();
        } catch (Exception parseFailure) {
            return List.of("toolInput 不是合法 JSON: " + parseFailure.getClass().getSimpleName());
        }
    }

    private Schema t4Schema() {
        Schema local = t4SchemaField;
        if (local == null) {
            local = registry.getSchema(ToolDefinitionFactory.rawT4Schema(), InputFormat.JSON);
            t4SchemaField = local;
        }
        return local;
    }

    private Schema t5Schema() {
        Schema local = t5SchemaField;
        if (local == null) {
            local = registry.getSchema(ToolDefinitionFactory.rawT5Schema(), InputFormat.JSON);
            t5SchemaField = local;
        }
        return local;
    }
}
