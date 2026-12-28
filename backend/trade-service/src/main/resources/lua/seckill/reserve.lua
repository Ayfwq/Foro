-- 库存、限购、请求状态和待发任务同一脚本写入。库存 Hash 只包含预热的商品。
if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
if redis.call('EXISTS', KEYS[3]) == 1 then return 2 end
local stock = tonumber(redis.call('HGET', KEYS[2], ARGV[1]))
if not stock then return -1 end
if stock <= 0 then return 3 end
if redis.call('EXISTS', KEYS[4]) == 1 then return -1 end
redis.call('HINCRBY', KEYS[2], ARGV[1], -1)
redis.call('SET', KEYS[3], ARGV[2], 'EX', ARGV[3])
redis.call('HSET', KEYS[4], 'status', 'PROCESSING', 'user', ARGV[4], 'item', ARGV[1],
    'session', ARGV[5], 'address', ARGV[6], 'payment', ARGV[7])
redis.call('ZADD', KEYS[5], 0, ARGV[2])
return 1
