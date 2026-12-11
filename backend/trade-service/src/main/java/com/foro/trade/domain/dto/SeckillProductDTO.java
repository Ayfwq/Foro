package com.foro.trade.domain.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

/**
 * 场次商品快照，价格以分计，库存字段表示本场活动余量。
 */
@Data
@ApiModel(description = "秒杀商品")
public class SeckillProductDTO {
    @ApiModelProperty("商品 ID")
    private Long id;
    @ApiModelProperty("商品名称")
    private String name;
    @ApiModelProperty("原价，单位为分")
    private Integer originalPrice;
    @ApiModelProperty("秒杀价，单位为分")
    private Integer salePrice;
    @ApiModelProperty("商品图片")
    private String image;
    @ApiModelProperty("商品规格")
    private String spec;
    @ApiModelProperty("本场剩余库存")
    private Integer stock;
}
