package ai.hams.pipeline.service;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/**
 * Shares the provider account (50 in flight, 1,000 per minute) fairly between tenants, in Redis,
 * for all pipeline processes together.
 *
 * <ul>
 *   <li>{@code hams:llm:ring} (LIST) and {@code hams:llm:active} (SET): tenants with provider work
 *       waiting, each once. Every permit goes to the next tenant in the ring (round robin), so a
 *       tenant with 10,000 calls gets the same share as a tenant with 5.</li>
 *   <li>{@code hams:llm:inflight} (ZSET permitId to expiry time): requests running now. A permit of a
 *       crashed worker expires after {@code permit-ttl-ms}, so it is never lost.</li>
 *   <li>{@code hams:llm:window} (ZSET permitId to start time): requests started in the last minute (sliding).</li>
 *   <li>{@code hams:llm:cooldown}: set after a 429, pauses all workers for {@code cooldown-ms}.</li>
 * </ul>
 * Redis holds no step ids; MySQL stays the record and {@link TenantRingReconciler} rebuilds the ring.
 */
@Service
public class RedisLlmFairGatekeeper {

    private static final String RING_KEY = "hams:llm:ring";
    private static final String ACTIVE_KEY = "hams:llm:active";
    private static final String INFLIGHT_KEY = "hams:llm:inflight";
    private static final String WINDOW_KEY = "hams:llm:window";
    private static final String COOLDOWN_KEY = "hams:llm:cooldown";

    /** Adds a tenant to the end of the ring unless it is already in it. */
    private static final DefaultRedisScript<Long> ACTIVATE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('SADD', KEYS[2], ARGV[1]) == 1 then redis.call('RPUSH', KEYS[1], ARGV[1]) end
            return 0""", Long.class);

    /** Removes a tenant from the ring. */
    private static final DefaultRedisScript<Long> DEACTIVATE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('SREM', KEYS[2], ARGV[1])
            redis.call('LREM', KEYS[1], 0, ARGV[1])
            return 0""", Long.class);

    /** Takes a permit for the next tenant; see resources/lua/acquire.lua. */
    private static final DefaultRedisScript<String> ACQUIRE_SCRIPT = new DefaultRedisScript<>();

    static {
        ACQUIRE_SCRIPT.setLocation(new ClassPathResource("lua/acquire.lua"));
        ACQUIRE_SCRIPT.setResultType(String.class);
    }

    @Value("${pipeline.llm.max-concurrency}")
    private int maxConcurrency;

    @Value("${pipeline.llm.max-per-minute}")
    private int maxPerMinute;

    @Value("${pipeline.llm.window-ms}")
    private long windowMs;

    @Value("${pipeline.llm.permit-ttl-ms}")
    private long permitTtlMs;

    @Value("${pipeline.llm.cooldown-ms}")
    private long cooldownMs;

    private final StringRedisTemplate stringRedisTemplate;

    /** Creates the gatekeeper with the Redis template. */
    public RedisLlmFairGatekeeper(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * Takes a permit for the next tenant in the ring, in one atomic Lua script.
     *
     * @return the tenant id, or null when a limit is reached, a cooldown is on, or no tenant is waiting
     */
    public Long acquirePermit(String permitId) {
        String tenantId = stringRedisTemplate.execute(ACQUIRE_SCRIPT,
                List.of(RING_KEY, INFLIGHT_KEY, WINDOW_KEY, COOLDOWN_KEY),
                String.valueOf(maxConcurrency), String.valueOf(maxPerMinute), String.valueOf(windowMs),
                String.valueOf(permitTtlMs), permitId);
        return tenantId == null ? null : Long.valueOf(tenantId);
    }

    /** The request finished: it no longer counts as in flight (it still counts in the minute window). */
    public void releasePermit(String permitId) {
        stringRedisTemplate.opsForZSet().remove(INFLIGHT_KEY, permitId);
    }

    /** No request was sent with this permit: remove it from both counters. */
    public void returnUnusedPermit(String permitId) {
        stringRedisTemplate.opsForZSet().remove(INFLIGHT_KEY, permitId);
        stringRedisTemplate.opsForZSet().remove(WINDOW_KEY, permitId);
    }

    /** Adds the tenant to the end of the ring if it is not in it yet (it has provider work waiting). */
    public void activateTenant(long tenantId) {
        stringRedisTemplate.execute(ACTIVATE_SCRIPT, List.of(RING_KEY, ACTIVE_KEY), String.valueOf(tenantId));
    }

    /** Takes the tenant off the ring (it has no provider work to run now). */
    public void deactivateTenant(long tenantId) {
        stringRedisTemplate.execute(DEACTIVATE_SCRIPT, List.of(RING_KEY, ACTIVE_KEY), String.valueOf(tenantId));
    }

    /** After a 429 every worker pauses briefly instead of sending more requests into the limit. */
    public void startCooldown() {
        stringRedisTemplate.opsForValue().set(COOLDOWN_KEY, "1", Duration.ofMillis(cooldownMs));
    }
}
