package com.foro.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foro.trade.config.SeckillRedisConfig.SeckillScripts;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.service.ISeckillRedisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillResult;
import com.foro.common.exception.BadRequestException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 封装秒杀 Redis 键、商品快照序列化和 Lua 调用。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillRedisServiceImpl implements ISeckillRedisService {
    private static final String PREFIX = "foro:seckill:";
    private static final String ALLOCATED_PREFIX = PREFIX + "allocated:";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final SeckillScripts scripts;

    /**
     * 通过 Lua 写入场次商品快照和库存 Hash，已初始化的场次保留当前库存。
     */
    @Override
    public void initializeSession(String sessionKey, List<SeckillProductDTO> products, long ttlSeconds, long startsAtEpochSecond) {
        List<String> keys = List.of(metadataKey(sessionKey), stockKey(sessionKey));
        List<String> args = new ArrayList<>();
        args.add(toJson(products));
        args.add(String.valueOf(ttlSeconds));
        args.add(String.valueOf(startsAtEpochSecond));
        for (SeckillProductDTO product : products) {
            args.add(String.valueOf(product.getId()));
            args.add(String.valueOf(product.getStock()));
        }
        redis.execute(scripts.getInitializeSession(), keys, args.toArray());
    }

    @Override
    public boolean tryLockWarmup(LocalDate date, String token) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(warmupLockKey(date), token, Duration.ofMinutes(2)));
    }

    @Override
    public void unlockWarmup(LocalDate date, String token) {
        redis.execute(scripts.getUnlockWarmup(), List.of(warmupLockKey(date)), token);
    }

    private String warmupLockKey(LocalDate date) {
        return PREFIX + "warmup:lock:" + date;
    }

    /**
     * 读取商品快照，用库存 Hash 的实时余量覆盖每件商品的库存。
     */
    @Override
    public List<SeckillProductDTO> getProducts(String sessionKey) {
        List<SeckillProductDTO> products = getSnapshot(sessionKey);
        if (products.isEmpty()) {
            return products;
        }
        Map<Object, Object> stocks = redis.opsForHash().entries(stockKey(sessionKey));
        if (stocks.isEmpty()) {
            return Collections.emptyList();
        }
        for (SeckillProductDTO product : products) {
            Object stock = stocks.get(String.valueOf(product.getId()));
            product.setStock(stock == null ? 0 : Integer.parseInt(stock.toString()));
        }
        return products;
    }

    @Override
    public List<SeckillProductDTO> getSnapshot(String sessionKey) {
        String json = redis.opsForValue().get(metadataKey(sessionKey));
        return json == null ? Collections.emptyList() : readProducts(json);
    }

    /**
     * 原子预占一件库存并写入限购标记。1 为成功，2 为重复抢购，3 为售罄，-1 为场次或库存记录缺失。
     */
    @Override
    public long reserve(String session, SeckillOrderFormDTO form, Long userId, long ttl, String id) {
        Long result = redis.execute(scripts.getReserve(),
                List.of(metadataKey(session), stockKey(session), buyerKey(session.substring(0, 8), userId),
                        jobKey(id), PENDING),
                form.getItemId().toString(), id, String.valueOf(ttl), userId.toString(),
                session, form.getAddressId().toString(), String.valueOf(form.getPaymentType() == null ? 3 : form.getPaymentType()));
        return result == null ? -1 : result;
    }

    public static final String PENDING = PREFIX + "pending";

    public static String jobKey(String id) {
        return PREFIX + "job:" + id;
    }

    @Override
    public SeckillResult result(String id, Long userId) {
        Map<Object, Object> job = redis.opsForHash().entries(jobKey(id));
        if (userId == null || !userId.toString().equals(job.get("user"))) {
            throw new BadRequestException("抢购记录不存在或已过期");
        }
        String status = (String) job.get("status");
        return new SeckillResult(id, status, "SUCCESS".equals(status) ? id : null);
    }

    @Override
    public SeckillResult myResult(LocalDate date, Long userId) {
        if (userId == null) {
            throw new BadRequestException("请先登录后再查询抢购结果");
        }
        String requestId = redis.opsForValue().get(buyerKey(date.toString().replace("-", ""), userId));
        if (requestId == null) {
            return new SeckillResult(null, "NONE", null, "今日暂无抢购记录");
        }
        return result(requestId, userId);
    }

    public void finish(String id, String session, Long userId, Long itemId, boolean success) {
        Long changed = redis.execute(scripts.getFinish(),
                List.of(jobKey(id), buyerKey(session.substring(0, 8), userId), stockKey(session), PENDING),
                id, success ? "SUCCESS" : "FAILED", itemId.toString(), String.valueOf(System.currentTimeMillis()));
        if (!success && Long.valueOf(1L).equals(changed)) {
            publishSoldOutClear(session, itemId);
        }
    }

    @Override
    public void restoreAllocatedOrder(Long orderId, String sessionKey, Long itemId) {
        redis.execute(scripts.getRestoreAllocatedOrder(),
                List.of(stockKey(sessionKey), ALLOCATED_PREFIX + "restored:" + sessionKey),
                String.valueOf(itemId), String.valueOf(orderId));
        publishSoldOutClear(sessionKey, itemId);
    }

    private void publishSoldOutClear(String sessionKey, Long itemId) {
        try {
            redis.convertAndSend(SeckillServiceImpl.SOLD_OUT_CLEAR_CHANNEL, sessionKey + "|" + itemId);
        } catch (RuntimeException ex) {
            log.warn("发布售罄缓存清理通知失败 {}|{}", sessionKey, itemId, ex);
        }
    }

    /**
     * 按日期和用户生成限购键，同一用户当天所有场次共用。
     */
    private String buyerKey(String date, Long userId) {
        return PREFIX + "buyer:" + date + ":" + userId;
    }

    /**
     * 生成场次商品快照的 String 键，Lua 用它判断场次是否初始化。
     */
    private String metadataKey(String sessionKey) {
        return ALLOCATED_PREFIX + "session:" + sessionKey + ":products";
    }

    /**
     * 生成场次库存 Hash 键。字段为商品 ID，值为本场余量。
     */
    private String stockKey(String sessionKey) {
        return ALLOCATED_PREFIX + "session:" + sessionKey + ":stock";
    }

    /**
     * 将缓存 JSON 反序列化为秒杀商品列表，格式无效时抛出异常。
     */
    private List<SeckillProductDTO> readProducts(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<SeckillProductDTO>>() {});
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("读取秒杀商品缓存失败", e);
        }
    }

    /**
     * 将场次商品快照序列化为可写入 Redis String 的 JSON。
     */
    private String toJson(List<SeckillProductDTO> products) {
        try {
            return objectMapper.writeValueAsString(products);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("写入秒杀商品缓存失败", e);
        }
    }
}
