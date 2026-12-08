package com.toni.wings.server.net.serverbound;

import com.toni.wings.server.flight.Flight;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import com.toni.wings.server.flight.Flights;

/**
 * 处理客户端主动发起的飞行状态重同步请求。
 * <p>
 * 请求只允许查询与发起者处于同一维度、仍在请求者区块追踪范围内且在线的玩家；
 * 同时通过令牌桶限制持续请求频率，防止恶意客户端用高频请求放大服务端发包。
 */
public final class FlightSyncRequestHandler {
    private static final FlightSyncRequestLimiter REQUEST_LIMITER = new FlightSyncRequestLimiter();

    private FlightSyncRequestHandler() {
    }

    public static void handle(ServerPlayer requester, int targetId) {
        if (requester == null) {
            return;
        }
        int tick = requester.serverLevel().getServer().getTickCount();
        if (!REQUEST_LIMITER.tryAcquire(requester.getUUID(), tick)) {
            return;
        }
        Entity target = requester.serverLevel().getEntity(targetId);
        if (!(target instanceof Player player) || player == requester) {
            return;
        }
        // 目标必须仍在请求者的区块追踪范围内，避免查询同维度任意实体 id。
        if (!requester.getChunkTrackingView().contains(player.chunkPosition())) {
            return;
        }
        // 只回发给请求者，避免把一次查询放大成广播。
        Flights.get(player).ifPresent(flight -> flight.sync(Flight.PlayerSet.ofPlayer(requester)));
    }

    public static void clear(Player player) {
        REQUEST_LIMITER.clear(player.getUUID());
    }
}
