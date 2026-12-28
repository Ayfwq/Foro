package com.foro.gateway.utils;

import cn.hutool.core.exceptions.ValidateException;
import cn.hutool.jwt.JWT;
import cn.hutool.jwt.JWTValidator;
import cn.hutool.jwt.signers.JWTSigner;
import cn.hutool.jwt.signers.JWTSignerUtil;
import com.foro.common.exception.UnauthorizedException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Date;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtTool {
    private static final long TOKEN_CACHE_TTL_MS = 30_000L;
    private static final int TOKEN_CACHE_MAX_SIZE = 50_000;

    private final JWTSigner jwtSigner;
    private final ConcurrentHashMap<String, CachedUser> tokenCache = new ConcurrentHashMap<>();

    private static final class CachedUser {
        final Long userId;
        final long expireAtMs;

        CachedUser(Long userId, long expireAtMs) {
            this.userId = userId;
            this.expireAtMs = expireAtMs;
        }
    }

    public JwtTool(KeyPair keyPair) {
        this.jwtSigner = JWTSignerUtil.createSigner("rs256", keyPair);
    }

    /**
     * 创建 access-token
     *
     * @param userId 用户信息
     * @param ttl 用户信息
     * @return access-token
     */
    public String createToken(Long userId, Duration ttl) {
        // 1.生成jws
        return JWT.create()
                .setPayload("user", userId)
                .setExpiresAt(new Date(System.currentTimeMillis() + ttl.toMillis()))
                .setSigner(jwtSigner)
                .sign();
    }

    /**
     * 解析token
     *
     * @param token token
     * @return 解析刷新token得到的用户信息
     */
    public Long parseToken(String token) {
        // 1.校验token是否为空
        if (token == null) {
            throw new UnauthorizedException("未登录");
        }
        String cacheKey = sha256Hex(token);
        long now = System.currentTimeMillis();
        CachedUser cached = tokenCache.get(cacheKey);
        if (cached != null) {
            if (now < cached.expireAtMs) {
                return cached.userId;
            }
            tokenCache.remove(cacheKey, cached);
        }
        // 2.校验并解析jwt
        JWT jwt;
        try {
            jwt = JWT.of(token).setSigner(jwtSigner);
        } catch (Exception e) {
            throw new UnauthorizedException("无效的token", e);
        }
        // 2.校验jwt是否有效
        if (!jwt.verify()) {
            // 验证失败
            throw new UnauthorizedException("无效的token");
        }
        // 3.校验是否过期
        try {
            JWTValidator.of(jwt).validateDate();
        } catch (ValidateException e) {
            throw new UnauthorizedException("token已经过期");
        }
        // 4.数据格式校验
        Object userPayload = jwt.getPayload("user");
        if (userPayload == null) {
            // 数据为空
            throw new UnauthorizedException("无效的token");
        }

        // 5.数据解析并写入短期摘要缓存
        Long userId;
        try {
            userId = Long.valueOf(userPayload.toString());
        } catch (RuntimeException e) {
            // 数据格式有误
            throw new UnauthorizedException("无效的token");
        }
        Date exp = jwt.getPayloads().getDate("exp");
        long jwtExpMs = exp == null ? now + TOKEN_CACHE_TTL_MS : exp.getTime();
        long cacheExpMs = Math.min(now + TOKEN_CACHE_TTL_MS, jwtExpMs);
        if (cacheExpMs > now) {
            if (tokenCache.size() >= TOKEN_CACHE_MAX_SIZE) {
                tokenCache.entrySet().removeIf(entry -> entry.getValue().expireAtMs <= now);
                if (tokenCache.size() >= TOKEN_CACHE_MAX_SIZE) {
                    tokenCache.clear();
                }
            }
            tokenCache.put(cacheKey, new CachedUser(userId, cacheExpMs));
        }
        return userId;
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}