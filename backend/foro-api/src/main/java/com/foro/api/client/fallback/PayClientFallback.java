package com.foro.api.client.fallback;

import com.foro.api.client.PayClient;
import org.springframework.cloud.openfeign.FallbackFactory;

public class PayClientFallback implements FallbackFactory<PayClient> {
    @Override
    public PayClient create(Throwable cause) {
        return id -> null;
    }
}
