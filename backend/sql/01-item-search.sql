USE `foro-item`;

CREATE TABLE IF NOT EXISTS item_search_lock (
    id TINYINT NOT NULL PRIMARY KEY
) ENGINE=InnoDB;
INSERT IGNORE INTO item_search_lock (id) VALUES (1);

CREATE TABLE IF NOT EXISTS item_search_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    attempts INT NOT NULL DEFAULT 0,
    published_at DATETIME(3) NULL,
    KEY idx_search_outbox_pending (published_at, next_attempt_at, id)
) ENGINE=InnoDB;
