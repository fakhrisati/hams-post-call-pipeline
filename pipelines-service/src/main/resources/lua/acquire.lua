-- Takes one provider permit for the next tenant in the ring, or returns false.
-- KEYS: 1 ring (LIST), 2 inflight (ZSET permitId -> expiry ms), 3 window (ZSET permitId -> start ms), 4 cooldown (STRING)
-- ARGV: 1 maxInFlight, 2 maxPerWindow, 3 windowMs, 4 permitTtlMs, 5 permitId
local time = redis.call('TIME')
local nowMs = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

-- drop permits of workers that died, and requests older than the window
redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', nowMs)
redis.call('ZREMRANGEBYSCORE', KEYS[3], '-inf', nowMs - tonumber(ARGV[3]))

if redis.call('EXISTS', KEYS[4]) == 1 then return false end
if redis.call('ZCARD', KEYS[2]) >= tonumber(ARGV[1]) then return false end
if redis.call('ZCARD', KEYS[3]) >= tonumber(ARGV[2]) then return false end

-- round robin: take the first tenant and move it to the end
local tenantId = redis.call('LMOVE', KEYS[1], KEYS[1], 'LEFT', 'RIGHT')
if not tenantId then return false end

redis.call('ZADD', KEYS[2], nowMs + tonumber(ARGV[4]), ARGV[5])
redis.call('ZADD', KEYS[3], nowMs, ARGV[5])
return tenantId
