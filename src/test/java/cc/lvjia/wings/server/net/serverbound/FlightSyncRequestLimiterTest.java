package cc.lvjia.wings.server.net.serverbound;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightSyncRequestLimiterTest {
    private final FlightSyncRequestLimiter limiter = new FlightSyncRequestLimiter();
    private final UUID playerId = UUID.randomUUID();

    @Test
    void allowsBurstThenRejectsWithinSameTick() {
        for (int i = 0; i < FlightSyncRequestLimiter.MAX_BURST; i++) {
            assertTrue(limiter.tryAcquire(playerId, 100));
        }
        assertFalse(limiter.tryAcquire(playerId, 100));
        assertFalse(limiter.tryAcquire(playerId, 100));
    }

    @Test
    void refillsAtSustainedRateAcrossTicks() {
        for (int i = 0; i < FlightSyncRequestLimiter.MAX_BURST; i++) {
            assertTrue(limiter.tryAcquire(playerId, 0));
        }
        int accepted = 0;
        for (int tick = 1; tick <= 100; tick++) {
            if (limiter.tryAcquire(playerId, tick)) {
                accepted++;
            }
        }
        assertEquals(100, accepted, "Sustained rate should be one request per tick");
    }

    @Test
    void clearRestoresBurstCapacity() {
        for (int i = 0; i < FlightSyncRequestLimiter.MAX_BURST; i++) {
            assertTrue(limiter.tryAcquire(playerId, 100));
        }
        assertFalse(limiter.tryAcquire(playerId, 100));
        limiter.clear(playerId);
        assertTrue(limiter.tryAcquire(playerId, 100));
    }

    @Test
    void tickRollbackDoesNotLockPlayerOut() {
        for (int i = 0; i < FlightSyncRequestLimiter.MAX_BURST; i++) {
            assertTrue(limiter.tryAcquire(playerId, 100));
        }
        assertFalse(limiter.tryAcquire(playerId, 100));
        assertTrue(limiter.tryAcquire(playerId, 0));
    }

    @Test
    void playersHaveIndependentBuckets() {
        UUID otherPlayer = UUID.randomUUID();
        for (int i = 0; i < FlightSyncRequestLimiter.MAX_BURST; i++) {
            assertTrue(limiter.tryAcquire(playerId, 100));
        }
        assertFalse(limiter.tryAcquire(playerId, 100));
        assertTrue(limiter.tryAcquire(otherPlayer, 100));
    }
}
