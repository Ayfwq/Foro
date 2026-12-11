package com.foro.trade.domain.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

/**
 * 秒杀下单表单，携带商品 ID、场次、收货地址和支付类型。
 */
@Data
@ApiModel(description = "秒杀下单表单")
public class SeckillOrderFormDTO {
    @NotNull
    @ApiModelProperty("商品 ID")
    private Long itemId;
    @NotBlank
    @ApiModelProperty("场次时间，格式 HH:mm")
    private String time;
    @NotNull
    @ApiModelProperty("收货地址 ID")
    private Long addressId;
    @ApiModelProperty("支付类型，默认余额支付")
    private Integer paymentType = 3;
}
