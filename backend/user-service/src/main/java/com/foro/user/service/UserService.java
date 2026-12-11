package com.foro.user.service;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.common.config.JwtProperties;
import com.foro.common.exception.BizIllegalException;
import com.foro.common.utils.JwtTool;
import com.foro.common.utils.UserContext;
import com.foro.user.domain.dto.LoginFormDTO;
import com.foro.user.domain.dto.RegisterFormDTO;
import com.foro.user.domain.po.User;
import com.foro.user.domain.vo.UserLoginVO;
import com.foro.user.enums.UserStatus;
import com.foro.user.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService extends ServiceImpl<UserMapper, User> {
    private final PasswordEncoder passwordEncoder;
    private final JwtTool jwtTool;
    private final JwtProperties jwtProperties;

    public void register(RegisterFormDTO form) {
        if (form.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码不能超过 72 个 UTF-8 字节");
        }
        LocalDateTime now = LocalDateTime.now();
        User user = new User().setUsername(form.getUsername())
                .setPassword(passwordEncoder.encode(form.getPassword()))
                .setStatus(UserStatus.NORMAL).setBalance(0)
                .setCreateTime(now).setUpdateTime(now);
        try {
            save(user);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已被使用");
        }
    }

    public UserLoginVO login(LoginFormDTO loginDTO) {
        User user = lambdaQuery().eq(User::getUsername, loginDTO.getUsername()).one();
        if (user == null || !passwordEncoder.matches(loginDTO.getPassword(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == UserStatus.FROZEN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "用户被冻结");
        }
        UserLoginVO vo = new UserLoginVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setBalance(user.getBalance());
        vo.setToken(jwtTool.createToken(user.getId(), jwtProperties.getTokenTTL()));
        return vo;
    }

    @Transactional
    public void deductMoney(String pw, Integer totalFee) {
        Long userId = UserContext.getUser();
        User user = getById(userId);
        if (user == null || !passwordEncoder.matches(pw, user.getPassword())) {
            throw new BizIllegalException("用户密码错误");
        }
        try {
            baseMapper.updateMoney(userId, totalFee);
        } catch (Exception e) {
            throw new RuntimeException("扣款失败，可能是余额不足！", e);
        }
        log.info("扣款成功, userId={}", userId);
    }
}
