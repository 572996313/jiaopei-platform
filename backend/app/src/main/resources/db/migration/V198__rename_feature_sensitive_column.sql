-- ============================================================================
-- V198：修正 sys_feature.sensitive 列名（底座侧镜像见 cornerstone-core 的 V178）
--
-- MySQL 8 把 SENSITIVE 当关键字，MyBatis-Plus 生成 INSERT 时不会给列名加反引号，
-- 页面功能引导插入时报语法错误。功能语义不变，列改名为 sensitive_flag。
-- V197 已执行，不能回改（Flyway checksum 锁定），因此用本增量脚本修正。
--
-- 生产兼容自查：普通 ALTER TABLE CHANGE COLUMN，带中文 COMMENT；无 CTE/窗口函数/IF()。
-- ============================================================================

ALTER TABLE `sys_feature`
    CHANGE COLUMN `sensitive` `sensitive_flag` TINYINT(1) NOT NULL DEFAULT 0
        COMMENT '是否敏感操作(删除/重置密码/批量导入等)';