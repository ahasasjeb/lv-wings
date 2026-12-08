package cc.lvjia.wings.server.flight;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 把飞行动画状态变化节流成可同步的节奏。
 * <p>
 * 状态切换尽快同步，周期快照用于修正客户端的动画状态。
 */
public final class FlightAnimationTracker {
    private static final int PERIODIC_SYNC_INTERVAL_TICKS = 23;
    private static final int CROWDED_PLAYER_COUNT = 24;
    private static final int MIN_BUSY_SYNC_INTERVAL_TICKS = 30;
    private static final int MAX_BUSY_SYNC_INTERVAL_TICKS = 38;
    private static final int MIN_OVERLOADED_SYNC_INTERVAL_TICKS = 42;
    private static final int MAX_OVERLOADED_SYNC_INTERVAL_TICKS = 54;

    // 状态切换后的冷却：避免高频切换时连续发包
    private static final int TRANSITION_SYNC_COOLDOWN_TICKS = 4;

    private final FlightAnimationEngine engine = new FlightAnimationEngine();

    private int ticksSinceSync;

    private int periodicSyncInterval = PERIODIC_SYNC_INTERVAL_TICKS;

    private int transitionSyncCooldown;

    private boolean pendingTransitionSync;

    public FlightAnimationState getState() {
        return this.engine.getState();
    }

    // 强制加载状态后重置定时器，避免刚同步就发冗余包
    public void load(FlightAnimationState state) {
        this.engine.load(state);
        this.ticksSinceSync = 0;
        this.transitionSyncCooldown = 0;
        this.pendingTransitionSync = false;
    }

    // 每 tick 推进状态机，返回 true 表示需要向其他客户端同步
    public boolean tick(Flight flight, Player player) {
        if (this.transitionSyncCooldown > 0) {
            this.transitionSyncCooldown--;
        }

        // 状态机发生了切换
        if (this.engine.tick(flight, player)) {
            this.ticksSinceSync = 0;
            if (this.transitionSyncCooldown == 0) {
                // 冷却已结束，立即同步
                this.transitionSyncCooldown = TRANSITION_SYNC_COOLDOWN_TICKS;
                this.pendingTransitionSync = false;
                return true;
            }
            // 冷却中，标记待同步
            this.pendingTransitionSync = true;
        }

        // 处理积压的待同步状态切换
        if (this.pendingTransitionSync && this.transitionSyncCooldown == 0) {
            this.transitionSyncCooldown = TRANSITION_SYNC_COOLDOWN_TICKS;
            this.pendingTransitionSync = false;
            this.ticksSinceSync = 0;
            return true;
        }

        if (!this.engine.getState().shouldSyncPeriodically()
                || ++this.ticksSinceSync < PERIODIC_SYNC_INTERVAL_TICKS) {
            return false;
        }
        // 到原定发送时间时采样一次。过载时把这批快照分散到后续 tick。
        if (this.ticksSinceSync == PERIODIC_SYNC_INTERVAL_TICKS) {
            this.periodicSyncInterval = PERIODIC_SYNC_INTERVAL_TICKS;
            if (player.level() instanceof ServerLevel level) {
                var server = level.getServer();
                this.periodicSyncInterval = choosePeriodicSyncInterval(server.getPlayerCount(),
                        server.getAverageTickTimeNanos(), server.tickRateManager().nanosecondsPerTick());
            }
        }
        if (this.ticksSinceSync < this.periodicSyncInterval) {
            return false;
        }

        this.ticksSinceSync = 0;
        return true;
    }

    static int choosePeriodicSyncInterval(int playerCount, long averageTickNanos, long tickBudgetNanos) {
        if (averageTickNanos >= tickBudgetNanos) {
            return ThreadLocalRandom.current().nextInt(MIN_OVERLOADED_SYNC_INTERVAL_TICKS,
                    MAX_OVERLOADED_SYNC_INTERVAL_TICKS + 1);
        }
        if (playerCount >= CROWDED_PLAYER_COUNT || averageTickNanos >= tickBudgetNanos * 4 / 5) {
            return ThreadLocalRandom.current().nextInt(MIN_BUSY_SYNC_INTERVAL_TICKS, MAX_BUSY_SYNC_INTERVAL_TICKS + 1);
        }
        return PERIODIC_SYNC_INTERVAL_TICKS;
    }
}
