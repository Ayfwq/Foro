package com.foro.item.service;

import cn.hutool.json.JSONUtil;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.item.mapper.ItemMapper;
import com.foro.item.mapper.SeckillStockMapper;
import io.seata.spring.annotation.GlobalLock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeckillStockService {
    private final ItemMapper itemMapper;
    private final SeckillStockMapper stockMapper;

    @GlobalLock
    @Transactional
    public List<ItemDTO> allocate(SeckillAllocationDTO request) {
        if (request.getQuantity() <= 0 || request.getEndsAt() <= request.getStartsAt()
                || now() >= request.getStartsAt()) {
            return Collections.emptyList();
        }
        String key = request.getSessionKey();
        stockMapper.createSession(key, request.getStartsAt(), request.getEndsAt());
        SeckillStockMapper.Session session = requireSession(key);
        if (session.isSettled() || now() >= session.getStartsAt()) {
            return Collections.emptyList();
        }
        List<SeckillStockMapper.Allocation> existing = stockMapper.lockAllocations(key);
        if (!existing.isEmpty()) {
            return existing.stream().map(row -> JSONUtil.toBean(row.getSnapshot(), ItemDTO.class))
                    .collect(Collectors.toList());
        }

        return request.getItemIds().stream().distinct().sorted()
                .filter(id -> stockMapper.allocate(id, request.getQuantity()) == 1)
                .map(id -> {
                    ItemDTO snapshot = BeanUtils.copyBean(itemMapper.selectById(id), ItemDTO.class);
                    snapshot.setStock(request.getQuantity());
                    stockMapper.insertAllocation(key, id, request.getQuantity(), JSONUtil.toJsonStr(snapshot));
                    return snapshot;
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void consume(String key, long itemId, long orderId) {
        long now = now();
        if (stockMapper.insertConsumeLog(orderId, key, itemId, now) == 0) {
            return;
        }
        if (stockMapper.consumeConditional(key, itemId, now) != 1) {
            throw new BizIllegalException("秒杀场次已结束或活动库存不足");
        }
    }

    @Transactional
    public boolean restore(String key, long itemId) {
        SeckillStockMapper.Session session = requireSession(key);
        if (session.isSettled()) {
            returnToRegularStock(itemId, 1);
            return false;
        }
        if (stockMapper.restore(key, itemId) != 1) {
            throw new BizIllegalException("秒杀订单库存回补失败");
        }
        return now() < session.getEndsAt();
    }

    public List<String> findExpired() {
        return stockMapper.findExpired();
    }

    @GlobalLock
    @Transactional
    public void settle(String key) {
        SeckillStockMapper.Session session = requireSession(key);
        if (session.isSettled() || now() < session.getEndsAt()) {
            return;
        }
        for (SeckillStockMapper.Allocation allocation : stockMapper.lockAllocations(key)) {
            stockMapper.clearBalance(key, allocation.getItemId());
            if (allocation.getRemaining() > 0) {
                returnToRegularStock(allocation.getItemId(), allocation.getRemaining());
            }
        }
        stockMapper.markSettled(key);
    }

    private SeckillStockMapper.Session requireSession(String key) {
        SeckillStockMapper.Session session = stockMapper.lockSession(key);
        if (session == null) {
            throw new BizIllegalException("秒杀场次不存在");
        }
        return session;
    }

    private void returnToRegularStock(long itemId, int quantity) {
        OrderDetailDTO detail = new OrderDetailDTO().setItemId(itemId).setNum(quantity);
        if (itemMapper.recoverStock(detail) != 1) {
            throw new BizIllegalException("归还普通库存失败");
        }
    }

    private long now() {
        return Instant.now().getEpochSecond();
    }
}
