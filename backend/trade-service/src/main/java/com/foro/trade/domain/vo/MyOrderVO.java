package com.foro.trade.domain.vo;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@ApiModel(description = "我的订单列表VO")
public class MyOrderVO {
    @ApiModelProperty("订单id")
    private Long id;
    @ApiModelProperty("总金额，单位为分")
    private Integer totalFee;
    @ApiModelProperty("支付类型，1、支付宝，2、微信，3、扣减余额")
    private Integer paymentType;
    @ApiModelProperty("用户id")
    private Long userId;
    @ApiModelProperty("订单的状态，1、未付款 2、已付款,未发货 3、已发货,未确认 4、确认收货，交易成功 5、交易取消，订单关闭 6、交易结束，已评价")
    private Integer status;
    @ApiModelProperty("创建时间")
    private LocalDateTime createTime;
    @ApiModelProperty("支付时间")
    private LocalDateTime payTime;
    @ApiModelProperty("发货时间")
    private LocalDateTime consignTime;
    @ApiModelProperty("交易完成时间")
    private LocalDateTime endTime;
    @ApiModelProperty("交易关闭时间")
    private LocalDateTime closeTime;
    @ApiModelProperty("评价时间")
    private LocalDateTime commentTime;
    @ApiModelProperty("订单商品明细")
    private List<OrderDetailItemVO> details;
    @ApiModelProperty("收货与物流信息")
    private OrderLogisticsVO logistics;

    @Data
    public static class OrderDetailItemVO {
        private Long id;
        private Long itemId;
        private Integer num;
        private String name;
        private String spec;
        private Integer price;
        private String image;
    }

    @Data
    public static class OrderLogisticsVO {
        private String logisticsNumber;
        private String logisticsCompany;
        private String contact;
        private String mobile;
        private String province;
        private String city;
        private String town;
        private String street;
    }
}
