package com.foro.common.config;

import cn.hutool.jwt.signers.JWTSigner;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.foro.common.advice.CommonExceptionAdvice;
import com.foro.common.interceptors.UserInfoInterceptor;
import com.foro.common.utils.JwtTool;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.rsa.crypto.KeyStoreKeyFactory;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.math.BigInteger;
import java.security.KeyPair;

@Configuration(proxyBeanMethods = false)
public class CommonAutoConfig {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(ObjectMapper.class)
    static class JsonConfig {
        @Bean
        public Jackson2ObjectMapperBuilderCustomizer jackson2ObjectMapperBuilderCustomizer() {
            return builder -> builder
                    .serializerByType(Long.class, ToStringSerializer.instance)
                    .serializerByType(BigInteger.class, ToStringSerializer.instance);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RabbitTemplate.class)
    static class MqConfig {
        @Bean
        public MessageConverter messageConverter() {
            return new Jackson2JsonMessageConverter();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(DispatcherServlet.class)
    @Import(CommonExceptionAdvice.class)
    static class MvcConfig implements WebMvcConfigurer {
        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(new UserInfoInterceptor());
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({MybatisPlusInterceptor.class, BaseMapper.class})
    static class MyBatisConfig {
        @Bean
        @ConditionalOnMissingBean
        public MybatisPlusInterceptor mybatisPlusInterceptor() {
            MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
            PaginationInnerInterceptor page = new PaginationInnerInterceptor(DbType.MYSQL);
            page.setMaxLimit(1000L);
            interceptor.addInnerInterceptor(page);
            return interceptor;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({KeyStoreKeyFactory.class, JWTSigner.class})
    @ConditionalOnProperty(prefix = "foro.jwt", name = "location")
    @EnableConfigurationProperties(JwtProperties.class)
    static class JwtConfig {
        @Bean
        public PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }

        @Bean
        public KeyPair keyPair(JwtProperties props) {
            char[] pwd = props.getPassword().toCharArray();
            return new KeyStoreKeyFactory(props.getLocation(), pwd).getKeyPair(props.getAlias(), pwd);
        }

        @Bean
        public JwtTool jwtTool(KeyPair keyPair) {
            return new JwtTool(keyPair);
        }
    }
}
