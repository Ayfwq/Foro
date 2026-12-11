package com.foro.item.search;

import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.foro.api.dto.ItemDTO;
import com.foro.common.domain.PageDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.item.domain.po.Item;
import com.foro.item.domain.query.ItemPageQuery;
import com.foro.item.mapper.ItemMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CatalogSearchService {
    static final int MAX_RESULTS = 10_000;

    private final ItemMapper items;
    private final ElasticsearchCatalog elasticsearch;
    private final boolean readFromElasticsearch;

    CatalogSearchService(ItemMapper items, @Nullable ElasticsearchCatalog elasticsearch,
            @Value("${foro.search.read-elasticsearch:true}") boolean readFromElasticsearch) {
        this.items = items;
        this.elasticsearch = elasticsearch;
        this.readFromElasticsearch = readFromElasticsearch;
    }

    public PageDTO<ItemDTO> search(ItemPageQuery query) {
        validate(query);
        if (readFromElasticsearch && elasticsearch != null) {
            try {
                return elasticsearch.search(query);
            } catch (IOException | ElasticsearchException failure) {
                log.warn("Elasticsearch product search unavailable, using MySQL: {}", failure.getMessage());
            }
        }

        String column = StringUtils.hasText(query.getSortBy()) ? query.getSortBy() : "update_time";
        boolean ascending = StringUtils.hasText(query.getSortBy()) && Boolean.TRUE.equals(query.getIsAsc());
        Page<Item> result = items.selectPage(query.toMpPage(
                ascending ? OrderItem.asc(column) : OrderItem.desc(column), OrderItem.asc("id")),
                mysqlQuery(query, null));
        PageDTO<ItemDTO> page = PageDTO.of(result, ItemDTO.class);
        page.setPages(pageCount(page.getTotal(), query.getPageSize()));
        return page;
    }

    public Map<String, List<String>> filters(ItemPageQuery query) {
        validate(query);
        if (readFromElasticsearch && elasticsearch != null) {
            try {
                return elasticsearch.filters(query);
            } catch (IOException | ElasticsearchException failure) {
                log.warn("Elasticsearch product filters unavailable, using MySQL: {}", failure.getMessage());
            }
        }

        List<String> brands = items.selectList(mysqlQuery(query, "brand").select(Item::getBrand)
                .isNotNull(Item::getBrand).ne(Item::getBrand, "").groupBy(Item::getBrand)
                .orderByAsc(Item::getBrand).last("LIMIT 100")).stream().map(Item::getBrand).collect(Collectors.toList());
        List<String> categories = items.selectList(mysqlQuery(query, "category").select(Item::getCategory)
                .isNotNull(Item::getCategory).ne(Item::getCategory, "").groupBy(Item::getCategory)
                .orderByAsc(Item::getCategory).last("LIMIT 100")).stream().map(Item::getCategory).collect(Collectors.toList());
        return Map.of("brand", brands, "category", categories);
    }

    private LambdaQueryWrapper<Item> mysqlQuery(ItemPageQuery query, String excludedFacet) {
        return Wrappers.<Item>lambdaQuery()
                .eq(Item::getStatus, 1)
                .like(StringUtils.hasText(query.getKey()), Item::getName, query.getKey())
                .eq(!"brand".equals(excludedFacet) && StringUtils.hasText(query.getBrand()), Item::getBrand, query.getBrand())
                .eq(!"category".equals(excludedFacet) && StringUtils.hasText(query.getCategory()), Item::getCategory, query.getCategory())
                .ge(query.getMinPrice() != null, Item::getPrice, query.getMinPrice())
                .le(query.getMaxPrice() != null, Item::getPrice, query.getMaxPrice());
    }

    static long pageCount(long total, int size) {
        return Math.min(total / size + (total % size == 0 ? 0 : 1), MAX_RESULTS / size);
    }

    private void validate(ItemPageQuery query) {
        Integer number = query.getPageNo();
        Integer size = query.getPageSize();
        if (number == null || number < 1 || size == null || size < 1 || size > 100
                || (long) number * size > MAX_RESULTS) {
            throw new BadRequestException("请选择有效页码，每页最多 100 条，最多浏览前 10000 条商品");
        }
        String sort = query.getSortBy();
        if (StringUtils.hasText(sort) && !List.of("sold", "price").contains(sort)) {
            throw new BadRequestException("不支持该商品排序字段");
        }
        Integer min = query.getMinPrice();
        Integer max = query.getMaxPrice();
        if ((min != null && min < 0) || (max != null && max < 0)
                || (min != null && max != null && min > max)) {
            throw new BadRequestException("价格范围无效");
        }
    }
}
