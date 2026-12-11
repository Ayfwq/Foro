package com.foro.api.client;


import com.foro.api.client.fallback.ItemClientFallback;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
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

    @PutMapping("/items/stock/deduct")
    void deductStock(List<OrderDetailDTO> detailDTOS);

    @PutMapping("/items/stock/recover")
    void recoverStock(OrderDetailDTO detailDTO);

    @PutMapping("/items")
    void recoverItem(@RequestBody ItemDTO item);
}
