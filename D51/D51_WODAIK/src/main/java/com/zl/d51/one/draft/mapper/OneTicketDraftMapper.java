package com.zl.d51.one.draft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zl.d51.one.draft.po.OneTicketDraftPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 工单草稿 Mapper（D51；本代唯一业务写面，作用域限 {@code one_ticket_draft} 单表）。
 *
 * <p>全仓零业务写红线（既有硬契约，编号不在本代作用域内引用）经 <b>D51 任务书 A-10 授权</b>
 * 在本表内例外，
 * 例外范围仅此表、仅此一处；{@code INSERT INTO maintenance_ticket} 全仓须恒 0 命中（H26）。</p>
 */
@Mapper
public interface OneTicketDraftMapper extends BaseMapper<OneTicketDraftPO> {

    /**
     * 按幂等键回读（<b>H28</b> 并发败方回查路径）。
     *
     * <p>刻意用原生 {@code @Select} 而非 {@code QueryWrapper}：回查发生在
     * {@code DuplicateKeyException} 之后，须是最短、最确定的一条语句，
     * 不依赖任何条件拼接分支。</p>
     */
    @Select("SELECT * FROM one_ticket_draft WHERE draft_key = #{draftKey} LIMIT 1")
    OneTicketDraftPO selectByKey(@Param("draftKey") String draftKey);

    /** 台账行数（并发测试终态断言：N 路并发后恒 1）。 */
    @Select("SELECT COUNT(*) FROM one_ticket_draft WHERE draft_key = #{draftKey}")
    long countByKey(@Param("draftKey") String draftKey);
}