package com.foro.item.search;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.foro.item.domain.po.Item;
import com.foro.item.mapper.ItemMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "foro.search.enabled", havingValue = "true")
class SearchIndexBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final ItemMapper items;
    private final ElasticsearchCatalog elasticsearch;
    private final RabbitTemplate rabbit;
    private final ItemSearchOutbox outbox;
    private final TransactionTemplate tx;

    @Value("${foro.search.maintenance-mode:off}")
    private String maintenanceMode;

    @Override
    public void run(ApplicationArguments args) {
        switch (maintenanceMode) {
            case "off": return;
            case "rebuild": rebuild(true); return;
            case "replay": replayDeadMessages(); return;
            default: throw new IllegalArgumentException("Unknown search maintenance mode: " + maintenanceMode);
        }
    }

    @Scheduled(fixedDelay = 30_000)
    public void initializeIndex() {
        if ("off".equals(maintenanceMode)) {
            try {
                if (elasticsearch.activeIndexes().isEmpty()) {
                    rebuild(false);
                }
            } catch (Exception failure) {
                log.warn("Search index initialization will be retried: {}", failure.getMessage());
            }
        }
    }

    void rebuild(boolean force) {
        tx.executeWithoutResult(status -> {
            try {
                jdbc.queryForObject("SELECT id FROM item_search_lock WHERE id = 1 FOR UPDATE", Integer.class);
                List<String> oldIndexes = elasticsearch.activeIndexes();
                if (!force && !oldIndexes.isEmpty()) {
                    return;
                }
                String name = "foro-items-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
                elasticsearch.createIndex(name);
                long count = 0, lastId = 0;
                while (true) {
                    List<Item> batch = items.selectList(Wrappers.<Item>lambdaQuery().eq(Item::getStatus, 1)
                            .gt(Item::getId, lastId).orderByAsc(Item::getId).last("LIMIT 500"));
                    if (batch.isEmpty()) break;
                    elasticsearch.bulk(name, batch);
                    lastId = batch.get(batch.size() - 1).getId();
                    count += batch.size();
                }
                elasticsearch.validateAndActivate(name, count, oldIndexes);
                log.info("Activated search index {} with {} products", name, count);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private void replayDeadMessages() {
        int replayed = rabbit.execute(channel -> {
            int count = 0;
            while (count < 100) {
                var msg = channel.basicGet(SearchIndexSync.DEAD_QUEUE, false);
                if (msg == null) break;
                long tag = msg.getEnvelope().getDeliveryTag();
                try {
                    outbox.recordChange(Long.parseLong(new String(msg.getBody(), StandardCharsets.UTF_8)));
                } catch (RuntimeException failure) {
                    channel.basicNack(tag, false, true);
                    throw failure;
                }
                channel.basicAck(tag, false);
                count++;
            }
            return count;
        });
        log.info("Moved {} dead search messages back to the outbox", replayed);
    }
}
