package com.foro.api.dto;

import lombok.Data;

import java.util.List;

@Data
public class SeckillAllocationDTO {
    private String sessionKey;
    private long startsAt;
    private long endsAt;
    private int quantity;
    private List<Long> itemIds;
}
