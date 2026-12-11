package com.foro.item.search;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class ItemSearchOutbox {
    private final JdbcTemplate jdbc;
    private final boolean enabled;

    public ItemSearchOutbox(JdbcTemplate jdbc, @Value("${foro.search.enabled:false}") boolean enabled) {
        this.jdbc = jdbc;
        this.enabled = enabled;
    }

    public void lockForCatalogChange() {
        if (enabled) {
            jdbc.queryForObject("SELECT id FROM item_search_lock WHERE id = 1 FOR SHARE", Integer.class);
        }
    }

    public void recordChange(long itemId) {
        if (enabled) {
            jdbc.update("INSERT INTO item_search_outbox (item_id) VALUES (?)", itemId);
        }
    }
}
