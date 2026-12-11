package com.foro.cart.service;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.cart.config.CartProperties;
import com.foro.cart.domain.dto.CartFormDTO;
import com.foro.cart.domain.po.Cart;
import com.foro.cart.domain.vo.CartVO;
import com.foro.cart.mapper.CartMapper;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.CollUtils;
import com.foro.common.utils.UserContext;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CartService extends ServiceImpl<CartMapper, Cart> {
    private final ItemClient itemClient;
    private final CartProperties cartProperties;

    public void addItem2Cart(CartFormDTO cartFormDTO) {
        Long userId = UserContext.getUser();
        if (lambdaQuery().eq(Cart::getUserId, userId).eq(Cart::getItemId, cartFormDTO.getItemId()).count() > 0) {
            baseMapper.updateNum(cartFormDTO.getItemId(), userId);
            return;
        }
        if (lambdaQuery().eq(Cart::getUserId, userId).count() >= cartProperties.getMaxItems()) {
            throw new BizIllegalException(StrUtil.format("购物车商品数量不能超过{}", cartProperties.getMaxItems()));
        }
        Cart cart = BeanUtils.copyBean(cartFormDTO, Cart.class);
        cart.setUserId(userId);
        save(cart);
    }

    @GlobalTransactional
    public List<CartVO> queryMyCarts() {
        List<Cart> carts = lambdaQuery().eq(Cart::getUserId, UserContext.getUser()).list();
        if (CollUtils.isEmpty(carts)) {
            return CollUtils.emptyList();
        }
        List<CartVO> vos = BeanUtils.copyList(carts, CartVO.class);
        List<ItemDTO> items = itemClient.queryItemByIds(vos.stream().map(CartVO::getItemId).collect(Collectors.toSet()));
        if (CollUtils.isEmpty(items)) {
            return vos;
        }
        Map<Long, ItemDTO> itemMap = items.stream().collect(Collectors.toMap(ItemDTO::getId, Function.identity()));
        for (CartVO v : vos) {
            ItemDTO item = itemMap.get(v.getItemId());
            if (item != null) {
                v.setNewPrice(item.getPrice());
                v.setStatus(item.getStatus());
                v.setStock(item.getStock());
            }
        }
        return vos;
    }

    @Transactional
    public void removeByItemIds(Collection<Long> itemIds) {
        remove(Wrappers.<Cart>lambdaQuery()
                .eq(Cart::getUserId, UserContext.getUser())
                .in(Cart::getItemId, itemIds));
    }
}
