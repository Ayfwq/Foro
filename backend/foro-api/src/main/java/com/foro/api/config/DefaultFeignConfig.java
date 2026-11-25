package com.foro.api.config;

import com.foro.api.client.fallback.ItemClientFallback;
import com.foro.api.client.fallback.PayClientFallback;
import com.foro.common.utils.UserContext;
import feign.Logger;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.context.annotation.Bean;

public class DefaultFeignConfig {
    @Bean
    public Logger.Level feignLoggerLevel() {
        // The balance deduction client sends sensitive parameters. Keep request logging off.
        return Logger.Level.NONE;
    }

    //用于微服务间调用时自动传递请求头
    @Bean
    public RequestInterceptor feignRequestInterceptor() {
        return new RequestInterceptor() {
            @Override
            public void apply(RequestTemplate template) {
                Long userId = UserContext.getUser();
                if (userId != null) {
                    template.header("user-info", String.valueOf(userId));
                }
            }
        };
    }

    @Bean
    public ItemClientFallback itemClientFallback() {
        return new ItemClientFallback();
    }

    @Bean
    public PayClientFallback payClientFallback() {
        return new PayClientFallback();
    }
}
