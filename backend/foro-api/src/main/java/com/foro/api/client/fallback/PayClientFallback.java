package com.foro.api.client.fallback;

import com.foro.api.client.PayClient;
import com.foro.api.dto.PayOrderDTO;
import com.foro.common.exception.BizIllegalException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

@Slf4j
public class PayClientFallback implements FallbackFactory<PayClient> {
    @Override
    public PayClient create(Throwable cause) {
        return new PayClient() {
            @Override
            public PayOrderDTO queryPayOrderByBizOrderNo(Long id) {
                log.error("远程调用PayClient#queryPayOrderByBizOrderNo失败，订单id：{}", id, cause);
                throw new BizIllegalException("查询支付单异常", cause);
            }
        };
    }
}
