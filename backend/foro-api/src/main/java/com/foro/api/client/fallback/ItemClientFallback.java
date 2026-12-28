package com.foro.api.client.fallback;

import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.CollUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;

import java.util.Collection;
import java.util.List;

@Slf4j
public class ItemClientFallback implements FallbackFactory<ItemClient> {
    @Override
    public ItemClient create(Throwable cause) {
        return new ItemClient() {
            @Override
            public List<ItemDTO> queryItemByIds(Collection<Long> ids) {
                log.error("远程调用ItemClient#queryItemByIds方法出现异常，参数：{}", ids, cause);
                // 查询购物车允许失败，查询失败，返回空集合
                return CollUtils.emptyList();
            }

            @Override
            public List<ItemDTO> queryRandomSeckillItems(int limit) {
                throw new BizIllegalException(cause);
            }

            @Override
            public List<ItemDTO> allocateSeckillStock(SeckillAllocationDTO request) {
                throw new BizIllegalException(cause);
            }

            @Override
            public void consumeSeckillStock(String sessionKey, long itemId, Long orderId) {
                throw new BizIllegalException(cause);
            }

            @Override
            public boolean restoreSeckillStock(String sessionKey, long itemId) {
                throw new BizIllegalException(cause);
            }

            @Override
            public List<String> findExpiredSeckillSessions() {
                throw new BizIllegalException(cause);
            }

            @Override
            public void settleSeckillStock(String sessionKey) {
                throw new BizIllegalException(cause);
            }

            @Override
            public void deductStock(List<OrderDetailDTO> items) {
                // 库存扣减业务需要触发事务回滚，查询失败，抛出异常
                throw new BizIllegalException(cause);
            }

            @Override
            public void recoverItem(ItemDTO item) {
                log.error("远程调用recoverItem方法出现异常，参数：{}", item, cause);
            }

            @Override
            public void recoverStock(OrderDetailDTO item) {
                throw new BizIllegalException(cause);
            }
        };
    }
}
