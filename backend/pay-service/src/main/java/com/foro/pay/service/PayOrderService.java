package com.foro.pay.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.client.UserClient;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.pay.domain.dto.PayApplyDTO;
import com.foro.pay.domain.dto.PayOrderFormDTO;
import com.foro.pay.domain.po.PayOrder;
import com.foro.pay.enums.PayStatus;
import com.foro.pay.mapper.PayOrderMapper;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PayOrderService extends ServiceImpl<PayOrderMapper, PayOrder> {
    private final UserClient userClient;
    private final RabbitTemplate rabbitTemplate;

    public String applyPayOrder(PayApplyDTO applyDTO) {
        PayOrder old = lambdaQuery().eq(PayOrder::getBizOrderNo, applyDTO.getBizOrderNo()).one();
        if (old == null) {
            PayOrder order = buildPayOrder(applyDTO);
            order.setPayOrderNo(IdWorker.getId());
            save(order);
            return order.getId().toString();
        }
        if (PayStatus.TRADE_SUCCESS.equalsValue(old.getStatus())) {
            throw new BizIllegalException("订单已经支付！");
        }
        if (PayStatus.TRADE_CLOSED.equalsValue(old.getStatus())) {
            throw new BizIllegalException("订单已关闭");
        }
        if (!StringUtils.equals(old.getPayChannelCode(), applyDTO.getPayChannelCode())) {
            PayOrder reset = buildPayOrder(applyDTO).setId(old.getId()).setQrCodeUrl("");
            updateById(reset);
            return reset.getId().toString();
        }
        return old.getId().toString();
    }

    @GlobalTransactional
    public void tryPayOrderByBalance(PayOrderFormDTO form) {
        PayOrder po = getById(form.getId());
        if (po == null || !PayStatus.WAIT_BUYER_PAY.equalsValue(po.getStatus())) {
            throw new BizIllegalException("交易已支付或关闭！");
        }
        userClient.deductMoney(form.getPw(), po.getAmount());
        boolean updated = lambdaUpdate()
                .set(PayOrder::getStatus, PayStatus.TRADE_SUCCESS.getValue())
                .set(PayOrder::getPaySuccessTime, LocalDateTime.now())
                .eq(PayOrder::getId, form.getId())
                .in(PayOrder::getStatus, PayStatus.NOT_COMMIT.getValue(), PayStatus.WAIT_BUYER_PAY.getValue())
                .update();
        if (!updated) {
            throw new BizIllegalException("交易已支付或关闭！");
        }
        try {
            rabbitTemplate.convertAndSend("pay.direct", "pay.success", po.getBizOrderNo());
        } catch (Exception e) {
            log.error("发送支付状态通知失败，订单id：{}", po.getBizOrderNo(), e);
        }
    }

    private PayOrder buildPayOrder(PayApplyDTO dto) {
        return BeanUtils.toBean(dto, PayOrder.class)
                .setPayOverTime(LocalDateTime.now().plusMinutes(120L))
                .setStatus(PayStatus.WAIT_BUYER_PAY.getValue())
                .setBizUserId(UserContext.getUser());
    }
}
