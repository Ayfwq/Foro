package com.foro.trade.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SeckillOrderMapper {
    @Insert("INSERT INTO seckill_order (order_id, session_key) VALUES (#{orderId}, #{sessionKey})")
    void insert(@Param("orderId") Long orderId, @Param("sessionKey") String sessionKey);

    @Select("SELECT session_key FROM seckill_order WHERE order_id = #{orderId}")
    String findSession(@Param("orderId") Long orderId);
}
