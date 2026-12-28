package com.foro.trade.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.foro.trade.service.impl.SeckillRedisServiceImpl.PENDING;

/** 预占记录就是待投递任务。只在终态删除，发送失败、丢失或未完成均可超时重投。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SeckillDispatcher {
    public static final String QUEUE = "foro.seckill.order.v1";
    public static final String DEAD = QUEUE + ".dead";
    private final StringRedisTemplate redis;
    private final RabbitTemplate rabbit;

    private static final DefaultRedisScript<List> CLAIM = new DefaultRedisScript<>(
            "local ids=redis.call('ZRANGEBYSCORE',KEYS[1],0,ARGV[1],'LIMIT',0,100) " +
            "for _,id in ipairs(ids) do redis.call('ZADD',KEYS[1],ARGV[2],id) end return ids", List.class);

    @Scheduled(fixedDelay = 200)
    public void dispatch() {
        long now = System.currentTimeMillis();
        List<?> ids = redis.execute(CLAIM, List.of(PENDING), String.valueOf(now), String.valueOf(now + 120000));
        if (ids == null) return;
        for (Object id : ids) {
            try {
                rabbit.convertAndSend("", QUEUE, id.toString());
            } catch (RuntimeException ex) {
                log.warn("秒杀任务 {} 投递异常，保留待重投", id, ex);
                break;
            }
        }
    }
}
