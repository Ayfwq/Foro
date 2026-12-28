package com.foro.trade.service;

import com.foro.trade.domain.dto.SeckillProductDTO;

import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillResult;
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

    List<SeckillProductDTO> getSnapshot(String sessionKey);

    /**
     * 原子预占一件库存并写入限购标记。1 为成功，2 为重复抢购，3 为售罄，-1 为场次或库存记录缺失。
     */
    long reserve(String sessionKey, SeckillOrderFormDTO form, Long userId, long ttl, String requestId);

    SeckillResult result(String requestId, Long userId);

    /** 查询用户在指定活动日期的抢购记录（用于客户端超时丢失 requestId 后的结果找回）。 */
    SeckillResult myResult(LocalDate date, Long userId);

    /** 活动订单关单提交后，幂等恢复该场次的一件库存。 */
    void restoreAllocatedOrder(Long orderId, String sessionKey, Long itemId);
}
