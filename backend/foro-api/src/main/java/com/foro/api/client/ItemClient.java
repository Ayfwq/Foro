package com.foro.api.client;


import com.foro.api.client.fallback.ItemClientFallback;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Collection;
import java.util.List;

@FeignClient(value = "item-service", fallbackFactory = ItemClientFallback.class)
public interface ItemClient {
    @GetMapping("/items")
    List<ItemDTO> queryItemByIds(@RequestParam("ids") Collection<Long> ids);

    @GetMapping("/items/seckill/random")
    List<ItemDTO> queryRandomSeckillItems(@RequestParam("limit") int limit);

    @PostMapping("/internal/seckill-stock/allocate")
    List<ItemDTO> allocateSeckillStock(@RequestBody SeckillAllocationDTO request);

    @PutMapping("/internal/seckill-stock/consume")
    void consumeSeckillStock(@RequestParam("sessionKey") String sessionKey,
                             @RequestParam("itemId") long itemId,
                             @RequestParam("orderId") Long orderId);

    @PutMapping("/internal/seckill-stock/restore")
    boolean restoreSeckillStock(@RequestParam("sessionKey") String sessionKey, @RequestParam("itemId") long itemId);

    @GetMapping("/internal/seckill-stock/expired")
    List<String> findExpiredSeckillSessions();

    @PutMapping("/internal/seckill-stock/settle")
    void settleSeckillStock(@RequestParam("sessionKey") String sessionKey);

    @PutMapping("/items/stock/deduct")
    void deductStock(List<OrderDetailDTO> detailDTOS);

    @PutMapping("/items/stock/recover")
    void recoverStock(OrderDetailDTO detailDTO);

    @PutMapping("/items")
    void recoverItem(@RequestBody ItemDTO item);
}
