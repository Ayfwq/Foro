-- 请求只能从处理中转为终态。重复投递或补偿不能释放其他请求的资格。
if redis.call('HGET', KEYS[1], 'status') ~= 'PROCESSING' then return 0 end
if ARGV[2] == 'FAILED' and redis.call('GET', KEYS[2]) == ARGV[1] then
    if redis.call('HEXISTS', KEYS[3], ARGV[3]) == 1 then
        redis.call('HINCRBY', KEYS[3], ARGV[3], 1)
    end
    redis.call('DEL', KEYS[2])
end
redis.call('HSET', KEYS[1], 'status', ARGV[2], 'finishedAt', ARGV[4])
redis.call('EXPIRE', KEYS[1], 172800)
redis.call('ZREM', KEYS[4], ARGV[1])
return 1
