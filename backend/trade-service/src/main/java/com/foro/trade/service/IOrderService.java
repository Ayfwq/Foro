package com.foro.trade.service;

import com.foro.trade.domain.dto.SeckillProductDTO;
import com.baomidou.mybatisplus.extension.service.IService;
import com.foro.common.domain.PageDTO;
import com.foro.trade.domain.dto.OrderFormDTO;
import com.foro.trade.domain.po.Order;
import com.foro.trade.domain.vo.MyOrderVO;


/**
 * <p>
 *  服务类
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
public interface IOrderService extends IService<Order> {

    Long createOrder(OrderFormDTO orderFormDTO);

    Long createSeckillOrder(Long requestId, String sessionKey, SeckillProductDTO product, Long addressId, Integer paymentType);

    void markOrderPaySuccess(Long orderId);

    void cancelOrder(Long orderId);

    PageDTO<MyOrderVO> queryMyOrders(Integer status, Integer pageNo, Integer pageSize);

    void confirmOrder(Long orderId);
}
