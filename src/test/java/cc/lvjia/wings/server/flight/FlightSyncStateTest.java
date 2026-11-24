package cc.lvjia.wings.server.flight;

import cc.lvjia.wings.WingsCore.Names;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class FlightSyncStateTest {
    @Test
    void builtInStatesUseAtMostTwoBytes() {
        List<Identifier> wings = List.of(Names.NONE, Names.WINGLESS, Names.ANGEL, Names.PARROT, Names.BAT,
                Names.BLUE_BUTTERFLY, Names.DRAGON, Names.EVIL, Names.FAIRY, Names.MONARCH_BUTTERFLY,
                Names.SLIME, Names.FIRE, Names.LVJIA_SUPER);
        for (Identifier wing : wings) {
            for (FlightAnimationState animation : FlightAnimationState.values()) {
                for (int ticks = 0; ticks <= FlightDefault.MAX_TIME_FLYING; ticks++) {
                    int groundedSize = ticks == 0 && animation == FlightAnimationState.IDLE ? 1 : 2;
                    assertRoundTrip(new FlightSyncState(wing, false, ticks, animation), groundedSize);
                    boolean fullyOpen = ticks == FlightDefault.MAX_TIME_FLYING
                            && (animation == FlightAnimationState.LIFT || animation == FlightAnimationState.GLIDE);
                    assertRoundTrip(new FlightSyncState(wing, true, ticks, animation), fullyOpen ? 1 : 2);
                }
            }
        }
    }

    @Test
    void keepsCustomWingIdsAndOutOfRangeSavedTicks() {
        Identifier customWing = Identifier.parse("addon:custom_wings");
        assertRoundTrip(new FlightSyncState(customWing, false, 0, FlightAnimationState.IDLE),
                2 + customWing.toString().length());
        for (int ticks : new int[] {128, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            assertRoundTrip(new FlightSyncState(Names.ANGEL, true, ticks, FlightAnimationState.LIFT),
                    1 + VarInt.getByteSize(ticks));
        }
    }

    private static void assertRoundTrip(FlightSyncState state, int expectedBytes) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            state.write(buf);
            assertEquals(expectedBytes, buf.readableBytes(), state::toString);
            assertEquals(state, FlightSyncState.read(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
