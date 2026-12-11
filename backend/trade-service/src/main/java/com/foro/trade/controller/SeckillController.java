package com.foro.trade.controller;

import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillSessionDTO;
import com.foro.trade.service.ISeckillService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 提供秒杀 HTTP 接口，校验请求并委托业务服务。
 */
@Api(tags = "限时秒杀")
@RestController
@RequestMapping("/seckill")
@RequiredArgsConstructor
public class SeckillController {
    private final ISeckillService seckillService;

    /**
     * 处理 GET /seckill/sessions，返回今日场次及其商品。
     */
    @ApiOperation("查询今日秒杀场次")
    @GetMapping("/sessions")
    public List<SeckillSessionDTO> sessions() {
        return seckillService.getTodaySessions();
    }

    /**
     * 处理 POST /seckill/orders，提交秒杀表单并返回订单 ID。
     */
    @ApiOperation("提交秒杀订单")
    @PostMapping("/orders")
    public Long createOrder(@Validated @RequestBody SeckillOrderFormDTO form) {
        return seckillService.createOrder(form);
    }
}
