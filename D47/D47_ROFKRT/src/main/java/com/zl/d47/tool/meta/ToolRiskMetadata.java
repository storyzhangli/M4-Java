package com.zl.d47.tool.meta;

import java.util.List;

/**
 * 工具扩展风险元数据（D45 frameworkFact 偏差 D3 裁决落码：框架 {@code ToolMetadata} 只有
 * returnDirect()，riskLevel/sideEffect/dataOrigin/deadlineMs/allowedFields 属<b>本项目扩展
 * 元数据</b>，以自建 record 承载，禁塞框架接口签名）。
 *
 * <p>取值逐字来自 D45 {@code tool-catalog.json} T1 条目（H4 只读消费），本常量即运行面唯一载体。</p>
 *
 * @param toolName      工具名（ToolNames 常量）
 * @param riskLevel     风险级（R1/R2）
 * @param sideEffect    副作用声明（T1=NONE，全链零写库为 H3 可证事实）
 * @param dataOrigin    数据源类型（AVAILABLE/DERIVED/MISSING）
 * @param dataSource    审计数据源标签（封闭枚举字面值；T1=conversation_projection，
 *                      catalog 原文 dataSource 长句属叙事注记，机读值从 audit schema 枚举，裁决留痕协议）
 * @param deadlineMs    单工具 deadline（catalog T1=5000，≤ R1 上限 30000）
 * @param allowedFields 出参白名单（catalog 七字段，含 sourceType/origin 派生位）
 * @param authzRule     授权规则叙事（审计/文档引用用）
 */
public record ToolRiskMetadata(String toolName,
                               String riskLevel,
                               String sideEffect,
                               String dataOrigin,
                               String dataSource,
                               long deadlineMs,
                               List<String> allowedFields,
                               String authzRule) {

    /** T1 实例：D45 catalog 逐字冻结值。 */
    public static final ToolRiskMetadata T1_DEVICE_STATUS = new ToolRiskMetadata(
            "get_device_status",
            "R1",
            "NONE",
            "DERIVED",
            "conversation_projection",
            5000L,
            List.of("deviceSerial", "deviceModel", "faultCode", "occurrenceInfo",
                    "observedSymptoms", "sourceType", "origin"),
            "PermissionScope.of(AuthContext)：deviceSerial ∈ deviceScopes OR '*'，否则 DENY 4030；"
                    + "ANON/expired 在 enabled 态 Filter 层已 fail-closed");

    /** 出参白名单判定（T1-COND-1/D2：未实证字段——运行状态枚举、最后更新时间——绝不出现）。 */
    public boolean isAllowedField(String field) {
        return allowedFields.contains(field);
    }
}
