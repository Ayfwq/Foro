package com.foro.pay.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.client.TradeClient;
import com.foro.api.client.UserClient;
import com.foro.api.dto.OrderDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.pay.domain.dto.PayApplyDTO;
import com.foro.pay.domain.dto.PayOrderFormDTO;
import com.foro.pay.domain.po.PayOrder;
import com.foro.pay.enums.PayStatus;
import com.foro.pay.mapper.PayOrderMapper;
import com.foro.pay.service.IPayOrderService;
import feign.FeignException;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * <p>
 * 支付订单 服务实现类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PayOrderServiceImpl extends ServiceImpl<PayOrderMapper, PayOrder> implements IPayOrderService {

    private final UserClient userClient;

    private final TradeClient tradeClient;

    private final RabbitTemplate rabbitTemplate;

    @Override
    public String applyPayOrder(PayApplyDTO applyDTO) {
        OrderDTO order = queryAndCheckPendingOrder(applyDTO.getBizOrderNo());
        applyDTO.setAmount(order.getTotalFee());
        // 1.幂等性校验
        PayOrder payOrder = checkIdempotent(applyDTO);
        // 2.返回结果
        return payOrder.getId().toString();
    }

    @Override
    @GlobalTransactional
    public Long tryPayOrderByBalance(PayOrderFormDTO payOrderFormDTO) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        // 1.查询支付单
        PayOrder po = getById(payOrderFormDTO.getId());
        if (po == null) {
            throw new BadRequestException("支付单不存在");
        }
        if (!userId.equals(po.getBizUserId())) {
            throw new BadRequestException("无权支付该订单");
        }
        // 2.判断支付单与业务订单状态
        if (!PayStatus.WAIT_BUYER_PAY.equalsValue(po.getStatus())) {
            throw new BadRequestException("交易已支付或关闭！");
        }
        if (po.getPayOverTime() != null && LocalDateTime.now().isAfter(po.getPayOverTime())) {
            throw new BadRequestException("支付已超时，请重新下单！");
        }
        queryAndCheckPendingOrder(po.getBizOrderNo());
        // 3.尝试扣减余额
        try {
            userClient.deductMoney(payOrderFormDTO.getPw(), po.getAmount());
        } catch (FeignException e) {
            throw new BadRequestException(extractFeignMessage(e, "扣款失败，请检查支付密码或余额"), e);
        }
        // 4.修改支付单状态
        boolean success = markPayOrderSuccess(payOrderFormDTO.getId(), LocalDateTime.now());
        if (!success) {
            throw new BadRequestException("交易已支付或关闭！");
        }
        return po.getBizOrderNo();
    }

    @Override
    public void notifyPaySuccess(Long bizOrderNo) {
        if (bizOrderNo == null) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend("pay.direct", "pay.success", bizOrderNo);
        } catch (Exception e) {
            log.error("发送支付状态通知失败，订单id：{}", bizOrderNo, e);
        }
    }

    private OrderDTO queryAndCheckPendingOrder(Long bizOrderNo) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        OrderDTO order;
        try {
            order = tradeClient.queryOrderById(bizOrderNo);
        } catch (FeignException e) {
            throw new BadRequestException(extractFeignMessage(e, "订单不存在或无权操作"), e);
        }
        if (order == null || !userId.equals(order.getUserId())) {
            throw new BadRequestException("订单不存在或不属于当前用户");
        }
        if (!Integer.valueOf(1).equals(order.getStatus())) {
            throw new BadRequestException("订单已支付或已关闭，无法继续付款");
        }
        return order;
    }

    private String extractFeignMessage(FeignException e, String fallback) {
        try {
            String body = e.contentUTF8();
            if (body != null && body.contains("\"msg\"")) {
                String msg = JSONUtil.parseObj(body).getStr("msg");
                if (msg != null && !msg.isBlank()) {
                    return msg;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    public boolean markPayOrderSuccess(Long id, LocalDateTime successTime) {
        return lambdaUpdate()
                .set(PayOrder::getStatus, PayStatus.TRADE_SUCCESS.getValue())
                .set(PayOrder::getPaySuccessTime, successTime)
                .eq(PayOrder::getId, id)
                // 支付状态的乐观锁判断
                .in(PayOrder::getStatus, PayStatus.NOT_COMMIT.getValue(), PayStatus.WAIT_BUYER_PAY.getValue())
                .update();
    }


    private PayOrder checkIdempotent(PayApplyDTO applyDTO) {
        // 1.首先查询支付单
        PayOrder oldOrder = queryByBizOrderNo(applyDTO.getBizOrderNo());
        // 2.判断是否存在
        if (oldOrder == null) {
            // 不存在支付单，说明是第一次，写入新的支付单并返回
            PayOrder payOrder = buildPayOrder(applyDTO);
            payOrder.setPayOrderNo(IdWorker.getId());
            save(payOrder);
            return payOrder;
        }
        // 3.旧单已经存在，判断是否支付成功
        if (PayStatus.TRADE_SUCCESS.equalsValue(oldOrder.getStatus())) {
            // 已经支付成功，抛出异常
            throw new BadRequestException("订单已经支付！");
        }
        // 4.旧单已经存在，判断是否已经关闭
        if (PayStatus.TRADE_CLOSED.equalsValue(oldOrder.getStatus())) {
            // 已经关闭，抛出异常
            throw new BadRequestException("订单已关闭");
        }
        // 5.旧单已经存在，判断支付渠道是否一致
        if (!StringUtils.equals(oldOrder.getPayChannelCode(), applyDTO.getPayChannelCode())) {
            // 支付渠道不一致，需要重置数据，然后重新申请支付单
            PayOrder payOrder = buildPayOrder(applyDTO);
            payOrder.setId(oldOrder.getId());
            payOrder.setQrCodeUrl("");
            updateById(payOrder);
            payOrder.setPayOrderNo(oldOrder.getPayOrderNo());
            return payOrder;
        }
        // 6.旧单已经存在，且可能是未支付或未提交，且支付渠道一致，直接返回旧数据
        return oldOrder;
    }

    private PayOrder buildPayOrder(PayApplyDTO payApplyDTO) {
        // 1.数据转换
        PayOrder payOrder = BeanUtils.toBean(payApplyDTO, PayOrder.class);
        // 2.初始化数据（30 分钟有效）
        payOrder.setPayOverTime(LocalDateTime.now().plusMinutes(30L));
        payOrder.setStatus(PayStatus.WAIT_BUYER_PAY.getValue());
        payOrder.setBizUserId(UserContext.getUser());
        return payOrder;
    }
    public PayOrder queryByBizOrderNo(Long bizOrderNo) {
        return lambdaQuery()
                .eq(PayOrder::getBizOrderNo, bizOrderNo)
                .one();
    }
}
