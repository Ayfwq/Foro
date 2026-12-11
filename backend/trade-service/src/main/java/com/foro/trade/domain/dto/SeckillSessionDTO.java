package com.foro.trade.domain.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import java.util.List;

/**
 * 单场秒杀的响应，包含日期、开抢时间、状态和商品列表。
 */
@Data
@ApiModel(description = "秒杀场次")
public class SeckillSessionDTO {
    @ApiModelProperty("场次日期")
    private String date;
    @ApiModelProperty("开始时间")
    private String time;
    @ApiModelProperty("场次状态")
    private String status;
    @ApiModelProperty("本场商品")
    private List<SeckillProductDTO> products;
}
