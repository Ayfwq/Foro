package com.foro.trade.service.impl;

import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import com.foro.trade.service.ISeckillRedisService;
import com.foro.trade.service.ISeckillService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SeckillWarmupTest {
    private final ItemClient itemClient = mock(ItemClient.class);
    private final ISeckillRedisService redisService = mock(ISeckillRedisService.class);
    private final SeckillServiceImpl service = new SeckillServiceImpl(itemClient, redisService);
    private final LocalDate today = LocalDate.now(ZoneId.of(ISeckillService.BUSINESS_TIME_ZONE));

    @Test
    void preparesFiveFutureSessionsWithTwentyProductsEach() {
        when(itemClient.queryRandomSeckillItems(anyInt())).thenReturn(LongStream.rangeClosed(1, 20)
                .mapToObj(id -> {
                    ItemDTO item = new ItemDTO();
                    item.setId(id);
                    item.setPrice(100);
                    return item;
                })
                .collect(Collectors.toList()));

        when(itemClient.allocateSeckillStock(any())).thenAnswer(invocation -> {
            SeckillAllocationDTO request = invocation.getArgument(0);
            return request.getItemIds().stream().map(id -> {
                ItemDTO item = new ItemDTO();
                item.setId(id);
                item.setPrice(100);
                item.setStock(request.getQuantity());
                return item;
            }).collect(Collectors.toList());
        });

        service.warmUpSessions(today.plusDays(1));

        verify(itemClient).queryRandomSeckillItems(100);
        verify(redisService, times(5)).initializeSession(anyString(),
                argThat(products -> products.size() == 20 && products.stream()
                        .allMatch(product -> product.getStock() == 10 && product.getSalePrice() == 90)),
                anyLong(), anyLong());
    }

    @Test
    void doesNotAdvertiseUnallocatedStock() {
        when(itemClient.allocateSeckillStock(any())).thenReturn(List.of());

        service.warmUpSessions(today.plusDays(1));

        verify(itemClient, times(5)).allocateSeckillStock(any());
        verify(redisService, never()).initializeSession(anyString(), any(), anyLong(), anyLong());
    }

    @Test
    void skipsAllPastSessionsWhenCacheIsMissing() {
        service.warmUpSessions(today.minusDays(1));

        verifyNoInteractions(itemClient);
    }

    @Test
    void listingSessionsDoesNotTriggerProductSelectionOnCacheMiss() {
        assertEquals(5, service.getTodaySessions().size());

        verifyNoInteractions(itemClient);
    }
}
