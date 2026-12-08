package cc.lvjia.wings.server.net.serverbound;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 飞行状态重同步请求的令牌桶限流器。
 * <p>
 * 加入服务器/切换维度时客户端可能一次性请求多个玩家，因此保留一个适度的突发容量；
 * 但持续请求速度按 tick 平滑补充，避免每 tick 都刷满突发量导致长连接上的高频放大。
 * 仅在服务端主线程使用。
 */
final class FlightSyncRequestLimiter {
    static final int MAX_BURST = 128;

    // 每个服务端 tick 补充一个令牌，即持续上限约 20 次/秒。
    private static final double REFILL_PER_TICK = 1.0D;

    private final Map<UUID, Bucket> buckets = new HashMap<>();

    boolean tryAcquire(UUID playerId, int tick) {
        Bucket bucket = this.buckets.get(playerId);
        if (bucket == null) {
            this.buckets.put(playerId, new Bucket(MAX_BURST - 1, tick));
            return true;
        }

        long elapsed = (long) tick - bucket.lastTick();
        if (elapsed < 0) {
            // 实体重建或 tick 计数回退时重新开始，避免旧状态把玩家永久锁死。
            this.buckets.put(playerId, new Bucket(MAX_BURST - 1, tick));
            return true;
        }

        double tokens = Math.min(MAX_BURST, bucket.tokens() + elapsed * REFILL_PER_TICK);
        if (tokens < 1.0D) {
            this.buckets.put(playerId, new Bucket(tokens, tick));
            return false;
        }
        this.buckets.put(playerId, new Bucket(tokens - 1.0D, tick));
        return true;
    }

    void clear(UUID playerId) {
        this.buckets.remove(playerId);
    }

    private record Bucket(double tokens, int lastTick) {
    }
}
