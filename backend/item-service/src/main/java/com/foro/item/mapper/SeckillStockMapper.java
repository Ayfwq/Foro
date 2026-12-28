package com.foro.item.mapper;

import lombok.Data;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SeckillStockMapper {
    @Insert("INSERT IGNORE INTO seckill_session (session_key, starts_at, ends_at) VALUES (#{key}, #{startsAt}, #{endsAt})")
    int createSession(@Param("key") String key, @Param("startsAt") long startsAt, @Param("endsAt") long endsAt);

    @Select("SELECT starts_at, ends_at, settled FROM seckill_session WHERE session_key = #{key} FOR UPDATE")
    Session lockSession(@Param("key") String key);

    @Update("UPDATE item SET stock = stock - #{quantity} WHERE id = #{itemId} AND stock >= #{quantity} AND status = 1 AND price > 0")
    int allocate(@Param("itemId") long itemId, @Param("quantity") int quantity);

    @Insert("INSERT INTO seckill_stock (session_key, item_id, remaining, snapshot) VALUES (#{key}, #{itemId}, #{quantity}, #{snapshot})")
    void insertAllocation(@Param("key") String key, @Param("itemId") long itemId,
                          @Param("quantity") int quantity, @Param("snapshot") String snapshot);

    @Select("SELECT item_id, remaining, snapshot FROM seckill_stock WHERE session_key = #{key} ORDER BY item_id FOR UPDATE")
    List<Allocation> lockAllocations(@Param("key") String key);

    @Insert("INSERT IGNORE INTO seckill_stock_log (order_id, session_key, item_id, created_at) VALUES (#{orderId}, #{key}, #{itemId}, #{now})")
    int insertConsumeLog(@Param("orderId") long orderId, @Param("key") String key, @Param("itemId") long itemId, @Param("now") long now);

    @Update("UPDATE seckill_stock s JOIN seckill_session ss ON s.session_key = ss.session_key " +
            "SET s.remaining = s.remaining - 1 " +
            "WHERE s.session_key = #{key} AND s.item_id = #{itemId} AND s.remaining > 0 " +
            "AND ss.settled = 0 AND #{now} >= ss.starts_at AND #{now} < ss.ends_at")
    int consumeConditional(@Param("key") String key, @Param("itemId") long itemId, @Param("now") long now);

    @Update("UPDATE seckill_stock SET remaining = remaining + 1 WHERE session_key = #{key} AND item_id = #{itemId}")
    int restore(@Param("key") String key, @Param("itemId") long itemId);

    @Select("SELECT session_key FROM seckill_session WHERE settled = 0 AND ends_at <= UNIX_TIMESTAMP() ORDER BY ends_at LIMIT 100")
    List<String> findExpired();

    @Update("UPDATE seckill_stock SET remaining = 0, settled = 1 WHERE session_key = #{key} AND item_id = #{itemId}")
    void clearBalance(@Param("key") String key, @Param("itemId") long itemId);

    @Update("UPDATE seckill_session SET settled = 1 WHERE session_key = #{key}")
    void markSettled(@Param("key") String key);

    @Data
    class Session {
        private long startsAt;
        private long endsAt;
        private boolean settled;
    }

    @Data
    class Allocation {
        private long itemId;
        private int remaining;
        private String snapshot;
    }
}
