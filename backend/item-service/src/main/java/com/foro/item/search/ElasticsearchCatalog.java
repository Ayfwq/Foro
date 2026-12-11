package com.foro.item.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.BulkRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.json.JsonData;
import com.foro.api.dto.ItemDTO;
import com.foro.common.domain.PageDTO;
import com.foro.item.domain.po.Item;
import com.foro.item.domain.query.ItemPageQuery;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@ConditionalOnProperty(name = "foro.search.enabled", havingValue = "true")
class ElasticsearchCatalog {
    static final String ALIAS = "foro-items";
    private final ElasticsearchClient client;

    ElasticsearchCatalog(ElasticsearchClient client) {
        this.client = client;
    }

    PageDTO<ItemDTO> search(ItemPageQuery query) throws IOException {
        SearchResponse<ItemSearchDocument> response = client.search(request -> {
            request.index(ALIAS).query(buildQuery(query, null))
                    .from(query.from()).size(query.getPageSize()).trackTotalHits(t -> t.enabled(true))
                    .allowPartialSearchResults(false);
            String field = query.getSortBy();
            if (StringUtils.hasText(field)) {
                request.sort(s -> s.field(f -> f.field(field)
                        .order(Boolean.TRUE.equals(query.getIsAsc()) ? SortOrder.Asc : SortOrder.Desc)));
            } else {
                if (StringUtils.hasText(query.getKey())) {
                    request.sort(s -> s.score(score -> score.order(SortOrder.Desc)));
                }
                request.sort(s -> s.field(f -> f.field("updateTime").order(SortOrder.Desc)));
            }
            return request.sort(s -> s.field(f -> f.field("id").order(SortOrder.Asc)));
        }, ItemSearchDocument.class);
        long total = response.hits().total().value();
        long pages = CatalogSearchService.pageCount(total, query.getPageSize());
        List<ItemDTO> items = response.hits().hits().stream().<ItemDTO>map(Hit::source).collect(Collectors.toList());
        return new PageDTO<>(total, pages, items);
    }

    Map<String, List<String>> filters(ItemPageQuery query) throws IOException {
        var response = client.search(request -> request.index(ALIAS).size(0).allowPartialSearchResults(false)
                .aggregations("brand", facet(query, "brand"))
                .aggregations("category", facet(query, "category")), Void.class);
        return Map.of("brand", options(response, "brand"), "category", options(response, "category"));
    }

    private Aggregation facet(ItemPageQuery query, String field) {
        return Aggregation.of(a -> a.filter(buildQuery(query, field))
                .aggregations("values", b -> b.terms(t -> t.field(field).size(100))));
    }

    private List<String> options(SearchResponse<Void> response, String field) {
        return response.aggregations().get(field).filter().aggregations().get("values").sterms()
                .buckets().array().stream().map(bucket -> bucket.key().stringValue()).collect(Collectors.toList());
    }

    private Query buildQuery(ItemPageQuery query, String excludedFacet) {
        List<Query> filters = new ArrayList<>();
        if (!"brand".equals(excludedFacet) && StringUtils.hasText(query.getBrand())) {
            filters.add(Query.of(q -> q.term(t -> t.field("brand").value(query.getBrand()))));
        }
        if (!"category".equals(excludedFacet) && StringUtils.hasText(query.getCategory())) {
            filters.add(Query.of(q -> q.term(t -> t.field("category").value(query.getCategory()))));
        }
        if (query.getMinPrice() != null || query.getMaxPrice() != null) {
            filters.add(Query.of(q -> q.range(r -> r.untyped(bounds -> {
                bounds.field("price");
                if (query.getMinPrice() != null) bounds.gte(JsonData.of(query.getMinPrice()));
                if (query.getMaxPrice() != null) bounds.lte(JsonData.of(query.getMaxPrice()));
                return bounds;
            }))));
        }
        return Query.of(q -> q.bool(b -> {
            b.filter(filters);
            if (StringUtils.hasText(query.getKey())) {
                b.must(m -> m.match(t -> t.field("name").query(query.getKey())
                        .operator(Operator.And)));
            }
            return b;
        }));
    }

    void sync(long id, Item item) throws IOException {
        if (item != null && Integer.valueOf(1).equals(item.getStatus())) {
            client.index(request -> request.index(ALIAS).requireAlias(true).id(String.valueOf(id))
                    .document(ItemSearchDocument.from(item)));
            return;
        }
        try {
            client.delete(request -> request.index(ALIAS).id(String.valueOf(id)));
        } catch (ElasticsearchException failure) {
            if (failure.status() != 404 || !"document_missing_exception".equals(failure.error().type())) {
                throw failure;
            }
        }
    }

    List<String> activeIndexes() throws IOException {
        try {
            return List.copyOf(client.indices().getAlias(request -> request.name(ALIAS)).result().keySet());
        } catch (ElasticsearchException failure) {
            if (failure.status() == 404) return List.of();
            throw failure;
        }
    }

    void createIndex(String name) throws IOException {
        try (InputStream mapping = getClass().getResourceAsStream("/search/items-index.json")) {
            client.indices().create(request -> request.index(name).withJson(mapping));
        }
    }

    void bulk(String index, List<Item> items) throws IOException {
        BulkRequest.Builder request = new BulkRequest.Builder();
        for (Item item : items) {
            request.operations(operation -> operation.index(action -> action.index(index)
                    .id(item.getId().toString()).document(ItemSearchDocument.from(item))));
        }
        var response = client.bulk(request.build());
        if (response.errors()) {
            var failure = response.items().stream().filter(item -> item.error() != null).findFirst().orElseThrow();
            throw new IOException("Cannot index SKU " + failure.id() + ": " + failure.error().reason());
        }
    }

    void validateAndActivate(String index, long expected, List<String> oldIndexes) throws IOException {
        client.indices().refresh(request -> request.index(index));
        long actual = client.count(request -> request.index(index)).count();
        if (expected != actual) {
            throw new IOException("Index document count differs: expected " + expected + ", got " + actual);
        }
        var result = client.indices().updateAliases(request -> {
            oldIndexes.forEach(old -> request.actions(a -> a.remove(r -> r.index(old).alias(ALIAS))));
            return request.actions(a -> a.add(r -> r.index(index).alias(ALIAS).isWriteIndex(true)));
        });
        if (!result.acknowledged()) throw new IOException("Alias change was not acknowledged");
    }
}
