package com.toni.wings.server.net.serverbound;

import com.toni.wings.server.flight.Flight;
import net.minecraft.server.level.ServerPlayer;

public final class ControlFlyingMessageHandler {
    private static final ControlFlyingRateLimiter RATE_LIMITER = new ControlFlyingRateLimiter();

    private ControlFlyingMessageHandler() {
    }

    public static void handle(ServerPlayer player, boolean requestedFlying, Flight flight) {
        if (!RATE_LIMITER.tryAcquire(player.getUUID(), player.tickCount,
                () -> flight.sync(Flight.PlayerSet.ofSelf()))) {
            return;
        }

        if (player.isSpectator() || requestedFlying && (!player.isAlive() || !flight.canFly(player))) {
            flight.setIsFlying(false, Flight.PlayerSet.ofOthers());
        } else {
            flight.setIsFlying(requestedFlying, Flight.PlayerSet.ofOthers());
        }
        flight.sync(Flight.PlayerSet.ofSelf());
    }

    public static void flushCorrection(ServerPlayer player) {
        RATE_LIMITER.flushCorrection(player.getUUID());
    }

    public static void clearRateLimit(ServerPlayer player) {
        RATE_LIMITER.clear(player.getUUID());
    }
}
