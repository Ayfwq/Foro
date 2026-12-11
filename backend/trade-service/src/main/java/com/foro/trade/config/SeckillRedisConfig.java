package com.foro.trade.config;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * 将四个秒杀 Lua 脚本注册到 Spring 容器，连接参数由 application.yaml 提供。
 */
@Configuration(proxyBeanMethods = false)
public class SeckillRedisConfig {

    /**
     * 注册初始化、预占、释放和取消回补脚本，供 Redis 实现注入使用。
     */
    @Bean
    public SeckillScripts seckillScripts() {
        return new SeckillScripts(
                script("initialize-session"),
                script("reserve"),
                script("release"),
                script("restore-canceled-order")
        );
    }

    /**
     * 从 classpath 加载 Lua 文件，声明脚本以 Long 返回结果。
     */
    private RedisScript<Long> script(String name) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("lua/seckill/" + name + ".lua"));
        script.setResultType(Long.class);
        return script;
    }

    /**
     * 保存四个脚本的引用，供 Redis 服务按用途查找。
     */
    @Getter
    @RequiredArgsConstructor
    public static class SeckillScripts {
        private final RedisScript<Long> initializeSession;
        private final RedisScript<Long> reserve;
        private final RedisScript<Long> release;
        private final RedisScript<Long> restoreCanceledOrder;
    }
}
