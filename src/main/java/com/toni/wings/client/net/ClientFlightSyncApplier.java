package com.toni.wings.client.net;

import com.toni.wings.server.flight.Flight;
import com.toni.wings.server.flight.Flights;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.lang.ref.WeakReference;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ClientFlightSyncApplier {
    private static final Logger LOGGER = LogManager.getLogger("WingsNetwork");

    // 玩家实体可能比同步包晚到（加入、重生、切换维度、跨追踪范围）。
    // 保留几秒，等实体出现后再应用，而不是直接丢掉权威快照。
    private static final int MAX_PENDING_TICKS = 100;

    private static final int MAX_PENDING_SYNCS = 256;

    private static final Map<Integer, PendingSync> PENDING = new LinkedHashMap<>();

    private ClientFlightSyncApplier() {
    }

    public static void receive(int playerId, Flight snapshot) {
        apply(playerId, snapshot, Minecraft.getInstance().level);
    }

    private static void apply(int playerId, Flight snapshot, Level level) {
        ApplyResult result = tryApply(playerId, snapshot, level);
        if (result != ApplyResult.RETRY) {
            // 新快照已经落地，丢弃同一玩家更早的积压包，避免旧的翅膀状态反扑。
            PENDING.remove(playerId);
            return;
        }
        if (!PENDING.containsKey(playerId) && PENDING.size() >= MAX_PENDING_SYNCS) {
            // 异常情况下兜底限制队列长度，按插入顺序丢弃最旧的快照。
            Iterator<Integer> oldest = PENDING.keySet().iterator();
            if (oldest.hasNext()) {
                oldest.next();
                oldest.remove();
            }
        }
        PENDING.put(playerId, new PendingSync(snapshot, level == null ? null : new WeakReference<>(level),
                MAX_PENDING_TICKS));
        LOGGER.debug("Deferred sync_flight for entity id={} until the client entity exists", playerId);
    }

    /**
     * 断开连接时清空积压，避免旧服务器的快照在重连后按实体 id 误应用。
     */
    public static void clear() {
        PENDING.clear();
    }

    /**
     * 每个客户端 tick 调用一次，重试暂时找不到实体的同步包。
     */
    public static void tick(Level level) {
        if (PENDING.isEmpty() || level == null) {
            return;
        }
        Iterator<Map.Entry<Integer, PendingSync>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, PendingSync> entry = iterator.next();
            PendingSync pending = entry.getValue();
            WeakReference<Level> expectedLevel = pending.level();
            if (expectedLevel != null && expectedLevel.get() != level) {
                // 只要快照原本绑定了 Level，就要求它和当前 Level 是同一实例。
                // WeakReference 已被 GC 回收时 get() 返回 null，同样视为旧世界快照丢弃，
                // 避免旧维度的积压数据误应用到新维度的同 id 实体。
                iterator.remove();
                continue;
            }
            ApplyResult result = tryApply(entry.getKey(), pending.snapshot(), level);
            if (result == ApplyResult.APPLIED || result == ApplyResult.INVALID) {
                iterator.remove();
            } else if (pending.remainingTicks() <= 1) {
                iterator.remove();
                LOGGER.warn("Giving up sync_flight for entity id={} after {} ticks", entry.getKey(),
                        MAX_PENDING_TICKS);
            } else {
                entry.setValue(pending.retry());
            }
        }
    }

    private static ApplyResult tryApply(int playerId, Flight snapshot, Level level) {
        if (level == null) {
            return ApplyResult.RETRY;
        }
        Entity entity = level.getEntity(playerId);
        if (entity == null) {
            return ApplyResult.RETRY;
        }
        if (!(entity instanceof Player player)) {
            LOGGER.warn("Received sync_flight for non-player entity id={}", playerId);
            return ApplyResult.INVALID;
        }
        Flight flight = Flights.get(player).orElse(null);
        if (flight == null) {
            return ApplyResult.RETRY;
        }
        flight.clone(snapshot);
        LOGGER.debug("Synced flight data for player {} (flying={}, wing={})",
                player.getName().getString(), flight.isFlying(), flight.getWing());
        return ApplyResult.APPLIED;
    }

    private enum ApplyResult {
        APPLIED,
        RETRY,
        INVALID
    }

    private record PendingSync(Flight snapshot, WeakReference<Level> level, int remainingTicks) {
        private PendingSync retry() {
            return new PendingSync(this.snapshot, this.level, this.remainingTicks - 1);
        }
    }
}
