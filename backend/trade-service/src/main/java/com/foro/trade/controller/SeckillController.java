package com.foro.trade.controller;

import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillSessionDTO;
import com.foro.trade.service.ISeckillService;
import com.foro.trade.service.ISeckillRedisService;
import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.SeckillResult;
import org.springframework.web.bind.annotation.PathVariable;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * 提供秒杀 HTTP 接口，校验请求并委托业务服务。
 */
@Api(tags = "限时秒杀")
@RestController
@RequestMapping("/seckill")
@RequiredArgsConstructor
public class SeckillController {
    public static final String SOLD_OUT_HEADER = "X-Seckill-Sold-Out";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of(ISeckillService.BUSINESS_TIME_ZONE);

    private final ISeckillService seckillService;
    private final ISeckillRedisService redisService;

    @GetMapping("/result/{requestId}")
    public SeckillResult result(@PathVariable String requestId) {
        return redisService.result(requestId, UserContext.getUser());
    }

    @ApiOperation("查询当前用户今日秒杀结果")
    @GetMapping("/my-result")
    public SeckillResult myResult() {
        return redisService.myResult(LocalDate.now(BUSINESS_ZONE), UserContext.getUser());
    }

    /**
     * 处理 GET /seckill/sessions，返回今日场次及其商品。
     */
    @ApiOperation("查询今日秒杀场次")
    @GetMapping("/sessions")
    public List<SeckillSessionDTO> sessions() {
        return seckillService.getTodaySessions();
    }

    /**
     * 处理 POST /seckill/orders，提交秒杀表单并返回抢购请求 ID。
     */
    @ApiOperation("提交秒杀订单")
    @PostMapping("/orders")
    public SeckillResult createOrder(@Validated @RequestBody SeckillOrderFormDTO form,
                                     HttpServletResponse response) {
        SeckillResult result = seckillService.createOrder(form);
        if ("SOLD_OUT".equals(result.getStatus()) && form.getTime() != null && form.getItemId() != null) {
            String date = LocalDate.now(BUSINESS_ZONE).toString().replace("-", "");
            String slot = form.getTime().replace(":", "");
            response.setHeader(SOLD_OUT_HEADER, date + ":" + slot + "|" + form.getItemId());
        }
        return result;
    }
}
