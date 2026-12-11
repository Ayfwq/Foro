package com.foro.trade.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.baomidou.mybatisplus.extension.toolkit.Db;
import com.foro.api.client.CartClient;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.OrderDetailDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.UserContext;
import com.foro.trade.constants.MQConstants;
import com.foro.trade.domain.dto.OrderFormDTO;
import com.foro.trade.domain.po.Order;
import com.foro.trade.domain.po.OrderDetail;
import com.foro.trade.mapper.OrderDetailMapper;
import com.foro.trade.mapper.OrderMapper;
import io.seata.spring.annotation.GlobalTransactional;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderService extends ServiceImpl<OrderMapper, Order> {
    private final CartClient cartClient;
    private final ItemClient itemClient;
    private final RabbitTemplate rabbitTemplate;
    private final OrderDetailMapper orderDetailMapper;

    @GlobalTransactional
    public Long createOrder(OrderFormDTO orderFormDTO) {
        List<OrderDetailDTO> detailDTOs = orderFormDTO.getDetails();
        Map<Long, Integer> numMap = detailDTOs.stream()
                .collect(Collectors.toMap(OrderDetailDTO::getItemId, OrderDetailDTO::getNum));
        Set<Long> itemIds = numMap.keySet();

        List<ItemDTO> items = itemClient.queryItemByIds(itemIds);
        if (items == null || items.size() < itemIds.size()) {
            throw new BadRequestException("商品不存在");
        }
        if (items.stream().anyMatch(item -> !Integer.valueOf(1).equals(item.getStatus()))) {
            throw new BadRequestException("订单包含已下架商品，请重新选择");
        }

        int total = items.stream().mapToInt(item -> item.getPrice() * numMap.get(item.getId())).sum();
        Order order = new Order()
                .setTotalFee(total)
                .setPaymentType(orderFormDTO.getPaymentType())
                .setUserId(UserContext.getUser())
                .setStatus(1);
        save(order);

        List<OrderDetail> details = items.stream().map(item -> new OrderDetail()
                .setOrderId(order.getId())
                .setItemId(item.getId())
                .setNum(numMap.get(item.getId()))
                .setName(item.getName())
                .setSpec(item.getSpec())
                .setPrice(item.getPrice())
                .setImage(item.getImage())).collect(Collectors.toList());
        Db.saveBatch(details);

        cartClient.deleteCartItemByIds(itemIds);
        try {
            itemClient.deductStock(detailDTOs);
        } catch (Exception e) {
            throw new RuntimeException("库存不足！");
        }

        rabbitTemplate.convertAndSend(MQConstants.DELAY_EXCHANGE_NAME, MQConstants.DELAY_ORDER_KEY, order.getId(),
                message -> {
                    message.getMessageProperties().setDelay(10000);
                    return message;
                });
        return order.getId();
    }

    @Transactional
    public void markOrderPaySuccess(Long orderId) {
        updateById(new Order().setId(orderId).setStatus(2).setPayTime(LocalDateTime.now()));
    }

    public void cancelOrder(Long orderId) {
        Order order = getById(orderId);
        if (order == null || order.getStatus() == 5) {
            return;
        }
        updateById(new Order().setId(orderId).setStatus(5));

        List<OrderDetail> details = orderDetailMapper.selectList(
                Wrappers.<OrderDetail>lambdaQuery().eq(OrderDetail::getOrderId, orderId));
        if (details.isEmpty()) {
            return;
        }
        Map<Long, Integer> qtyByItem = details.stream()
                .collect(Collectors.toMap(OrderDetail::getItemId, OrderDetail::getNum, Integer::sum));
        for (ItemDTO item : itemClient.queryItemByIds(qtyByItem.keySet())) {
            Integer qty = qtyByItem.get(item.getId());
            if (qty != null) {
                item.setStock(item.getStock() + qty);
                itemClient.recoverItem(item);
            }
        }
    }
}
