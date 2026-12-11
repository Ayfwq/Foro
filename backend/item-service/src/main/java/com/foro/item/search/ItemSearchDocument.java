package com.foro.item.search;

import com.foro.api.dto.ItemDTO;
import com.foro.common.utils.BeanUtils;
import com.foro.item.domain.po.Item;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class ItemSearchDocument extends ItemDTO {
    private LocalDateTime updateTime;

    static ItemSearchDocument from(Item item) {
        ItemSearchDocument document = BeanUtils.copyBean(item, ItemSearchDocument.class);
        document.setUpdateTime(item.getUpdateTime());
        return document;
    }
}
