-- 锁过期后可能已被其他实例获取，只删除仍属于本次任务的锁。
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
