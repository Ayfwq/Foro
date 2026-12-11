package com.foro.common.domain;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.experimental.Accessors;

import javax.validation.constraints.Min;

@Data
@ApiModel(description = "分页查询条件")
@Accessors(chain = true)
public class PageQuery {
    @ApiModelProperty("页码")
    @Min(value = 1, message = "页码不能小于1")
    private Integer pageNo = 1;
    @ApiModelProperty("每页数量")
    @Min(value = 1, message = "每页查询数量不能小于1")
    private Integer pageSize = 20;
    @ApiModelProperty("是否升序")
    private Boolean isAsc = true;
    @ApiModelProperty("排序方式")
    private String sortBy;

    public int from() {
        return (pageNo - 1) * pageSize;
    }

    public <T> Page<T> toMpPage(OrderItem... orderItems) {
        Page<T> page = new Page<>(pageNo, pageSize);
        if (orderItems != null && orderItems.length > 0) {
            page.addOrder(orderItems);
        } else if (StrUtil.isNotEmpty(sortBy)) {
            page.addOrder(isAsc ? OrderItem.asc(sortBy) : OrderItem.desc(sortBy));
        }
        return page;
    }

    public <T> Page<T> toMpPage(String defaultSortBy, boolean isAsc) {
        String col = StrUtil.isBlank(sortBy) ? defaultSortBy : sortBy;
        boolean asc = StrUtil.isBlank(sortBy) ? isAsc : Boolean.TRUE.equals(this.isAsc);
        return toMpPage(asc ? OrderItem.asc(col) : OrderItem.desc(col));
    }
}
