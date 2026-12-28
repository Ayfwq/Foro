package com.foro.trade.service.impl;

import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.foro.api.client.ItemClient;
import com.foro.api.dto.ItemDTO;
import com.foro.api.dto.SeckillAllocationDTO;
import com.foro.common.exception.BadRequestException;
import com.foro.common.utils.UserContext;
import com.foro.trade.domain.dto.SeckillOrderFormDTO;
import com.foro.trade.domain.dto.SeckillProductDTO;
import com.foro.trade.domain.dto.SeckillSessionDTO;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.foro.trade.domain.dto.SeckillResult;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 编排活动场次、商品分配、抢购资格校验、Redis 预占及数据库下单。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SeckillServiceImpl implements ISeckillService {
    public static final String SOLD_OUT_CLEAR_CHANNEL = "foro:seckill:soldout:clear";
    private static final long SOLD_OUT_TTL_MS = 5_000L;
    private static final ZoneId BUSINESS_ZONE = ZoneId.of(BUSINESS_TIME_ZONE);
    private static final Duration SESSION_DURATION = Duration.ofHours(1);
    private static final List<LocalTime> SESSION_TIMES = List.of(
            LocalTime.of(8, 0),
            LocalTime.of(12, 0),
            LocalTime.of(18, 0),
            LocalTime.of(20, 0),
            LocalTime.of(22, 0));
    private static final int STOCK_PER_ITEM = 10;
    private static final int ITEMS_PER_SESSION = 20;

    private final ItemClient itemClient;
    private final ISeckillRedisService redisService;
    private final ConcurrentHashMap<String, Long> soldOutUntil = new ConcurrentHashMap<>();

    /**
     * 按北京时间查询今日五个场次，返回缓存商品与实时库存。
     */
    @Override
    public List<SeckillSessionDTO> getTodaySessions() {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        LocalDate today = now.toLocalDate();
        List<SeckillSessionDTO> sessions = new ArrayList<>(SESSION_TIMES.size());
        for (LocalTime time : SESSION_TIMES) {
            SeckillSessionDTO session = new SeckillSessionDTO();
            session.setDate(today.toString());
            session.setTime(time.toString());
            session.setStatus(status(today.atTime(time), now));
            session.setProducts(redisService.getProducts(sessionKey(today, time)));
            sessions.add(session);
        }
        return sessions;
    }

    /**
     * 校验用户、场次和商品，原子写入预占与待投递任务，返回受理凭证。
     */
    @Override
    public SeckillResult createOrder(SeckillOrderFormDTO form) {
        return createOrder(form, LocalDateTime.now(BUSINESS_ZONE));
    }

    SeckillResult createOrder(SeckillOrderFormDTO form, LocalDateTime now) {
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
        LocalDate today = now.toLocalDate();
        LocalDateTime startsAt = today.atTime(time);
        if (now.isBefore(startsAt) || !now.isBefore(startsAt.plus(SESSION_DURATION))) {
            throw new BadRequestException("当前场次尚未开始或已结束");
        }

        String sessionKey = sessionKey(today, time);
        if (isSoldOut(sessionKey, form.getItemId())) {
            return new SeckillResult(null, "SOLD_OUT", null, "该商品本场秒杀已售罄");
        }
        String requestId = IdWorker.getIdStr();
        long buyerTtl = Duration.between(now, today.plusDays(1).atStartOfDay()).getSeconds();
        long reservation = redisService.reserve(sessionKey, form, userId, Math.max(buyerTtl, 1), requestId);
        if (reservation == 2) {
            return new SeckillResult(null, "DUPLICATE", null, "每人每天限购一个秒杀商品");
        }
        if (reservation == 3) {
            markSoldOut(sessionKey, form.getItemId());
            return new SeckillResult(null, "SOLD_OUT", null, "该商品本场秒杀已售罄");
        }
        if (reservation != 1) {
            throw new BadRequestException("秒杀场次数据已过期，请刷新页面");
        }

        return new SeckillResult(requestId, "PROCESSING", null);
    }

    public void clearSoldOut(String sessionKey, Long itemId) {
        if (sessionKey != null && itemId != null) {
            soldOutUntil.remove(soldOutKey(sessionKey, itemId));
        }
    }

    private boolean isSoldOut(String sessionKey, Long itemId) {
        String key = soldOutKey(sessionKey, itemId);
        Long expireAt = soldOutUntil.get(key);
        if (expireAt == null) {
            return false;
        }
        if (System.currentTimeMillis() < expireAt) {
            return true;
        }
        soldOutUntil.remove(key, expireAt);
        return false;
    }

    private void markSoldOut(String sessionKey, Long itemId) {
        soldOutUntil.put(soldOutKey(sessionKey, itemId), System.currentTimeMillis() + SOLD_OUT_TTL_MS);
    }

    private String soldOutKey(String sessionKey, Long itemId) {
        return sessionKey + "|" + itemId;
    }

    /**
     * 随机选品并补齐未开售场次。优先跨场次不重复，候选商品不足时允许跨场次复用。
     */
    @Override
    public void warmUpSessions(LocalDate date) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        List<LocalTime> missingTimes = new ArrayList<>();
        Set<Long> usedIds = new HashSet<>();
        for (LocalTime time : SESSION_TIMES) {
            String key = sessionKey(date, time);
            List<SeckillProductDTO> existing = redisService.getProducts(key);
            if (existing.isEmpty()) {
                LocalDateTime startsAt = date.atTime(time);
                if (now.isBefore(startsAt)) {
                    missingTimes.add(time);
                } else if (now.isBefore(startsAt.plus(SESSION_DURATION))) {
                    log.warn("开售中的秒杀场次缓存缺失，场次 {} 暂停抢购", key);
                }
            } else {
                for (SeckillProductDTO product : existing) {
                    if (product.getId() != null) {
                        usedIds.add(product.getId());
                    }
                }
            }
        }
        if (missingTimes.isEmpty()) {
            return;
        }

        int requestSize = Math.min(200, Math.max(SESSION_TIMES.size() * ITEMS_PER_SESSION,
                missingTimes.size() * ITEMS_PER_SESSION + usedIds.size()));
        List<ItemDTO> rawItems = itemClient.queryRandomSeckillItems(requestSize);
        if (CollectionUtils.isEmpty(rawItems)) {
            rawItems = List.of();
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
            long startsAt = date.atTime(time).atZone(BUSINESS_ZONE).toEpochSecond();
            SeckillAllocationDTO request = new SeckillAllocationDTO();
            request.setSessionKey(key);
            request.setStartsAt(startsAt);
            request.setEndsAt(startsAt + SESSION_DURATION.getSeconds());
            request.setQuantity(STOCK_PER_ITEM);
            request.setItemIds(sessionSlice.stream().map(SeckillProductDTO::getId).collect(Collectors.toList()));
            List<ItemDTO> allocated = itemClient.allocateSeckillStock(request);
            if (!allocated.isEmpty()) {
                List<SeckillProductDTO> products = allocated.stream().map(this::toSeckillProduct)
                        .collect(Collectors.toList());
                redisService.initializeSession(key, products, sessionTtl, startsAt);
            }
        }
    }

    /**
     * 将商品转换成场次快照。金额以分计，九折价四舍五入到分。
     */
    private SeckillProductDTO toSeckillProduct(ItemDTO item) {
        SeckillProductDTO product = new SeckillProductDTO();
        BeanUtils.copyProperties(item, product);
        product.setOriginalPrice(item.getPrice());
        product.setSalePrice((int) (((long) item.getPrice() * 9 + 5) / 10));
        product.setStock(item.getStock());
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
    private String status(LocalDateTime start, LocalDateTime now) {
        if (now.isBefore(start)) {
            return "WAITING";
        }
        if (now.isBefore(start.plus(SESSION_DURATION))) {
            return "ONGOING";
        }
        return "ENDED";
    }
}
