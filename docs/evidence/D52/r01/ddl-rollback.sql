-- =============================================================================
-- D52 审批审计建表回滚件（与 schema-one-ticket-approval-audit.sql 成对交付）
-- 生成时间：2026-12-05 19:30:02
--
-- 用途：撤销 A-17 授权范围内的两项库面变更，回到骨架轮库状态。
-- 前置：本件执行前 one_ticket_approval_audit 应仅有取证期写入的行；
--       若生产已积累裁决凭证，DROP 将不可逆地销毁权责记录，须先备份。
--
-- 顺序敏感：第 2 步的列注释回写依赖第 1 步不报错——注释与表无引用关系，
--       但为保持「一次回滚=一次可复核动作」，仍按库面→元数据顺序执行。
-- =============================================================================

-- 1. 撤销建表（A-17 的 CREATE TABLE 侧）
DROP TABLE IF EXISTS one_ticket_approval_audit;

-- 2. 回写草稿状态列注释至骨架轮原文（A-17 的 ALTER 侧）
--    before 原文取证自 docs/evidence/D52/r01/ddl-exec-log.txt L60
ALTER TABLE one_ticket_draft MODIFY COLUMN draft_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_APPROVAL' COMMENT '草稿状态：本代封闭单值（H26），禁出现 APPROVED / FORMAL 等值';

-- 3. 复核（执行后应返回 0 行 / 注释含「本代封闭单值」）
SELECT COUNT(*) AS audit_table_rows FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = 'one_ticket_approval_audit';
SELECT COLUMN_COMMENT FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'one_ticket_draft' AND column_name = 'draft_status';

-- 注意：回滚库面不等于回滚代码。TicketApprovalService 的 CAS 写路径与只追加审计面
--       仍会在运行时报「表不存在」，须与代码回退同批处置，禁只滚库。