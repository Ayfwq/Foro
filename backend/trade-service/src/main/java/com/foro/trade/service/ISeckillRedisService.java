package com.foro.trade.service;

import com.foro.trade.domain.dto.SeckillProductDTO;

import java.time.LocalDate;
import java.util.List;

/**
 * 约定秒杀场次初始化、库存预占、释放和回补的 Redis 操作。
 */
public interface ISeckillRedisService {
    /**
     * 通过 Lua 写入场次商品快照和库存 Hash，已初始化的场次保留当前库存。
     */
    void initializeSession(String sessionKey, List<SeckillProductDTO> products, long ttlSeconds, long startsAtEpochSecond);

    /** 尝试获取某个活动日期的预热锁。 */
    boolean tryLockWarmup(LocalDate date, String token);

    /** 仅在令牌匹配时释放预热锁。 */
    void unlockWarmup(LocalDate date, String token);

    /**
     * 读取商品快照，用库存 Hash 的实时余量覆盖每件商品的库存。
     */
    List<SeckillProductDTO> getProducts(String sessionKey);

    /**
     * 原子预占一件库存并写入限购标记。1 为成功，2 为重复抢购，3 为售罄，-1 为场次或库存记录缺失。
     */
    long reserve(String sessionKey, Long itemId, Long userId, long userTtlSeconds);

    /**
     * 下单异常时核对本次预占标记，匹配才回补活动库存并释放当天限购资格。
     */
    void releaseReservation(String sessionKey, Long itemId, Long userId);

    /**
     * 保存订单 ID 到场次和商品的映射，供订单取消时查找待回补的库存。
     */
    void rememberOrder(Long orderId, String sessionKey, Long itemId);

    /**
     * 删除订单映射，让异常订单统一通过释放预占的路径回补活动库存。
     */
    void forgetOrder(Long orderId);

    /**
     * 根据订单映射回补活动库存。Lua 先删除映射再回补，并保留当天的限购标记。
     */
    void restoreCanceledOrder(Long orderId);
}
