package com.foro.trade.service.impl;

import com.foro.api.client.ItemClient;
import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillResult;
import com.foro.trade.service.ISeckillRedisService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SeckillAdmissionTest {
    private static final String SESSION = "20261212:0800";
    private static final LocalDateTime DURING_SESSION = LocalDateTime.of(2026, 12, 12, 8, 15);

    private final ItemClient itemClient = mock(ItemClient.class);
    private final ISeckillRedisService redis = mock(ISeckillRedisService.class);
    private final SeckillServiceImpl service = new SeckillServiceImpl(itemClient, redis);
    private final SeckillOrderFormDTO form = new SeckillOrderFormDTO();

    @BeforeEach
    void setUp() {
        UserContext.setUser(12L);
        form.setTime("08:00");
        form.setItemId(1001L);
        form.setAddressId(5L);
    }

    @AfterEach
    void clearUser() {
        UserContext.removeUser();
    }

    @Test
    void soldOutRequestReturnsStatusAndShortCircuitsRedis() {
        when(redis.reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString())).thenReturn(3L);

        SeckillResult first = service.createOrder(form, DURING_SESSION);
        SeckillResult second = service.createOrder(form, DURING_SESSION);

        assertEquals("SOLD_OUT", first.getStatus());
        assertEquals("SOLD_OUT", second.getStatus());
        assertNull(first.getRequestId());
        verify(redis, times(1)).reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString());
        verifyNoInteractions(itemClient);

        service.clearSoldOut(SESSION, 1001L);
        when(redis.reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString())).thenReturn(1L);
        assertEquals("PROCESSING", service.createOrder(form, DURING_SESSION).getStatus());
        verify(redis, times(2)).reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString());
    }

    @Test
    void duplicateRequestReturnsStatusWithoutThrowing() {
        when(redis.reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString())).thenReturn(2L);

        SeckillResult result = service.createOrder(form, DURING_SESSION);

        assertEquals("DUPLICATE", result.getStatus());
        assertNull(result.getRequestId());
        verifyNoInteractions(itemClient);
    }

    @Test
    void returnsPendingRequestAfterRedisAdmission() {
        when(redis.reserve(eq(SESSION), eq(form), eq(12L), anyLong(), anyString())).thenReturn(1L);
        assertEquals("PROCESSING", service.createOrder(form, DURING_SESSION).getStatus());
        verifyNoInteractions(itemClient);
    }
}
