package com.foro.pay.controller;

import com.foro.api.dto.PayOrderDTO;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.pay.domain.dto.PayApplyDTO;
import com.foro.pay.domain.dto.PayOrderFormDTO;
import com.foro.pay.domain.po.PayOrder;
import com.foro.pay.enums.PayType;
import com.foro.pay.service.PayOrderService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Api(tags = "支付相关接口")
@RestController
@RequestMapping("pay-orders")
@RequiredArgsConstructor
public class PayController {
    private final PayOrderService payOrderService;

    @ApiOperation("生成支付单")
    @PostMapping
    public String applyPayOrder(@RequestBody PayApplyDTO applyDTO) {
        if (!PayType.BALANCE.equalsValue(applyDTO.getPayType())) {
            throw new BizIllegalException("抱歉，目前只支持余额支付");
        }
        return payOrderService.applyPayOrder(applyDTO);
    }

    @ApiOperation("尝试基于用户余额支付")
    @PostMapping("{id}")
    public void tryPayOrderByBalance(@PathVariable("id") Long id, @RequestBody PayOrderFormDTO payOrderFormDTO) {
        payOrderFormDTO.setId(id);
        payOrderService.tryPayOrderByBalance(payOrderFormDTO);
    }

    @ApiOperation("根据id查询支付单")
    @GetMapping("/biz/{id}")
    public PayOrderDTO queryPayOrderByBizOrderNo(@PathVariable("id") Long id) {
        return BeanUtils.copyBean(
                payOrderService.lambdaQuery().eq(PayOrder::getBizOrderNo, id).one(),
                PayOrderDTO.class);
    }
}
