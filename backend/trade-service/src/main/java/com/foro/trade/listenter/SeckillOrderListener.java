package com.foro.trade.listenter;

import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.domain.po.Order;
import com.foro.trade.mapper.SeckillOrderMapper;
import com.foro.trade.service.IOrderService;
import com.foro.trade.service.impl.SeckillRedisServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.Argument;
import org.springframework.amqp.rabbit.annotation.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

import static com.foro.trade.service.impl.SeckillRedisServiceImpl.PENDING;
import static com.foro.trade.service.impl.SeckillRedisServiceImpl.jobKey;
import static com.foro.trade.task.SeckillDispatcher.*;

/** 并发消费异步下单任务；重试次数随请求保存，死信补偿前必须先核对数据库。 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SeckillOrderListener {
    private final IOrderService orders;
    private final SeckillOrderMapper mappings;
    private final SeckillRedisServiceImpl reservations;
    private final StringRedisTemplate redis;

    @RabbitListener(concurrency = "4", queuesToDeclare = @Queue(value = QUEUE, durable = "true", arguments = {
            @Argument(name = "x-dead-letter-exchange", value = ""),
            @Argument(name = "x-dead-letter-routing-key", value = DEAD)
    }))
    public void consume(String id) {
        process(id, false);
    }

    @RabbitListener(concurrency = "1", queuesToDeclare = @Queue(value = DEAD, durable = "true"))
    public void recover(String id) {
        process(id, true);
    }

    private void process(String id, boolean dead) {
        Map<String, String> job = redis.<String, String>opsForHash().entries(jobKey(id));
        if (!"PROCESSING".equals(job.get("status"))) return;
        Long orderId;
        Long user;
        Long item;
        String session = job.get("session");
        Long addressId;
        Integer paymentType;
        int failures;
        try {
            orderId = Long.valueOf(id);
            user = Long.valueOf(job.get("user"));
            item = Long.valueOf(job.get("item"));
            addressId = Long.valueOf(job.get("address"));
            paymentType = Integer.valueOf(job.get("payment"));
            failures = Integer.parseInt(job.getOrDefault("failures", "0"));
            if (session == null || session.isBlank()) {
                throw new IllegalArgumentException("missing session");
            }
        } catch (RuntimeException ex) {
            log.error("秒杀任务 {} 数据损坏，移除待投递队列: {}", id, job, ex);
            redis.opsForZSet().remove(PENDING, id);
            return;
        }
        Order existing = orders.getById(orderId);
        if (existing != null) {
            if (!user.equals(existing.getUserId()) || !session.equals(mappings.findSession(orderId))) {
                throw new IllegalStateException("抢购订单归属或场次不匹配 " + id);
            }
        } else if (failures >= 3) {
            if (!dead) throw new AmqpRejectAndDontRequeueException("下单重试已耗尽");
            reservations.finish(id, session, user, item, false);
            return;
        } else {
            // 基础设施异常也可能进入死信队列，未耗尽业务重试时由待投递记录恢复。
            if (dead) return;
            UserContext.setUser(user);
            try {
                SeckillProductDTO product = reservations.getSnapshot(session).stream()
                        .filter(p -> item.equals(p.getId())).findFirst().orElseThrow();
                orders.createSeckillOrder(orderId, session, product, addressId, paymentType);
            } catch (RuntimeException ex) {
                redis.opsForHash().increment(jobKey(id), "failures", 1L);
                throw ex;
            } finally {
                UserContext.removeUser();
            }
        }
        reservations.finish(id, session, user, item, true);
    }
}
