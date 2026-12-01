package com.zl.d48.tool;

import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * 契约原样装配工厂（H9/D45 R-G2：手工 inputSchema，禁 victools 反射生成，禁手抄改写）。
 *
 * <p>D45 冻结 Schema（{@code docs\evidence\D45\r01\schemas\} 四件中的 T1/T2/T3）以
 * <b>逐字节副本</b>形式置于 classpath {@code tools/}（D48 骨架代际扁平化目录，
 * 常量路径与磁盘实况一致——R03 扫描 D7 口径纠偏：旧注释误写 {@code d48/tools/}），
 * 本工厂读入原文直接喂给
 * {@link DefaultToolDefinition.Builder#inputSchema(String)}——运行时
 * {@code ToolDefinition.inputSchema()} 与 D45 原文逐字节相等（C04 断言对象）。</p>
 *
 * <p>注意：Schema 内的 {@code $id=https://zl.d45/...} 与描述文本属 D45 契约原文，
 * 按 H4「只读禁重写」保留，<b>不得</b>做代际字样替换；其历史标识语义以双文档说明。</p>
 */
public final class ToolDefinitionFactory {

    /** T1 Schema 的 classpath 资源路径（构建期逐字节复制自 D45，SHA 见协议 schemaSha256）。 */
    public static final String T1_SCHEMA_RESOURCE = "tools/get_device_status.schema.json";

    /** T1 description 逐字取 D45 tool-catalog get_device_status.description（H4 原样消费）。 */
    public static final String T1_DESCRIPTION =
            "查询当前对话会话内已收集的设备信息投影（型号/编号/故障码/发生场景/观察症状及来源标注），非设备台账。";

    /**
     * 组装 T1 ToolDefinition：name/description/inputSchema 三要素全部原样，无任何字段级重拼。
     */
    public static ToolDefinition forDeviceStatus() {
        return DefaultToolDefinition.builder()
                .name(ToolNames.GET_DEVICE_STATUS)
                .description(T1_DESCRIPTION)
                .inputSchema(rawT1Schema())
                .build();
    }

    /**
     * 读取 classpath Schema 原文（UTF-8，逐字节）。供装配与校验器共用；每次读取，无缓存副作用。
     */
    public static String rawT1Schema() {
        return readRaw(T1_SCHEMA_RESOURCE);
    }

    /** T2 Schema 的 classpath 资源路径（构建期逐字节复制自 D45，SHA 见 d48-protocol.json）。 */
    public static final String T2_SCHEMA_RESOURCE = "tools/search_fault_manual.schema.json";

    /** T2 description 逐字取 D45 tool-catalog search_fault_manual.description（H4 原样消费）。 */
    public static final String T2_DESCRIPTION =
            "在设备故障手册语料中检索故障处置条目，返回手册摘录（含文档/章节/页码溯源）。";

    /**
     * 组装 T2 ToolDefinition：三要素全部原样（KP6 裁决=FunctionToolCallback 唯一装配路径的
     * 定义面，与 T1 同法禁字段级重拼）。
     */
    public static ToolDefinition forFaultManualSearch() {
        return DefaultToolDefinition.builder()
                .name(ToolNames.SEARCH_FAULT_MANUAL)
                .description(T2_DESCRIPTION)
                .inputSchema(rawT2Schema())
                .build();
    }

    /** 读取 T2 classpath Schema 原文（UTF-8，逐字节）。 */
    public static String rawT2Schema() {
        return readRaw(T2_SCHEMA_RESOURCE);
    }

    /**
     * T3 Schema 的 classpath 资源路径（D48 R01 KP3 逐字节迁入自 D45，
     * SHA-256=82EAC28F…D9E8FF 登记于 d48-protocol.json schemaSha256）。
     * T4（query_spare_part）本轮不消费、按 D7 裁决<b>禁顺手迁入</b>。
     */
    public static final String T3_SCHEMA_RESOURCE = "tools/query_maintenance_ticket.schema.json";

    /** T3 description 逐字取 D45 tool-catalog query_maintenance_ticket.description（H4 原样消费，含「非正式工单」限定语）。 */
    public static final String T3_DESCRIPTION =
            "查询当前会话已生成的工单候选投影（结构化候选，非正式工单）。";

    /**
     * 组装 T3 ToolDefinition：三要素全部原样（与 T1/T2 同法禁字段级重拼；
     * H5=FunctionToolCallback+手工 inputSchema 唯一装配路径）。
     */
    public static ToolDefinition forMaintenanceTicketQuery() {
        return DefaultToolDefinition.builder()
                .name(ToolNames.QUERY_MAINTENANCE_TICKET)
                .description(T3_DESCRIPTION)
                .inputSchema(rawT3Schema())
                .build();
    }

    /** 读取 T3 classpath Schema 原文（UTF-8，逐字节）。 */
    public static String rawT3Schema() {
        return readRaw(T3_SCHEMA_RESOURCE);
    }

    private static String readRaw(String resource) {
        try (InputStream in = new ClassPathResource(resource).getInputStream()) {
            return StreamUtils.copyToString(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("D45 冻结 Schema 资源读取失败: " + resource, e);
        }
    }

    private ToolDefinitionFactory() {
    }
}
