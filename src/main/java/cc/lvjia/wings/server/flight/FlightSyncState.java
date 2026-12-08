package cc.lvjia.wings.server.flight;

import cc.lvjia.wings.WingsCore.Names;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;

import java.util.List;

record FlightSyncState(Identifier wing, boolean flying, int timeFlying, FlightAnimationState animation) {
    // 协议编号按下标固定，与加载器的注册表顺序无关。
    private static final List<Identifier> BUILT_IN_WINGS = List.of(
            Names.NONE, Names.WINGLESS, Names.ANGEL, Names.PARROT, Names.BAT, Names.BLUE_BUTTERFLY,
            Names.DRAGON, Names.EVIL, Names.FAIRY, Names.MONARCH_BUTTERFLY, Names.SLIME, Names.FIRE,
            Names.LVJIA_SUPER
    );

    private static final int WING_MASK = 0xF;
    private static final int CUSTOM_WING = 0xF;
    private static final int ANIMATION_MASK = 0x7;
    private static final int FLYING_FLAG = 0x8;

    // 高四位预留三个值，让常见的静止和满展开状态省去计时字段。
    private static final int IDLE_AT_REST = 0x5;
    private static final int LIFT_FULLY_OPEN = 0xD;
    private static final int GLIDE_FULLY_OPEN = 0xE;

    void write(FriendlyByteBuf buf) {
        int wingCode = BUILT_IN_WINGS.indexOf(wing);
        if (wingCode < 0) {
            wingCode = CUSTOM_WING;
        }
        int flags = stateFlags();
        buf.writeByte((flags << 4) | wingCode);
        if (wingCode == CUSTOM_WING) {
            buf.writeIdentifier(wing);
        }
        if (flags != IDLE_AT_REST && flags != LIFT_FULLY_OPEN && flags != GLIDE_FULLY_OPEN) {
            buf.writeVarInt(timeFlying);
        }
    }

    static FlightSyncState read(FriendlyByteBuf buf) {
        int packed = buf.readUnsignedByte();
        int wingCode = packed & WING_MASK;
        Identifier wing = Names.NONE;
        if (wingCode == CUSTOM_WING) {
            Identifier customWing = Identifier.tryParse(buf.readUtf());
            if (customWing != null) {
                wing = customWing;
            }
        } else if (wingCode < BUILT_IN_WINGS.size()) {
            wing = BUILT_IN_WINGS.get(wingCode);
        }

        int flags = packed >>> 4;
        return switch (flags) {
            case IDLE_AT_REST -> new FlightSyncState(wing, false, 0, FlightAnimationState.IDLE);
            case LIFT_FULLY_OPEN -> new FlightSyncState(wing, true, FlightDefault.MAX_TIME_FLYING, FlightAnimationState.LIFT);
            case GLIDE_FULLY_OPEN -> new FlightSyncState(wing, true, FlightDefault.MAX_TIME_FLYING, FlightAnimationState.GLIDE);
            default -> new FlightSyncState(wing, (flags & FLYING_FLAG) != 0, buf.readVarInt(),
                    FlightAnimationState.byId(flags & ANIMATION_MASK));
        };
    }

    private int stateFlags() {
        if (!flying && animation == FlightAnimationState.IDLE && timeFlying == 0) {
            return IDLE_AT_REST;
        }
        if (flying && timeFlying == FlightDefault.MAX_TIME_FLYING) {
            return switch (animation) {
                case LIFT -> LIFT_FULLY_OPEN;
                case GLIDE -> GLIDE_FULLY_OPEN;
                default -> FLYING_FLAG | animation.id();
            };
        }
        return animation.id() | (flying ? FLYING_FLAG : 0);
    }
}
