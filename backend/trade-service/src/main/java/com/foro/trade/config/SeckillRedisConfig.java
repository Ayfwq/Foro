package com.foro.trade.config;

import com.foro.trade.service.impl.SeckillServiceImpl;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.nio.charset.StandardCharsets;

/**
 * 将秒杀 Lua 脚本注册到 Spring 容器，连接参数由 application.yaml 提供。
 */
@Configuration(proxyBeanMethods = false)
public class SeckillRedisConfig {

    /**
     * 订阅售罄清理频道，在订单失败释放或取消回补后立即失效本地售罄标记。
     */
    @Bean
    public RedisMessageListenerContainer seckillSoldOutListenerContainer(
            RedisConnectionFactory connectionFactory,
            SeckillServiceImpl seckillService) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) -> {
            String payload = new String(message.getBody(), StandardCharsets.UTF_8);
            String[] parts = payload.split("\\|", 2);
            if (parts.length == 2) {
                try {
                    seckillService.clearSoldOut(parts[0], Long.valueOf(parts[1]));
                } catch (NumberFormatException ignored) {
                }
            }
        }, new ChannelTopic(SeckillServiceImpl.SOLD_OUT_CLEAR_CHANNEL));
        return container;
    }

    /**
     * 注册库存和预热锁脚本，供 Redis 实现注入使用。
     */
    @Bean
    public SeckillScripts seckillScripts() {
        return new SeckillScripts(
                script("initialize-session"),
                script("reserve"),
                script("finish"),
                script("restore-allocated-order"),
                script("unlock-warmup")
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
     * 保存脚本引用，供 Redis 服务按用途查找。
     */
    @Getter
    @RequiredArgsConstructor
    public static class SeckillScripts {
        private final RedisScript<Long> initializeSession;
        private final RedisScript<Long> reserve;
        private final RedisScript<Long> finish;
        private final RedisScript<Long> restoreAllocatedOrder;
        private final RedisScript<Long> unlockWarmup;
    }
}
