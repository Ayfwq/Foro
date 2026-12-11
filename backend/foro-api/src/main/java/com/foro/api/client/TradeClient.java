package com.foro.api.client;

import com.foro.api.dto.OrderDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

@FeignClient("trade-service")
public interface TradeClient {
    @GetMapping("/orders/{id}")
    OrderDTO queryOrderById(@PathVariable("id") Long orderId);

    @PutMapping("/orders/{orderId}")
    void updateOrderStatus(@PathVariable("orderId") Long orderId);
}
