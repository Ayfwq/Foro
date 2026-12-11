package com.foro.item.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.item.domain.po.Item;
import com.foro.item.mapper.ItemMapper;
import com.foro.item.service.IItemService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * <p>
 * 商品表 服务实现类
 * </p>
 *
 * @author Ayfwq
 */
@Service
public class ItemServiceImpl extends ServiceImpl<ItemMapper, Item> implements IItemService {

    @Override
    @Transactional
    public void deductStock(List<OrderDetailDTO> items) {
        for (OrderDetailDTO item : items) {
            if (baseMapper.updateStock(item) != 1) {
                throw new BizIllegalException("库存不足！");
            }
        }
    }

    @Override
    @Transactional
    public void recoverStock(OrderDetailDTO item) {
        if (baseMapper.recoverStock(item) != 1) {
            throw new BizIllegalException("恢复库存失败");
        }
    }

    @Override
    @Transactional
    public List<ItemDTO> queryItemByIds(Collection<Long> ids) {
        return BeanUtils.copyList(listByIds(ids), ItemDTO.class);
    }

    @Override
    public List<ItemDTO> queryRandomSeckillItems(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        List<Item> items = lambdaQuery()
                .eq(Item::getStatus, 1)
                .ge(Item::getStock, 10)
                .gt(Item::getPrice, 0)
                .last("ORDER BY RAND() LIMIT " + safeLimit)
                .list();
        return BeanUtils.copyList(items, ItemDTO.class);
    }
}
