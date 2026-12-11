package com.foro.cart.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.cart.config.CartProperties;
import com.foro.cart.domain.dto.CartFormDTO;
import com.foro.cart.domain.po.Cart;
import com.foro.cart.domain.vo.CartVO;
import com.foro.cart.mapper.CartMapper;
import com.foro.cart.service.ICartService;
import com.foro.common.exception.BadRequestException;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.CollUtils;
import com.foro.common.utils.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * <p>
 * 订单详情表 服务实现类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
@Service
@RequiredArgsConstructor
public class CartServiceImpl extends ServiceImpl<CartMapper, Cart> implements ICartService {

    private final ItemClient itemClient;

    private final CartProperties cartProperties;

    @Override
    public void addItem2Cart(CartFormDTO cartFormDTO) {
        // 1.获取登录用户
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        if (cartFormDTO.getItemId() == null) {
            throw new BadRequestException("商品id不能为空");
        }

        // 2.判断是否已经存在
        if (checkItemExists(cartFormDTO.getItemId(), userId)) {
            // 2.1.存在，则更新数量
            baseMapper.updateNum(cartFormDTO.getItemId(), userId);
            return;
        }
        // 2.2.不存在，判断是否超过购物车数量
        checkCartsFull(userId);

        List<ItemDTO> items = itemClient.queryItemByIds(Collections.singletonList(cartFormDTO.getItemId()));
        if (CollUtils.isEmpty(items) || !Integer.valueOf(1).equals(items.get(0).getStatus())) {
            throw new BadRequestException("商品不存在或已下架");
        }
        ItemDTO item = items.get(0);

        // 3.新增购物车条目
        // 3.1.转换PO
        Cart cart = BeanUtils.copyBean(cartFormDTO, Cart.class);
        cart.setName(item.getName());
        cart.setPrice(item.getPrice());
        cart.setImage(item.getImage());
        if (StrUtil.isBlank(cart.getSpec())) {
            cart.setSpec(StrUtil.isBlank(item.getSpec()) ? "{}" : item.getSpec());
        }
        cart.setNum(1);
        // 3.2.保存当前用户
        cart.setUserId(userId);
        // 3.3.保存到数据库
        save(cart);
    }

    @Override
    public List<CartVO> queryMyCarts() {
        // 1.查询我的购物车列表
        List<Cart> carts = lambdaQuery().eq(Cart::getUserId, UserContext.getUser()).list();
        if (CollUtils.isEmpty(carts)) {
            return CollUtils.emptyList();
        }

        // 2.转换VO
        List<CartVO> vos = BeanUtils.copyList(carts, CartVO.class);

        // 3.处理VO中的商品信息
        handleCartItems(vos);

        // 4.返回
        return vos;
    }

    private void handleCartItems(List<CartVO> vos) {
        Set<Long> itemIds = vos.stream().map(CartVO::getItemId).collect(Collectors.toSet());
        // 2.查询商品
//        //根据服务名称获取服务的实例列表
//        List<ServiceInstance> instances = discoveryClient.getInstances("item-service");
//        if (CollUtils.isEmpty(instances)) {
//            return;
//        }
//        //使用随机数进行负载均衡，从实例列表中挑选一个实例
//        ServiceInstance instance = instances.get(RandomUtil.randomInt(instances.size()));
//
//        //利用RestTemplate发起HTTP请求，得到http的响应
//        ResponseEntity<List<ItemDTO>> response = restTemplate.exchange(
//                instance.getUri() + "/items?ids={ids}",
//                HttpMethod.GET,
//                null,
//                new ParameterizedTypeReference<List<ItemDTO>>() {
//                },
//                Map.of("ids", CollUtils.join(itemIds, ","))
//        );
//        //解析响应
//        if (!response.getStatusCode().is2xxSuccessful()) {
//            // 查询失败，直接结束
//            return;
//        }
//        List<ItemDTO> items = response.getBody();
        List<ItemDTO> items = itemClient.queryItemByIds(itemIds);
        if (CollUtils.isEmpty(items)) {
            return;
        }
        // 3.转为 id 到 item的map
        Map<Long, ItemDTO> itemMap = items.stream().collect(Collectors.toMap(ItemDTO::getId, Function.identity()));
        // 4.写入vo
        for (CartVO v : vos) {
            ItemDTO item = itemMap.get(v.getItemId());
            if (item == null) {
                continue;
            }
            v.setNewPrice(item.getPrice());
            v.setStatus(item.getStatus());
            v.setStock(item.getStock());
        }
    }

    @Override
    @Transactional
    public void removeByItemIds(Collection<Long> itemIds) {
        // 1.构建删除条件，userId和itemId
        QueryWrapper<Cart> queryWrapper = new QueryWrapper<Cart>();
        queryWrapper.lambda()
                .eq(Cart::getUserId, UserContext.getUser())
                .in(Cart::getItemId, itemIds);
        // 2.删除
        remove(queryWrapper);
    }

    private void checkCartsFull(Long userId) {
        int count = Math.toIntExact(lambdaQuery().eq(Cart::getUserId, userId).count());
        if (count >= cartProperties.getMaxItems()) {
            throw new BizIllegalException(StrUtil.format("购物车商品数量不能超过{}", cartProperties.getMaxItems()));
        }
    }

    private boolean checkItemExists(Long itemId, Long userId) {
        int count = Math.toIntExact(lambdaQuery()
                .eq(Cart::getUserId, userId)
                .eq(Cart::getItemId, itemId)
                .count());
        return count > 0;
    }
}
