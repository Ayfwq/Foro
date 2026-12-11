package com.foro.trade.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foro.trade.config.SeckillRedisConfig.SeckillScripts;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.service.ISeckillRedisService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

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
public class SeckillRedisServiceImpl implements ISeckillRedisService {
    private static final String PREFIX = "foro:seckill:";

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
     * 读取商品快照，用库存 Hash 的实时余量覆盖每件商品的库存。
     */
    @Override
    public List<SeckillProductDTO> getProducts(String sessionKey) {
        String json = redis.opsForValue().get(metadataKey(sessionKey));
        if (json == null) {
            return Collections.emptyList();
        }
        List<SeckillProductDTO> products = readProducts(json);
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

    /**
     * 原子预占一件库存并写入限购标记。1 为成功，2 为重复抢购，3 为售罄，-1 为场次或库存记录缺失。
     */
    @Override
    public long reserve(String sessionKey, Long itemId, Long userId, long userTtlSeconds) {
        String buyerKey = buyerKey(sessionKey.substring(0, 8), userId);
        String token = sessionKey + "|" + itemId;
        Long result = redis.execute(
                scripts.getReserve(),
                List.of(metadataKey(sessionKey), stockKey(sessionKey), buyerKey),
                String.valueOf(itemId),
                token,
                String.valueOf(userTtlSeconds)
        );
        return result == null ? -1 : result;
    }

    /**
     * 下单异常时核对本次预占标记，匹配才回补活动库存并释放当天限购资格。
     */
    @Override
    public void releaseReservation(String sessionKey, Long itemId, Long userId) {
        String buyerKey = buyerKey(sessionKey.substring(0, 8), userId);
        redis.execute(
                scripts.getRelease(),
                List.of(metadataKey(sessionKey), stockKey(sessionKey), buyerKey),
                String.valueOf(itemId),
                sessionKey + "|" + itemId
        );
    }

    /**
     * 保存订单 ID 到场次和商品的映射，供订单取消时查找待回补的库存。
     */
    @Override
    public void rememberOrder(Long orderId, String sessionKey, Long itemId) {
        String orderKey = PREFIX + "orders";
        redis.opsForHash().put(orderKey, String.valueOf(orderId), sessionKey + "|" + itemId);
        redis.expire(orderKey, Duration.ofDays(7));
    }

    /**
     * 删除订单映射，让异常订单统一通过释放预占的路径回补活动库存。
     */
    @Override
    public void forgetOrder(Long orderId) {
        redis.opsForHash().delete(PREFIX + "orders", String.valueOf(orderId));
    }

    /**
     * 根据订单映射回补活动库存。Lua 先删除映射再回补，并保留当天的限购标记。
     */
    @Override
    public void restoreCanceledOrder(Long orderId) {
        String orderKey = PREFIX + "orders";
        Object value = redis.opsForHash().get(orderKey, String.valueOf(orderId));
        if (value == null) {
            return;
        }
        String[] parts = value.toString().split("\\|", 2);
        if (parts.length != 2) {
            redis.opsForHash().delete(orderKey, String.valueOf(orderId));
            return;
        }
        redis.execute(
                scripts.getRestoreCanceledOrder(),
                List.of(stockKey(parts[0]), orderKey),
                parts[1],
                String.valueOf(orderId)
        );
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
        return PREFIX + "session:" + sessionKey + ":products";
    }

    /**
     * 生成场次库存 Hash 键。字段为商品 ID，值为本场余量。
     */
    private String stockKey(String sessionKey) {
        return PREFIX + "session:" + sessionKey + ":stock";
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
