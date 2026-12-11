package com.foro.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.foro.user.domain.po.User;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * <p>
 * 用户表 Mapper 接口
 * </p>
 *
 * @author Ayfwq
 * @since 2023-05-05
 */
public interface UserMapper extends BaseMapper<User> {
    @Update("update user set balance = balance - #{totalFee}, update_time = now() where id = #{userId} and balance >= #{totalFee}")
    int updateMoney(@Param("userId") Long userId, @Param("totalFee") Integer totalFee);
}
