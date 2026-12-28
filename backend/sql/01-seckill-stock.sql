CREATE TABLE IF NOT EXISTS `foro-item`.seckill_session (
    session_key VARCHAR(24) PRIMARY KEY,
    starts_at BIGINT NOT NULL,
    ends_at BIGINT NOT NULL,
    settled TINYINT NOT NULL DEFAULT 0,
    KEY idx_settlement (settled, ends_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `foro-item`.seckill_stock (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    session_key VARCHAR(24) NOT NULL,
    item_id BIGINT NOT NULL,
    remaining INT NOT NULL,
    settled TINYINT NOT NULL DEFAULT 0,
    snapshot TEXT NOT NULL,
    UNIQUE KEY uk_session_item (session_key, item_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `foro-trade`.seckill_order (
    order_id BIGINT PRIMARY KEY,
    session_key VARCHAR(24) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `foro-item`.seckill_stock_log (
    order_id BIGINT PRIMARY KEY,
    session_key VARCHAR(24) NOT NULL,
    item_id BIGINT NOT NULL,
    created_at BIGINT NOT NULL
) ENGINE=InnoDB;
