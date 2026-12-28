package com.foro.trade.domain.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Value;

@Value
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SeckillResult {
    String requestId;
    String status;
    String orderId;
    String message;

    public SeckillResult(String requestId, String status, String orderId) {
        this(requestId, status, orderId, null);
    }
}
