package com.foro.item.search;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.foro.item.domain.po.Item;
import com.foro.item.mapper.ItemMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("${foro.search.enabled:false} && '${foro.search.maintenance-mode:off}' == 'off'")
class SearchIndexSync {
    static final String EXCHANGE = "foro.item.search";
    static final String KEY = "item.changed";
    static final String QUEUE = "foro.item.search.index";
    static final String DEAD_QUEUE = "foro.item.search.dead";

    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbit;
    private final ItemSearchOutbox outbox;
    private final ItemMapper items;
    private final ElasticsearchCatalog elasticsearch;

    @Bean
    Declarables itemSearchTopology() {
        DirectExchange exchange = new DirectExchange(EXCHANGE);
        Queue work = QueueBuilder.durable(QUEUE).singleActiveConsumer()
                .deadLetterExchange("").deadLetterRoutingKey(DEAD_QUEUE).build();
        Queue dead = QueueBuilder.durable(DEAD_QUEUE).build();
        return new Declarables(exchange, work, dead, BindingBuilder.bind(work).to(exchange).with(KEY));
    }

    @Scheduled(fixedDelay = 1000)
    public void publishPending() {
        List<long[]> events = jdbc.query(
                "SELECT id, item_id FROM item_search_outbox WHERE published_at IS NULL AND next_attempt_at <= CURRENT_TIMESTAMP(3) ORDER BY next_attempt_at, id LIMIT 50",
                (rs, row) -> new long[]{rs.getLong("id"), rs.getLong("item_id")});
        for (long[] ev : events) {
            try {
                CorrelationData confirm = new CorrelationData();
                Message msg = MessageBuilder.withBody(Long.toString(ev[1]).getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(Long.toString(ev[0]))
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
                rabbit.send(EXCHANGE, KEY, msg, confirm);
                var result = confirm.getFuture().get(5, TimeUnit.SECONDS);
                if (!result.isAck() || confirm.getReturned() != null) {
                    throw new IllegalStateException("RabbitMQ rejected or returned the search event");
                }
                jdbc.update("UPDATE item_search_outbox SET published_at = CURRENT_TIMESTAMP(3) WHERE id = ? AND published_at IS NULL", ev[0]);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Could not publish search event {} for SKU {}: {}", ev[0], ev[1], e.getMessage());
                jdbc.update("UPDATE item_search_outbox SET attempts = attempts + 1, next_attempt_at = CURRENT_TIMESTAMP(3) + INTERVAL 5 SECOND WHERE id = ? AND published_at IS NULL", ev[0]);
                return;
            }
        }
    }

    @RabbitListener(queues = QUEUE, concurrency = "1")
    @Transactional(rollbackFor = Exception.class)
    public void sync(Message message) throws IOException {
        long id = Long.parseLong(new String(message.getBody(), StandardCharsets.UTF_8));
        outbox.lockForCatalogChange();
        Item item = items.selectOne(Wrappers.<Item>lambdaQuery().eq(Item::getId, id).last("FOR UPDATE"));
        elasticsearch.sync(id, item);
    }
}
