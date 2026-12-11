-- 下单失败时核对限购标记，匹配才回补一件库存并释放限购资格。
if redis.call('GET', KEYS[3]) ~= ARGV[2] then return 0 end
if redis.call('EXISTS', KEYS[1]) == 1 then redis.call('HINCRBY', KEYS[2], ARGV[1], 1) end
redis.call('DEL', KEYS[3])
return 1
