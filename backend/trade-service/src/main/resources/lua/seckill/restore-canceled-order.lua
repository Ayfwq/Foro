-- 取消已建订单时，只有成功删除订单映射的调用才能回补一件库存。
if redis.call('HDEL', KEYS[2], ARGV[2]) == 0 then return 0 end
if redis.call('EXISTS', KEYS[1]) == 1 then redis.call('HINCRBY', KEYS[1], ARGV[1], 1) end
return 1
