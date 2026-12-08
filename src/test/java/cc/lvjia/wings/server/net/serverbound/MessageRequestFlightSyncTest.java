package cc.lvjia.wings.server.net.serverbound;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MessageRequestFlightSyncTest {
    @Test
    void roundTripsPlayerId() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MessageRequestFlightSync.STREAM_CODEC.encode(buf, new MessageRequestFlightSync(123456));
            assertEquals(123456, MessageRequestFlightSync.STREAM_CODEC.decode(buf).playerId());
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
