package com.foro.trade.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.api.client.CartClient;
import com.foro.api.client.AddressClient;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.AddressDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.common.domain.PageDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.CollUtils;
import com.foro.common.utils.UserContext;
import com.foro.trade.constants.MQConstants;
import com.foro.trade.domain.dto.OrderFormDTO;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.domain.po.Order;
import com.foro.trade.domain.po.OrderDetail;
import com.foro.trade.domain.po.OrderLogistics;
import com.foro.trade.domain.vo.MyOrderVO;
import com.foro.trade.mapper.OrderDetailMapper;
import com.foro.trade.mapper.OrderMapper;
import com.foro.trade.mapper.SeckillOrderMapper;
import com.foro.trade.service.IOrderDetailService;
import com.foro.trade.service.IOrderLogisticsService;
import com.foro.trade.service.IOrderService;
import com.foro.trade.service.ISeckillRedisService;
import feign.FeignException;
import io.seata.spring.annotation.GlobalTransactional;
import io.seata.tm.api.transaction.TransactionHookAdapter;
import io.seata.tm.api.transaction.TransactionHookManager;
import lombok.extern.slf4j.Slf4j;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * <p>
 * 服务实现类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements IOrderService {

    private final IOrderDetailService detailService;

    private final CartClient cartClient;

    private final ItemClient itemClient;
    private final AddressClient addressClient;

    private final RabbitTemplate rabbitTemplate;
    private final OrderDetailMapper orderDetailMapper;
    private final IOrderLogisticsService logisticsService;
    private final ISeckillRedisService seckillRedisService;
    private final SeckillOrderMapper seckillOrderMapper;

    private static final int ORDER_PAY_TIMEOUT_MILLIS = 30 * 60 * 1000;

    @Override
    @GlobalTransactional
    public Long createOrder(OrderFormDTO orderFormDTO) {
        boolean clearCart = !Boolean.FALSE.equals(orderFormDTO.getClearCart());
        return createOrder(orderFormDTO, null, null, clearCart, null);
    }

    @Override
    @Transactional
    public Long createSeckillOrder(Long requestId, String sessionKey, SeckillProductDTO product, Long addressId, Integer paymentType) {
        OrderFormDTO form = new OrderFormDTO();
        form.setAddressId(addressId);
        form.setPaymentType(paymentType);
        OrderDetailDTO detail = new OrderDetailDTO();
        detail.setItemId(product.getId());
        detail.setNum(1);
        form.setDetails(List.of(detail));
        ItemDTO snapshot = BeanUtils.copyBean(product, ItemDTO.class);
        snapshot.setPrice(product.getSalePrice());
        snapshot.setStatus(1);
        return createOrder(form, sessionKey, snapshot, false, requestId);
    }

    private Long createOrder(OrderFormDTO orderFormDTO, String sessionKey, ItemDTO snapshot, boolean clearCart, Long requestId) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        if (orderFormDTO == null || CollUtils.isEmpty(orderFormDTO.getDetails())) {
            throw new BadRequestException("下单商品不能为空");
        }
        if (orderFormDTO.getAddressId() == null) {
            throw new BadRequestException("请选择收货地址");
        }

        // 1.合并去重并校验商品数量
        Map<Long, Integer> itemNumMap = new LinkedHashMap<>();
        for (OrderDetailDTO d : orderFormDTO.getDetails()) {
            if (d == null || d.getItemId() == null || d.getNum() == null || d.getNum() <= 0) {
                throw new BadRequestException("商品id和购买数量必须为正数");
            }
            itemNumMap.merge(d.getItemId(), d.getNum(), Integer::sum);
        }
        List<OrderDetailDTO> normalizedDetails = itemNumMap.entrySet().stream()
                .map(entry -> new OrderDetailDTO().setItemId(entry.getKey()).setNum(entry.getValue()))
                .collect(Collectors.toList());
        Set<Long> itemIds = itemNumMap.keySet();

        // 1.3.查询商品并校验状态
        List<ItemDTO> items = snapshot == null ? itemClient.queryItemByIds(itemIds) : List.of(snapshot);
        if (items == null || items.size() < itemIds.size()) {
            throw new BadRequestException("部分商品不存在");
        }
        for (ItemDTO item : items) {
            if (!Integer.valueOf(1).equals(item.getStatus())) {
                throw new BadRequestException("商品【" + item.getName() + "】已下架");
            }
            if (item.getPrice() == null || item.getPrice() <= 0) {
                throw new BadRequestException("商品价格异常");
            }
        }

        // 1.4.基于商品价格、购买数量计算商品总价：totalFee
        int total = 0;
        for (ItemDTO item : items) {
            int itemPrice = item.getPrice();
            total += itemPrice * itemNumMap.get(item.getId());
        }
        LocalDateTime now = LocalDateTime.now();
        Order order = new Order();
        // 秒杀重投复用订单主键，普通下单仍由 MyBatis-Plus 生成。
        order.setId(requestId);
        order.setTotalFee(total);
        order.setPaymentType(orderFormDTO.getPaymentType() == null ? 3 : orderFormDTO.getPaymentType());
        order.setUserId(userId);
        order.setStatus(1);
        order.setCreateTime(now);
        order.setUpdateTime(now);
        save(order);

        // 2.保存订单详情
        List<OrderDetail> details = buildDetails(order.getId(), items, itemNumMap);
        detailService.saveBatch(details);

        // 2.1.校验并保存收货地址
        AddressDTO address;
        try {
            address = addressClient.findAddressById(orderFormDTO.getAddressId());
        } catch (FeignException e) {
            throw new BadRequestException(extractFeignMessage(e, "收货地址无效或不属于当前用户"), e);
        }
        if (address == null) {
            throw new BadRequestException("收货地址不存在");
        }
        OrderLogistics logistics = new OrderLogistics();
        logistics.setOrderId(order.getId());
        logistics.setContact(address.getContact());
        logistics.setMobile(address.getMobile());
        logistics.setProvince(address.getProvince());
        logistics.setCity(address.getCity());
        logistics.setTown(address.getTown());
        logistics.setStreet(address.getStreet());
        logisticsService.save(logistics);

        // 3.清理购物车商品
        if (clearCart) {
            cartClient.deleteCartItemByIds(itemIds);
        }

        // 4.扣减库存
        try {
            if (sessionKey == null) {
                itemClient.deductStock(normalizedDetails);
            } else {
                itemClient.consumeSeckillStock(sessionKey, snapshot.getId(), order.getId());
                seckillOrderMapper.insert(order.getId(), sessionKey);
            }
        } catch (FeignException e) {
            throw new BadRequestException(extractFeignMessage(e, "库存不足！"), e);
        } catch (Exception e) {
            throw new BadRequestException("库存不足！", e);
        }

        // 5.发送延迟消息，30 分钟后检查未支付订单并自动关闭
        rabbitTemplate.convertAndSend(
                MQConstants.DELAY_EXCHANGE_NAME,
                MQConstants.DELAY_ORDER_KEY,
                order.getId(),
                message -> {
                    message.getMessageProperties().setDelay(ORDER_PAY_TIMEOUT_MILLIS);
                    return message;
                }
        );
        return order.getId();
    }

    @Override
    @Transactional
    public void markOrderPaySuccess(Long orderId) {
        lambdaUpdate()
                .set(Order::getStatus, 2)
                .set(Order::getPayTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 1)
                .update();
    }

    @Override
    @GlobalTransactional
    public void cancelOrder(Long orderId) {
        // 1.查询并仅允许关闭未支付(status=1)的订单，防止并发重复取消或误关闭已支付订单
        Order order = getById(orderId);
        if (order == null || !Integer.valueOf(1).equals(order.getStatus())) {
            return;
        }
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, 5)
                .set(Order::getCloseTime, LocalDateTime.now())
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 1)
                .update();
        if (!updated) {
            return;
        }

        // 2.恢复库存
        List<OrderDetail> orderDetails = orderDetailMapper.selectList(new LambdaQueryWrapper<OrderDetail>()
                .eq(OrderDetail::getOrderId, orderId));
        String sessionKey = seckillOrderMapper.findSession(orderId);
        if (sessionKey != null) {
            Long itemId = orderDetails.get(0).getItemId();
            if (itemClient.restoreSeckillStock(sessionKey, itemId)) {
                afterCancelCommit(orderId, () -> seckillRedisService.restoreAllocatedOrder(orderId, sessionKey, itemId));
            }
            return;
        }
        for (OrderDetail orderDetail : orderDetails) {
            OrderDetailDTO item = new OrderDetailDTO();
            item.setItemId(orderDetail.getItemId());
            item.setNum(orderDetail.getNum());
            itemClient.recoverStock(item);
        }
    }

    private void afterCancelCommit(Long orderId, Runnable restoreRedis) {
        TransactionHookManager.registerHook(new TransactionHookAdapter() {
            @Override
            public void afterCommit() {
                try {
                    restoreRedis.run();
                } catch (RuntimeException e) {
                    log.error("订单已关闭但活动缓存库存回补失败，订单号 {}", orderId, e);
                }
            }
        });
    }

    @Override
    public PageDTO<MyOrderVO> queryMyOrders(Integer status, Integer pageNo, Integer pageSize) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        int safePageNo = (pageNo == null || pageNo < 1) ? 1 : pageNo;
        int safePageSize = (pageSize == null || pageSize < 1) ? 10 : Math.min(pageSize, 50);

        Page<Order> page = lambdaQuery()
                .eq(Order::getUserId, userId)
                .eq(status != null, Order::getStatus, status)
                .orderByDesc(Order::getCreateTime)
                .page(new Page<>(safePageNo, safePageSize));
        List<Order> orders = page.getRecords();
        if (CollUtils.isEmpty(orders)) {
            return PageDTO.empty(page);
        }

        List<Long> orderIds = orders.stream().map(Order::getId).collect(Collectors.toList());
        Map<Long, List<MyOrderVO.OrderDetailItemVO>> detailMap = orderDetailMapper.selectList(
                new LambdaQueryWrapper<OrderDetail>().in(OrderDetail::getOrderId, orderIds)
        ).stream().collect(Collectors.groupingBy(
                OrderDetail::getOrderId,
                Collectors.mapping(d -> BeanUtils.copyBean(d, MyOrderVO.OrderDetailItemVO.class), Collectors.toList())
        ));

        Map<Long, MyOrderVO.OrderLogisticsVO> logisticsMap = logisticsService.lambdaQuery()
                .in(OrderLogistics::getOrderId, orderIds)
                .list()
                .stream()
                .collect(Collectors.toMap(
                        OrderLogistics::getOrderId,
                        l -> BeanUtils.copyBean(l, MyOrderVO.OrderLogisticsVO.class),
                        (a, b) -> a
                ));

        List<MyOrderVO> result = new ArrayList<>(orders.size());
        for (Order order : orders) {
            MyOrderVO vo = BeanUtils.copyBean(order, MyOrderVO.class);
            vo.setDetails(detailMap.getOrDefault(order.getId(), Collections.emptyList()));
            vo.setLogistics(logisticsMap.get(order.getId()));
            result.add(vo);
        }
        return PageDTO.of(page, result);
    }

    @Override
    @Transactional
    public void confirmOrder(Long orderId) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        Order order = getById(orderId);
        if (order == null) {
            throw new BadRequestException("订单不存在");
        }
        if (!userId.equals(order.getUserId())) {
            throw new BadRequestException("无权操作该订单");
        }
        if (!Integer.valueOf(3).equals(order.getStatus())) {
            throw new BadRequestException("仅已发货订单可确认收货");
        }
        LocalDateTime now = LocalDateTime.now();
        boolean updated = lambdaUpdate()
                .set(Order::getStatus, 4)
                .set(Order::getEndTime, now)
                .set(Order::getUpdateTime, now)
                .eq(Order::getId, orderId)
                .eq(Order::getStatus, 3)
                .update();
        if (!updated) {
            throw new BadRequestException("订单状态已变化，请刷新页面");
        }
    }

    private String extractFeignMessage(FeignException e, String fallback) {
        try {
            String body = e.contentUTF8();
            if (body != null && body.contains("\"msg\"")) {
                String msg = JSONUtil.parseObj(body).getStr("msg");
                if (msg != null && !msg.isBlank()) {
                    return msg;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private List<OrderDetail> buildDetails(Long orderId, List<ItemDTO> items, Map<Long, Integer> numMap) {
        List<OrderDetail> details = new ArrayList<>(items.size());
        for (ItemDTO item : items) {
            OrderDetail detail = new OrderDetail();
            detail.setName(item.getName());
            detail.setSpec(item.getSpec());
            detail.setPrice(item.getPrice());
            detail.setNum(numMap.get(item.getId()));
            detail.setItemId(item.getId());
            detail.setImage(item.getImage());
            detail.setOrderId(orderId);
            details.add(detail);
        }
        return details;
    }
}
