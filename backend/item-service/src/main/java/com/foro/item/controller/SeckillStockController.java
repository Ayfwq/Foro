package com.foro.item.controller;

import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import com.foro.item.service.SeckillStockService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/internal/seckill-stock")
@RequiredArgsConstructor
public class SeckillStockController {
    private final SeckillStockService stockService;

    @PostMapping("/allocate")
    public List<ItemDTO> allocate(@RequestBody SeckillAllocationDTO request) {
        return stockService.allocate(request);
    }

    @PutMapping("/consume")
    public void consume(@RequestParam("sessionKey") String sessionKey,
                        @RequestParam("itemId") long itemId,
                        @RequestParam("orderId") Long orderId) {
        stockService.consume(sessionKey, itemId, orderId);
    }

    @PutMapping("/restore")
    public boolean restore(@RequestParam("sessionKey") String sessionKey, @RequestParam("itemId") long itemId) {
        return stockService.restore(sessionKey, itemId);
    }

    @GetMapping("/expired")
    public List<String> findExpired() {
        return stockService.findExpired();
    }

    @PutMapping("/settle")
    public void settle(@RequestParam("sessionKey") String sessionKey) {
        stockService.settle(sessionKey);
    }
}
