-- 坊市 Foro · 补齐 Seata AT 模式所需的 undo_log 表
-- 原始 CloudLearn/hm-*.sql 里没有这张表，启用 Seata 时必须补上，否则全局事务回滚失败。
-- 执行前提：已先导入 foro-user / foro-item / foro-cart / foro-trade / foro-pay 五个库。

CREATE TABLE IF NOT EXISTS `foro-user`.`undo_log` (
  `branch_id`     BIGINT       NOT NULL COMMENT 'branch transaction id',
  `xid`           VARCHAR(100) NOT NULL COMMENT 'global transaction id',
  `context`       VARCHAR(128) NOT NULL COMMENT 'undo_log context',
  `rollback_info` LONGBLOB     NOT NULL COMMENT 'rollback info',
  `log_status`    INT          NOT NULL COMMENT '0:normal status,1:defense status',
  `log_created`   DATETIME(6)  NOT NULL COMMENT 'create datetime',
  `log_modified`  DATETIME(6)  NOT NULL COMMENT 'modify datetime',
  `ext`           VARCHAR(100) DEFAULT NULL COMMENT 'reserved',
  UNIQUE KEY `ux_undo_log` (`xid`, `branch_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'Seata AT 回滚日志';

CREATE TABLE IF NOT EXISTS `foro-item`.`undo_log` LIKE `foro-user`.`undo_log`;
CREATE TABLE IF NOT EXISTS `foro-cart`.`undo_log` LIKE `foro-user`.`undo_log`;
CREATE TABLE IF NOT EXISTS `foro-trade`.`undo_log` LIKE `foro-user`.`undo_log`;
CREATE TABLE IF NOT EXISTS `foro-pay`.`undo_log` LIKE `foro-user`.`undo_log`;
