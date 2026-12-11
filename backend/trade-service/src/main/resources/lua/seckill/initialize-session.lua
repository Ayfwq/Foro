-- ARGV 依次为商品 JSON、有效期、开售时间戳及成对的商品 ID 和库存。
-- 写入时再次检查开售时间，防止选品过程中跨过开售时刻。
if tonumber(redis.call('TIME')[1]) >= tonumber(ARGV[3]) then return 0 end
if redis.call('EXISTS', KEYS[1], KEYS[2]) > 0 then return 0 end
redis.call('HSET', KEYS[2], unpack(ARGV, 4))
redis.call('EXPIRE', KEYS[2], ARGV[2])
redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])
return 1
