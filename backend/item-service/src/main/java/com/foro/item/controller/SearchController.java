package com.foro.item.controller;

import com.foro.api.dto.ItemDTO;
import com.foro.common.domain.PageDTO;
import com.foro.item.domain.query.ItemPageQuery;
import com.foro.item.search.CatalogSearchService;
import io.swagger.annotations.Api;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Api(tags = "搜索相关接口")
@RestController
@RequestMapping("/search")
@RequiredArgsConstructor
public class SearchController {
    private final CatalogSearchService catalog;

    @GetMapping("/list")
    public PageDTO<ItemDTO> search(ItemPageQuery query) {
        return catalog.search(query);
    }

    @PostMapping("/filters")
    public Map<String, List<String>> filters(@RequestBody ItemPageQuery query) {
        return catalog.filters(query);
    }
}
