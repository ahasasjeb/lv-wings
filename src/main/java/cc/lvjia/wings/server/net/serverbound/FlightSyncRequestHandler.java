package cc.lvjia.wings.server.net.serverbound;

import cc.lvjia.wings.server.flight.Flight;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * 处理客户端主动发起的飞行状态重同步请求。
 * <p>
 * 请求只允许查询与发起者处于同一维度、且当前仍在线的玩家；每个 tick
 * 允许一个有限的突发量，防止恶意客户端用高频请求放大服务端发包。
 */
public final class FlightSyncRequestHandler {
    // 加入服务器/切换维度时客户端可能一次性请求多个玩家，允许一个适度的突发。
    private static final int MAX_REQUESTS_PER_TICK = 128;

    private static final Map<UUID, RequestWindow> REQUEST_WINDOWS = new HashMap<>();

    private FlightSyncRequestHandler() {
    }

    public static void handle(ServerPlayer requester, int targetId, Function<Player, Flight> flights) {
        if (requester == null || !allowRequest(requester)) {
            return;
        }
        Entity target = requester.level().getEntity(targetId);
        if (!(target instanceof Player player) || player == requester) {
            return;
        }
        // 只回发给请求者，避免把一次查询放大成广播。
        flights.apply(player).sync(Flight.PlayerSet.ofPlayer(requester));
    }

    public static void clear(Player player) {
        REQUEST_WINDOWS.remove(player.getUUID());
    }

    private static boolean allowRequest(ServerPlayer player) {
        int tick = player.tickCount;
        RequestWindow window = REQUEST_WINDOWS.get(player.getUUID());
        if (window == null || window.tick() != tick) {
            REQUEST_WINDOWS.put(player.getUUID(), new RequestWindow(tick, 1));
            return true;
        }
        if (window.count() >= MAX_REQUESTS_PER_TICK) {
            return false;
        }
        REQUEST_WINDOWS.put(player.getUUID(), new RequestWindow(tick, window.count() + 1));
        return true;
    }

    private record RequestWindow(int tick, int count) {
    }
}
