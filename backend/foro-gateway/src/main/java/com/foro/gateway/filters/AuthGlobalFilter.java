package com.foro.gateway.filters;

import cn.hutool.core.text.AntPathMatcher;
import com.foro.common.exception.UnauthorizedException;
import com.foro.common.utils.JwtTool;
import com.foro.gateway.config.AuthProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {
    private final AuthProperties authProperties;
    private final JwtTool jwtTool;
    private final AntPathMatcher matcher = new AntPathMatcher();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getPath().toString();
        if (authProperties.getExcludePaths().stream().anyMatch(p -> matcher.match(p, path))) {
            return chain.filter(exchange);
        }
        String token = exchange.getRequest().getHeaders().getFirst("authorization");
        try {
            String userId = jwtTool.parseToken(token).toString();
            return chain.filter(exchange.mutate()
                    .request(b -> b.header("user-info", userId))
                    .build());
        } catch (UnauthorizedException e) {
            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
            return exchange.getResponse().setComplete();
        }
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
