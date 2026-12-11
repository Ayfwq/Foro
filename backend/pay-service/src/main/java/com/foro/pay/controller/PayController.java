package com.foro.pay.controller;

import com.foro.api.dto.PayOrderDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.pay.domain.dto.PayApplyDTO;
import com.foro.pay.domain.dto.PayOrderFormDTO;
import com.foro.pay.domain.po.PayOrder;
import com.foro.pay.enums.PayType;
import com.foro.pay.service.IPayOrderService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Api(tags = "支付相关接口")
@RestController
@RequestMapping("pay-orders")
@RequiredArgsConstructor
public class PayController {

    private final IPayOrderService payOrderService;

    @ApiOperation("生成支付单")
    @PostMapping
    public String applyPayOrder(@Validated @RequestBody PayApplyDTO applyDTO){
        if(!PayType.BALANCE.equalsValue(applyDTO.getPayType())){
            // 目前只支持余额支付
            throw new BadRequestException("抱歉，目前只支持余额支付");
        }
        return payOrderService.applyPayOrder(applyDTO);
    }

    @ApiOperation("尝试基于用户余额支付")
    @ApiImplicitParam(value = "支付单id", name = "id")
    @PostMapping("{id}")
    public void tryPayOrderByBalance(@PathVariable("id") Long id, @Validated @RequestBody PayOrderFormDTO payOrderFormDTO){
        payOrderFormDTO.setId(id);
        Long bizOrderNo = payOrderService.tryPayOrderByBalance(payOrderFormDTO);
        payOrderService.notifyPaySuccess(bizOrderNo);
    }

    @ApiOperation("根据id查询支付单")
    @GetMapping("/biz/{id}")
    public PayOrderDTO queryPayOrderByBizOrderNo(@PathVariable("id") Long id){
        PayOrder payOrder = payOrderService.lambdaQuery().eq(PayOrder::getBizOrderNo, id).one();
        if (payOrder == null) {
            return null;
        }
        Long userId = UserContext.getUser();
        if (userId != null && !userId.equals(payOrder.getBizUserId())) {
            throw new BadRequestException("无权查询该支付单");
        }
        return BeanUtils.copyBean(payOrder, PayOrderDTO.class);
    }
}
