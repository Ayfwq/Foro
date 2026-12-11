package com.foro.user.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.UserContext;
import com.foro.user.config.JwtProperties;
import com.foro.user.domain.dto.LoginFormDTO;
import com.foro.user.domain.dto.RegisterFormDTO;
import com.foro.user.domain.po.User;
import com.foro.user.domain.vo.UserLoginVO;
import com.foro.user.enums.UserStatus;
import com.foro.user.mapper.UserMapper;
import com.foro.user.service.IUserService;
import com.foro.user.utils.JwtTool;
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

/**
 * <p>
 * 用户表 服务实现类
 * </p>
 *
 * @author Ayfwq
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private final PasswordEncoder passwordEncoder;

    private final JwtTool jwtTool;

    private final JwtProperties jwtProperties;

    @Override
    public void register(RegisterFormDTO form) {
        if (form.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码不能超过 72 个 UTF-8 字节");
        }
        LocalDateTime now = LocalDateTime.now();
        User user = new User()
                .setUsername(form.getUsername())
                .setPassword(passwordEncoder.encode(form.getPassword()))
                .setStatus(UserStatus.NORMAL)
                .setBalance(0)
                .setCreateTime(now)
                .setUpdateTime(now);
        try {
            save(user);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名已被使用");
        }
    }

    @Override
    public UserLoginVO login(LoginFormDTO loginDTO) {
        // 1.数据校验
        String username = loginDTO.getUsername();
        String password = loginDTO.getPassword();
        // 2.根据用户名查询
        User user = lambdaQuery().eq(User::getUsername, username).one();
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == UserStatus.FROZEN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "用户被冻结");
        }
        // 5.生成TOKEN
        String token = jwtTool.createToken(user.getId(), jwtProperties.getTokenTTL());
        // 6.封装VO返回
        UserLoginVO vo = new UserLoginVO();
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setBalance(user.getBalance());
        vo.setToken(token);
        return vo;
    }

    @Override
    @Transactional
    public void deductMoney(String pw, Integer totalFee) {
        log.info("开始扣款");
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录");
        }
        if (totalFee == null || totalFee <= 0) {
            throw new BadRequestException("扣款金额必须大于0");
        }
        log.info("userId in service: {}", userId);
        // 1.校验密码（余额支付密码与登录密码一致）
        User user = getById(userId);
        if (user == null || pw == null || !passwordEncoder.matches(pw, user.getPassword())) {
            throw new BadRequestException("用户密码错误");
        }

        // 2.尝试扣款（带余额充足原子校验）
        int updated = baseMapper.updateMoney(userId, totalFee);
        if (updated != 1) {
            throw new BadRequestException("扣款失败，余额不足！");
        }
        log.info("扣款成功");
    }
}
