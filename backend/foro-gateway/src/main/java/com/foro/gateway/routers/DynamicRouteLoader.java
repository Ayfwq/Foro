package com.foro.gateway.routers;

import cn.hutool.json.JSONUtil;
import com.alibaba.cloud.nacos.NacosConfigManager;
import com.alibaba.nacos.api.config.listener.Listener;
import com.alibaba.nacos.api.exception.NacosException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionWriter;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import javax.annotation.PostConstruct;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;

@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicRouteLoader {
    private final NacosConfigManager nacosConfigManager;
    private final RouteDefinitionWriter routeDefinitionWriter;
    private final Set<String> routeIds = new HashSet<>();

    @PostConstruct
    public void initRouteConfigListener() throws NacosException {
        String configInfo = nacosConfigManager.getConfigService()
                .getConfigAndSignListener("gateway-routes.json", "DEFAULT_GROUP", 5000, new Listener() {
                    @Override
                    public Executor getExecutor() { return null; }

                    @Override
                    public void receiveConfigInfo(String cfg) { updateConfigInfo(cfg); }
                });
        updateConfigInfo(configInfo);
    }

    public void updateConfigInfo(String configInfo) {
        log.debug("监听到路由配置信息：{}", configInfo);
        routeIds.forEach(id -> routeDefinitionWriter.delete(Mono.just(id)));
        routeIds.clear();
        for (RouteDefinition route : JSONUtil.toList(configInfo, RouteDefinition.class)) {
            routeDefinitionWriter.save(Mono.just(route)).subscribe();
            routeIds.add(route.getId());
        }
    }
}
