package com.foro.trade.service.impl;

import com.foro.common.utils.UserContext;
import com.foro.trade.domain.po.Order;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.listenter.SeckillOrderListener;
import com.foro.trade.mapper.SeckillOrderMapper;
import com.foro.trade.service.IOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SeckillConsumerTest {
    private final IOrderService orders = mock(IOrderService.class);
    private final SeckillOrderMapper mappings = mock(SeckillOrderMapper.class);
    private final SeckillRedisServiceImpl reservations = mock(SeckillRedisServiceImpl.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final SeckillOrderListener listener = new SeckillOrderListener(orders, mappings, reservations, redis);
    private final Map<String, String> job = new HashMap<>(Map.of("user", "9", "session", "slot",
            "address", "1", "payment", "3", "status", "PROCESSING", "item", "2"));

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        HashOperations hashes = mock(HashOperations.class);
        when(redis.opsForHash()).thenReturn(hashes);
        when(hashes.entries(SeckillRedisServiceImpl.jobKey("42"))).thenReturn(job);
    }

    @Test
    void redeliveryAfterCommitRepairsResultOnly() {
        Order order = new Order();
        order.setUserId(9L);
        when(orders.getById(42L)).thenReturn(order);
        when(mappings.findSession(42L)).thenReturn("slot");
        listener.consume("42");
        verify(reservations).finish("42", "slot", 9L, 2L, true);
        verify(orders).getById(42L);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void deadLetterReleasesOnlyAfterExhaustion() {
        listener.recover("42");
        verifyNoInteractions(reservations);
        job.put("failures", "3");
        listener.recover("42");
        verify(reservations).finish("42", "slot", 9L, 2L, false);
    }

    @Test
    void transientFailureClearsThreadLocalWithoutCompensating() {
        SeckillProductDTO item = new SeckillProductDTO();
        item.setId(2L);
        when(reservations.getSnapshot("slot")).thenReturn(List.of(item));
        when(orders.createSeckillOrder(42L, "slot", item, 1L, 3)).thenAnswer(call -> {
            assertEquals(9L, UserContext.getUser());
            throw new IllegalStateException();
        });
        assertThrows(IllegalStateException.class, () -> listener.consume("42"));
        assertNull(UserContext.getUser());
        verify(reservations, never()).finish(any(), any(), any(), any(), anyBoolean());
    }

    @Test
    @SuppressWarnings("unchecked")
    void corruptJobRemovesPendingWithoutInfiniteLoop() {
        ZSetOperations zset = mock(ZSetOperations.class);
        when(redis.opsForZSet()).thenReturn(zset);
        job.remove("user");
        listener.consume("42");
        verify(zset).remove(SeckillRedisServiceImpl.PENDING, "42");
        verifyNoInteractions(orders, reservations);
    }
}
