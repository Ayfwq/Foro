package com.foro.trade.service;

import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillResult;
import com.foro.trade.domain.dto.SeckillSessionDTO;

import java.time.LocalDate;
import java.util.List;

/**
 * 供 Controller 调用的秒杀业务接口。
 */
public interface ISeckillService {
    String BUSINESS_TIME_ZONE = "Asia/Shanghai";

    /**
     * 按北京时间查询今日五个场次，返回缓存商品与实时库存。
     */
    List<SeckillSessionDTO> getTodaySessions();

    /**
     * 为指定日期尚未开售的场次准备商品和库存。
     */
    void warmUpSessions(LocalDate date);

    /**
     * 校验用户、场次和商品，在 Redis 预占并记录异步任务。
     */
    SeckillResult createOrder(SeckillOrderFormDTO form);
}
