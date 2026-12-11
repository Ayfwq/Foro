package com.foro.trade.controller;

import com.foro.api.client.PayClient;
import com.foro.api.dto.PayOrderDTO;
import com.foro.common.domain.PageDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.BeanUtils;
import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.OrderFormDTO;
import com.foro.trade.domain.po.Order;
import com.foro.trade.domain.vo.MyOrderVO;
import com.foro.trade.domain.vo.OrderVO;
import com.foro.trade.service.IOrderService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiImplicitParam;
import io.swagger.annotations.ApiOperation;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.annotations.Param;
import org.springframework.web.bind.annotation.*;

@Api(tags = "订单管理接口")
@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {
    private final IOrderService orderService;
    private final PayClient payClient;

    @ApiOperation("分页查询当前用户订单列表")
    @GetMapping("/my")
    public PageDTO<MyOrderVO> queryMyOrders(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,
            @RequestParam(value = "pageSize", defaultValue = "10") Integer pageSize) {
        return orderService.queryMyOrders(status, pageNo, pageSize);
    }

    @ApiOperation("根据id查询订单")
    @GetMapping("{id}")
    public OrderVO queryOrderById(@Param ("订单id")@PathVariable("id") Long orderId) {
        Order order = orderService.getById(orderId);
        if (order == null) {
            throw new BadRequestException("订单不存在");
        }
        Long userId = UserContext.getUser();
        if (userId != null && !userId.equals(order.getUserId())) {
            throw new BadRequestException("无权访问该订单");
        }
        return BeanUtils.copyBean(order, OrderVO.class);
    }

    @ApiOperation("创建订单")
    @PostMapping
    public Long createOrder(@RequestBody OrderFormDTO orderFormDTO){
        return orderService.createOrder(orderFormDTO);
    }

    @ApiOperation("标记订单已支付")
    @ApiImplicitParam(name = "orderId", value = "订单id", paramType = "path")
    @PutMapping("/{orderId}")
    public void markOrderPaySuccess(@PathVariable("orderId") Long orderId) {
        Order order = orderService.getById(orderId);
        if (order == null) {
            throw new BadRequestException("订单不存在");
        }
        Long userId = UserContext.getUser();
        if (userId != null && !userId.equals(order.getUserId())) {
            throw new BadRequestException("无权操作该订单");
        }
        PayOrderDTO payOrder = payClient.queryPayOrderByBizOrderNo(orderId);
        if (payOrder == null || !Integer.valueOf(3).equals(payOrder.getStatus())) {
            throw new BadRequestException("订单尚未完成支付");
        }
        orderService.markOrderPaySuccess(orderId);
    }

    @ApiOperation("取消未支付订单")
    @PutMapping("/{orderId}/cancel")
    public void cancelMyOrder(@PathVariable("orderId") Long orderId) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        Order order = orderService.getById(orderId);
        if (order == null) {
            throw new BadRequestException("订单不存在");
        }
        if (!userId.equals(order.getUserId())) {
            throw new BadRequestException("无权操作该订单");
        }
        if (!Integer.valueOf(1).equals(order.getStatus())) {
            throw new BadRequestException("仅待付款订单可取消");
        }
        orderService.cancelOrder(orderId);
    }

    @ApiOperation("确认收货")
    @PutMapping("/{orderId}/confirm")
    public void confirmOrder(@PathVariable("orderId") Long orderId) {
        orderService.confirmOrder(orderId);
    }
}
