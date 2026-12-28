package com.foro.trade.task;

import com.foro.api.client.ItemClient;
import com.foro.trade.service.ISeckillRedisService;
import com.foro.trade.service.ISeckillService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * 启动后补齐当天待开售场次，并在每日预热时刻后准备次日场次。
 */
@Component
@Slf4j
public class SeckillWarmupJob {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of(ISeckillService.BUSINESS_TIME_ZONE);

    private final ISeckillService seckillService;
    private final ISeckillRedisService redisService;
    private final LocalTime nextDayAt;
    private final ItemClient itemClient;

    public SeckillWarmupJob(ISeckillService seckillService, ISeckillRedisService redisService, ItemClient itemClient,
                            @Value("${foro.seckill.warmup.next-day-at}") String nextDayAt) {
        this.seckillService = seckillService;
        this.redisService = redisService;
        this.itemClient = itemClient;
        this.nextDayAt = LocalTime.parse(nextDayAt);
    }

    /**
     * 首次执行后按固定间隔重试；错过夜间预热窗口时，当天的检查也会补齐未来场次。
     */
    @Scheduled(fixedDelayString = "${foro.seckill.warmup.retry-delay-ms}")
    public void warmUp() {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (!now.toLocalTime().isBefore(nextDayAt)) {
            warmUpDate(now.toLocalDate().plusDays(1));
        }
        warmUpDate(now.toLocalDate());
    }

    @Scheduled(fixedDelayString = "${foro.seckill.warmup.retry-delay-ms}")
    public void settleExpiredSessions() {
        for (String sessionKey : itemClient.findExpiredSeckillSessions()) {
            try {
                itemClient.settleSeckillStock(sessionKey);
            } catch (RuntimeException e) {
                log.warn("秒杀场次 {} 结算失败，下一轮重试", sessionKey, e);
            }
        }
    }

    private void warmUpDate(LocalDate date) {
        String token = UUID.randomUUID().toString();
        try {
            if (!redisService.tryLockWarmup(date, token)) {
                return;
            }
            try {
                seckillService.warmUpSessions(date);
            } finally {
                redisService.unlockWarmup(date, token);
            }
        } catch (RuntimeException e) {
            log.warn("秒杀场次预热失败，活动日期 {}，将在下一轮检查时重试", date, e);
        }
    }
}
