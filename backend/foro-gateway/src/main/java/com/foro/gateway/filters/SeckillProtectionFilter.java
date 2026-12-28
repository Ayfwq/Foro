package com.foro.gateway.filters;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 秒杀下单网关防护：单用户防连点、并发舱壁限流、以及基于下游回执头的短期售罄直拦。
 */
@Component
public class SeckillProtectionFilter implements GlobalFilter, Ordered {
    private static final String SECKILL_ORDERS_PATH = "/seckill/orders";
    private static final String SOLD_OUT_HEADER = "X-Seckill-Sold-Out";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_INSPECT_BYTES = 2048;
    private static final int MAX_USER_ENTRIES = 50_000;
    private static final Pattern ITEM_ID_PATTERN = Pattern.compile("\"itemId\"\\s*:\\s*\"?(\\d+)\"?");
    private static final Pattern TIME_PATTERN = Pattern.compile("\"time\"\\s*:\\s*\"(\\d{2}:\\d{2})\"");

    private static final byte[] SOLD_OUT_BODY =
            "{\"status\":\"SOLD_OUT\",\"message\":\"该商品本场秒杀已售罄\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] BUSY_BODY =
            "{\"status\":\"BUSY\",\"message\":\"当前抢购人数过多，请稍后再试\"}".getBytes(StandardCharsets.UTF_8);
    private static final byte[] FREQUENT_BODY =
            "{\"status\":\"BUSY\",\"message\":\"操作过于频繁，请稍后再试\"}".getBytes(StandardCharsets.UTF_8);

    private final int maxInflight;
    private final long soldOutTtlMs;
    private final long userCooldownMs;
    private final AtomicInteger inflight = new AtomicInteger(0);
    private final ConcurrentHashMap<String, Long> soldOutUntil = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> userCooldownUntil = new ConcurrentHashMap<>();

    public SeckillProtectionFilter(
            @Value("${foro.seckill.max-inflight:600}") int maxInflight,
            @Value("${foro.seckill.sold-out-ttl-ms:5000}") long soldOutTtlMs,
            @Value("${foro.seckill.user-cooldown-ms:300}") long userCooldownMs) {
        this.maxInflight = maxInflight;
        this.soldOutTtlMs = soldOutTtlMs;
        this.userCooldownMs = userCooldownMs;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        if (!HttpMethod.POST.equals(request.getMethod())
                || !SECKILL_ORDERS_PATH.equals(request.getPath().toString())) {
            return chain.filter(exchange);
        }

        // 1. 单用户防连点冷却
        String userHeader = request.getHeaders().getFirst("user-info");
        if (userHeader != null && userCooldownMs > 0) {
            try {
                Long userId = Long.valueOf(userHeader);
                long now = System.currentTimeMillis();
                if (!tryAcquireUserSlot(userId, now)) {
                    return writeJson(exchange.getResponse(), HttpStatus.TOO_MANY_REQUESTS, FREQUENT_BODY);
                }
            } catch (NumberFormatException ignored) {
            }
        }

        // 2. 读取小体积请求体检查本地售罄标记；售罄直接在网关拦截，不打下游服务
        long contentLength = request.getHeaders().getContentLength();
        if (contentLength > MAX_INSPECT_BYTES) {
            return forwardWithGuard(exchange, chain);
        }

        DataBufferFactory bufferFactory = exchange.getResponse().bufferFactory();
        return DataBufferUtils.join(request.getBody())
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .defaultIfEmpty(new byte[0])
                .flatMap(bytes -> {
                    if (bytes.length > 0 && bytes.length <= MAX_INSPECT_BYTES) {
                        String soldOutKey = extractSoldOutKey(new String(bytes, StandardCharsets.UTF_8));
                        if (soldOutKey != null && isSoldOut(soldOutKey)) {
                            return writeJson(exchange.getResponse(), HttpStatus.OK, SOLD_OUT_BODY);
                        }
                    }
                    ServerHttpRequest decorated = new ServerHttpRequestDecorator(request) {
                        @Override
                        public HttpHeaders getHeaders() {
                            HttpHeaders headers = new HttpHeaders();
                            headers.putAll(super.getHeaders());
                            headers.remove(HttpHeaders.TRANSFER_ENCODING);
                            headers.setContentLength(bytes.length);
                            return headers;
                        }

                        @Override
                        public Flux<DataBuffer> getBody() {
                            if (bytes.length == 0) {
                                return Flux.empty();
                            }
                            return Flux.defer(() -> Mono.just(bufferFactory.wrap(bytes)));
                        }
                    };
                    return forwardWithGuard(exchange.mutate().request(decorated).build(), chain);
                });
    }

    private Mono<Void> forwardWithGuard(ServerWebExchange exchange, GatewayFilterChain chain) {
        int current = inflight.incrementAndGet();
        if (current > maxInflight) {
            inflight.decrementAndGet();
            return writeJson(exchange.getResponse(), HttpStatus.TOO_MANY_REQUESTS, BUSY_BODY);
        }

        ServerHttpResponse response = exchange.getResponse();
        response.beforeCommit(() -> {
            String soldOutKey = response.getHeaders().getFirst(SOLD_OUT_HEADER);
            if (soldOutKey != null && !soldOutKey.isBlank()) {
                soldOutUntil.put(soldOutKey, System.currentTimeMillis() + soldOutTtlMs);
                response.getHeaders().remove(SOLD_OUT_HEADER);
            }
            return Mono.empty();
        });

        return chain.filter(exchange).doFinally(signal -> inflight.decrementAndGet());
    }

    private boolean tryAcquireUserSlot(Long userId, long now) {
        if (userCooldownUntil.size() >= MAX_USER_ENTRIES) {
            userCooldownUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
            if (userCooldownUntil.size() >= MAX_USER_ENTRIES) {
                userCooldownUntil.clear();
            }
        }
        Long existing = userCooldownUntil.get(userId);
        if (existing != null && now < existing) {
            return false;
        }
        long newExpire = now + userCooldownMs;
        if (existing == null) {
            return userCooldownUntil.putIfAbsent(userId, newExpire) == null;
        }
        return userCooldownUntil.replace(userId, existing, newExpire);
    }

    private boolean isSoldOut(String key) {
        Long expireAt = soldOutUntil.get(key);
        if (expireAt == null) {
            return false;
        }
        if (System.currentTimeMillis() < expireAt) {
            return true;
        }
        soldOutUntil.remove(key, expireAt);
        return false;
    }

    private String extractSoldOutKey(String body) {
        Matcher itemMatcher = ITEM_ID_PATTERN.matcher(body);
        if (!itemMatcher.find()) {
            return null;
        }
        Matcher timeMatcher = TIME_PATTERN.matcher(body);
        if (!timeMatcher.find()) {
            return null;
        }
        String today = LocalDate.now(BUSINESS_ZONE).toString().replace("-", "");
        String slot = timeMatcher.group(1).replace(":", "");
        return today + ":" + slot + "|" + itemMatcher.group(1);
    }

    private Mono<Void> writeJson(ServerHttpResponse response, HttpStatus status, byte[] body) {
        if (response.isCommitted()) {
            return Mono.empty();
        }
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().setContentLength(body.length);
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        // 在 AuthGlobalFilter (order = 0) 之后执行，确保已有 user-info 头
        return 1;
    }
}
