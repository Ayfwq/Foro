-- KEYS 是场次快照、库存和限购键，ARGV 是商品 ID、预占标记和限购有效期。
if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
if redis.call('EXISTS', KEYS[3]) == 1 then return 2 end
local stock = tonumber(redis.call('HGET', KEYS[2], ARGV[1]))
if not stock then return -1 end
if stock <= 0 then return 3 end
redis.call('HINCRBY', KEYS[2], ARGV[1], -1)
redis.call('SET', KEYS[3], ARGV[2], 'EX', ARGV[3])
return 1
