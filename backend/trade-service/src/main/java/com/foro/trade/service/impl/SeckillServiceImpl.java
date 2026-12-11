package com.foro.trade.service.impl;

import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.domain.dto.SeckillSessionDTO;
import com.foro.trade.service.IOrderService;
import com.foro.trade.service.ISeckillRedisService;
import com.foro.trade.service.ISeckillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 编排活动场次、商品分配、抢购资格校验、Redis 预占及数据库下单。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillServiceImpl implements ISeckillService {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Duration SESSION_DURATION = Duration.ofHours(1);
    private static final List<LocalTime> SESSION_TIMES = List.of(
            LocalTime.of(8, 0),
            LocalTime.of(12, 0),
            LocalTime.of(18, 0),
            LocalTime.of(20, 0),
            LocalTime.of(22, 0)
    );
    private static final long STOCK_PER_ITEM = 10;
    private static final int ITEMS_PER_SESSION = 20;

    private final ItemClient itemClient;
    private final IOrderService orderService;
    private final ISeckillRedisService redisService;

    /**
     * 按北京时间查询今日五个场次，补齐未初始化的场次，并返回商品与实时库存。
     */
    @Override
    public List<SeckillSessionDTO> getTodaySessions() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        Map<LocalTime, List<SeckillProductDTO>> sessionProducts = ensureSessionsInitialized(today);
        List<SeckillSessionDTO> sessions = new ArrayList<>(SESSION_TIMES.size());
        for (LocalTime time : SESSION_TIMES) {
            SeckillSessionDTO session = new SeckillSessionDTO();
            session.setDate(today.toString());
            session.setTime(time.toString());
            session.setStatus(status(time));
            session.setProducts(sessionProducts.getOrDefault(time, Collections.emptyList()));
            sessions.add(session);
        }
        return sessions;
    }

    /**
     * 校验用户、场次和商品，先在 Redis 预占，再调用订单服务创建订单；下单异常时尝试释放预占。
     */
    @Override
    public Long createOrder(SeckillOrderFormDTO form) {
        Long userId = UserContext.getUser();
        if (userId == null) {
            throw new BadRequestException("请先登录后再参加秒杀");
        }
        if (!StringUtils.hasText(form.getTime()) || form.getItemId() == null || form.getAddressId() == null) {
            throw new BadRequestException("秒杀商品、场次和收货地址不能为空");
        }
        LocalTime time;
        try {
            time = LocalTime.parse(form.getTime());
        } catch (Exception e) {
            throw new BadRequestException("秒杀场次无效");
        }
        if (!SESSION_TIMES.contains(time)) {
            throw new BadRequestException("秒杀场次无效");
        }
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        LocalDateTime startsAt = LocalDate.now(BUSINESS_ZONE).atTime(time);
        if (now.isBefore(startsAt) || !now.isBefore(startsAt.plus(SESSION_DURATION))) {
            throw new BadRequestException("当前场次尚未开始或已结束");
        }

        String sessionKey = sessionKey(LocalDate.now(BUSINESS_ZONE), time);
        Map<Long, SeckillProductDTO> products = getProductsForSession(sessionKey).stream()
                .collect(Collectors.toMap(SeckillProductDTO::getId, product -> product));
        SeckillProductDTO sessionProduct = products.get(form.getItemId());
        if (sessionProduct == null) {
            throw new BadRequestException("该商品不在当前秒杀场次");
        }
        List<ItemDTO> currentItems = itemClient.queryItemByIds(Collections.singletonList(form.getItemId()));
        if (CollectionUtils.isEmpty(currentItems) || currentItems.get(0).getStatus() == null || currentItems.get(0).getStatus() != 1) {
            throw new BadRequestException("商品已下架或库存不足");
        }
        ItemDTO item = currentItems.get(0);
        if (item.getPrice() == null || item.getPrice() <= 0) {
            throw new BadRequestException("商品当前无法参加秒杀");
        }

        long buyerTtl = Duration.between(now, LocalDate.now(BUSINESS_ZONE).plusDays(1).atStartOfDay()).getSeconds();
        long reservation = redisService.reserve(sessionKey, form.getItemId(), userId, Math.max(buyerTtl, 1));
        if (reservation == 2) {
            throw new BadRequestException("每人每天限购一个秒杀商品");
        }
        if (reservation == 3) {
            throw new BadRequestException("该商品本场秒杀已售罄");
        }
        if (reservation != 1) {
            throw new BadRequestException("秒杀场次数据已过期，请刷新页面");
        }

        int salePrice = sessionProduct.getSalePrice() != null
                ? sessionProduct.getSalePrice()
                : (int) (((long) item.getPrice() * 9 + 5) / 10);
        Long orderId = null;
        try {
            orderId = orderService.createSeckillOrder(
                    form.getItemId(),
                    salePrice,
                    form.getAddressId(),
                    form.getPaymentType() == null ? 3 : form.getPaymentType()
            );
            redisService.rememberOrder(orderId, sessionKey, form.getItemId());
            return orderId;
        } catch (RuntimeException e) {
            if (orderId != null) {
                try {
                    redisService.forgetOrder(orderId);
                    orderService.cancelOrder(orderId);
                } catch (RuntimeException cancelError) {
                    log.error("秒杀订单补偿关闭失败，订单号：{}", orderId, cancelError);
                }
            }
            try {
                redisService.releaseReservation(sessionKey, form.getItemId(), userId);
            } catch (RuntimeException releaseError) {
                log.error("秒杀库存回补失败，商品：{}", form.getItemId(), releaseError);
            }
            throw e;
        }
    }

    /**
     * 优先读取指定场次缓存，缺失时补齐当天场次后再读。
     */
    private List<SeckillProductDTO> getProductsForSession(String sessionKey) {
        List<SeckillProductDTO> products = redisService.getProducts(sessionKey);
        if (!products.isEmpty()) {
            return products;
        }
        ensureSessionsInitialized(LocalDate.now(BUSINESS_ZONE));
        return redisService.getProducts(sessionKey);
    }

    /**
     * 读取已缓存场次，随机获取商品补齐缺失场次。优先跨场次不重复，候选商品不足时允许跨场次复用。
     */
    private Map<LocalTime, List<SeckillProductDTO>> ensureSessionsInitialized(LocalDate date) {
        Map<LocalTime, List<SeckillProductDTO>> productsByTime = new LinkedHashMap<>();
        List<LocalTime> missingTimes = new ArrayList<>();
        Set<Long> usedIds = new HashSet<>();
        for (LocalTime time : SESSION_TIMES) {
            String key = sessionKey(date, time);
            List<SeckillProductDTO> existing = redisService.getProducts(key);
            if (existing.isEmpty()) {
                missingTimes.add(time);
            } else {
                productsByTime.put(time, existing);
                for (SeckillProductDTO product : existing) {
                    if (product.getId() != null) {
                        usedIds.add(product.getId());
                    }
                }
            }
        }
        if (missingTimes.isEmpty()) {
            return productsByTime;
        }

        int requestSize = Math.min(200, Math.max(SESSION_TIMES.size() * ITEMS_PER_SESSION,
                missingTimes.size() * ITEMS_PER_SESSION + usedIds.size()));
        List<ItemDTO> rawItems = itemClient.queryRandomSeckillItems(requestSize);
        if (CollectionUtils.isEmpty(rawItems) || rawItems.size() < ITEMS_PER_SESSION) {
            throw new BadRequestException("可参加秒杀的在售商品不足20件");
        }
        List<SeckillProductDTO> freshPool = new ArrayList<>();
        List<SeckillProductDTO> fallbackPool = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        for (ItemDTO item : rawItems) {
            if (item.getId() == null || !seenIds.add(item.getId())) {
                continue;
            }
            SeckillProductDTO dto = toSeckillProduct(item);
            if (!usedIds.contains(item.getId())) {
                freshPool.add(dto);
            } else {
                fallbackPool.add(dto);
            }
        }

        long sessionTtl = Math.max(Duration.between(LocalDateTime.now(BUSINESS_ZONE), date.plusDays(2).atStartOfDay()).getSeconds(), 3600);
        int cursor = 0;
        for (LocalTime time : missingTimes) {
            List<SeckillProductDTO> sessionSlice = new ArrayList<>(ITEMS_PER_SESSION);
            while (sessionSlice.size() < ITEMS_PER_SESSION && cursor < freshPool.size()) {
                sessionSlice.add(freshPool.get(cursor++));
            }
            if (sessionSlice.size() < ITEMS_PER_SESSION) {
                for (SeckillProductDTO candidate : fallbackPool) {
                    if (sessionSlice.size() >= ITEMS_PER_SESSION) {
                        break;
                    }
                    if (sessionSlice.stream().noneMatch(p -> p.getId().equals(candidate.getId()))) {
                        sessionSlice.add(candidate);
                    }
                }
                for (int i = 0; sessionSlice.size() < ITEMS_PER_SESSION && i < freshPool.size(); i++) {
                    SeckillProductDTO candidate = freshPool.get(i);
                    if (sessionSlice.stream().noneMatch(p -> p.getId().equals(candidate.getId()))) {
                        sessionSlice.add(candidate);
                    }
                }
            }
            String key = sessionKey(date, time);
            redisService.initializeSession(key, sessionSlice, sessionTtl);
            productsByTime.put(time, redisService.getProducts(key));
        }
        return productsByTime;
    }

    /**
     * 将商品转换成场次快照。金额以分计，九折价四舍五入到分。
     */
    private SeckillProductDTO toSeckillProduct(ItemDTO item) {
        SeckillProductDTO product = new SeckillProductDTO();
        BeanUtils.copyProperties(item, product);
        product.setOriginalPrice(item.getPrice());
        product.setSalePrice((int) (((long) item.getPrice() * 9 + 5) / 10));
        product.setStock((int) STOCK_PER_ITEM);
        return product;
    }

    /**
     * 把日期和时间编码为 yyyyMMdd:HHmm，供 Redis 拼接场次键。
     */
    private String sessionKey(LocalDate date, LocalTime time) {
        return date.toString().replace("-", "") + ":" + time.toString().replace(":", "");
    }

    /**
     * 按北京时间判断待开始、进行中或已结束。开始时刻算进行中，结束时刻算已结束。
     */
    private String status(LocalTime time) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        LocalDateTime start = LocalDate.now(BUSINESS_ZONE).atTime(time);
        if (now.isBefore(start)) {
            return "WAITING";
        }
        if (now.isBefore(start.plus(SESSION_DURATION))) {
            return "ONGOING";
        }
        return "ENDED";
    }
}
