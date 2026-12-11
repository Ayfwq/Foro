package com.foro.item.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.item.domain.po.Item;
import com.foro.item.mapper.ItemMapper;
import com.foro.item.search.ItemSearchOutbox;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ItemService extends ServiceImpl<ItemMapper, Item> {
    private final ItemSearchOutbox searchOutbox;

    @Transactional
    public void createItem(ItemDTO input) {
        searchOutbox.lockForCatalogChange();
        Item item = BeanUtils.copyBean(input, Item.class);
        if (save(item)) {
            searchOutbox.recordChange(item.getId());
        }
    }

    @Transactional
    public void editItem(ItemDTO input) {
        searchOutbox.lockForCatalogChange();
        Item item = BeanUtils.copyBean(input, Item.class).setStatus(null);
        if (updateById(item)) {
            searchOutbox.recordChange(item.getId());
        }
    }

    @Transactional
    public void changeItemStatus(Long id, Integer status) {
        searchOutbox.lockForCatalogChange();
        if (updateById(new Item().setId(id).setStatus(status))) {
            searchOutbox.recordChange(id);
        }
    }

    @Transactional
    public void deleteItem(Long id) {
        searchOutbox.lockForCatalogChange();
        if (removeById(id)) {
            searchOutbox.recordChange(id);
        }
    }

    @Transactional
    public void deductStock(List<OrderDetailDTO> items) {
        for (OrderDetailDTO item : items.stream()
                .sorted(Comparator.comparing(OrderDetailDTO::getItemId)).collect(Collectors.toList())) {
            if (item.getNum() == null || item.getNum() < 1 || baseMapper.updateStock(item) != 1) {
                throw new BizIllegalException("商品已下架、库存不足或购买数量无效");
            }
        }
    }

    public List<ItemDTO> queryItemByIds(Collection<Long> ids) {
        return BeanUtils.copyList(listByIds(ids), ItemDTO.class);
    }
}
