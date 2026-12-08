package com.toni.wings.server.flight;

import com.google.common.collect.Lists;
import com.toni.wings.WingsMod;
import com.toni.wings.server.apparatus.FlightApparatus;
import com.toni.wings.server.effect.WingsEffects;
import com.toni.wings.util.CubicBezier;
import com.toni.wings.util.MathH;
import com.toni.wings.util.NBTSerializer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

public final class FlightDefault implements Flight {
    private static final CubicBezier FLY_AMOUNT_CURVE = new CubicBezier(0.37F, 0.13F, 0.3F, 1.12F);

    private static final int INITIAL_TIME_FLYING = 0;

    private static final int MAX_TIME_FLYING = 20;

    private static final int FULL_SYNC_INTERVAL_TICKS = 600;

    private static final float MIN_SPEED = 0.03F;

    private static final float MAX_SPEED = 0.0715F;

    private static final float Y_BOOST = 0.05F;

    private static final float FALL_REDUCTION = 0.9F;

    private static final float PITCH_OFFSET = 30.0F;

    private static final ResourceLocation DEFAULT_WING_ID = WingsMod.Names.NONE;

    private final List<FlyingListener> flyingListeners = Lists.newArrayList();

    private final List<SyncListener> syncListeners = Lists.newArrayList();

    private final WingState voidState = new WingState(FlightApparatus.NONE, FlightApparatus.FlightState.NONE);

    private final FlightAnimationTracker animationTracker = new FlightAnimationTracker();

    private int fullSyncCountdown = -1;

    private int prevTimeFlying = INITIAL_TIME_FLYING;

    private int timeFlying = INITIAL_TIME_FLYING;

    private boolean isFlying;

    private FlightAnimationState animationState = FlightAnimationState.IDLE;

    private FlightApparatus flightApparatus = FlightApparatus.NONE;

    private WingState state = this.voidState;

    private static ResourceLocation wingIdFor(FlightApparatus wing) {
        ResourceLocation key = wing != null ? WingsMod.WINGS.getKey(wing) : null;
        return key != null ? key : DEFAULT_WING_ID;
    }

    private static FlightApparatus wingFrom(ResourceLocation id) {
        return id != null ? WingsMod.WINGS.getOptional(id).orElse(FlightApparatus.NONE) : FlightApparatus.NONE;
    }

    private static FlightApparatus wingFrom(String rawId) {
        return wingFrom(ResourceLocation.tryParse(rawId));
    }

    @Override
    public void setIsFlying(boolean isFlying, PlayerSet players) {
        if (this.isFlying != isFlying) {
            this.isFlying = isFlying;
            this.flyingListeners.forEach(FlyingListener.onChangeUsing(isFlying));
            this.sync(players);
        }
    }

    @Override
    public boolean isFlying() {
        return this.isFlying;
    }

    @Override
    public void setTimeFlying(int timeFlying) {
        this.timeFlying = Mth.clamp(timeFlying, INITIAL_TIME_FLYING, MAX_TIME_FLYING);
    }

    @Override
    public int getTimeFlying() {
        return this.timeFlying;
    }

    @Override
    public void setWing(FlightApparatus wing, PlayerSet players) {
        Objects.requireNonNull(wing);
        if (this.flightApparatus != wing) {
            this.flightApparatus = wing;
            this.sync(players);
        }
    }

    @Override
    public FlightApparatus getWing() {
        return this.flightApparatus;
    }

    @Override
    public FlightAnimationState getAnimationState() {
        return this.animationState;
    }

    @Override
    public void setAnimationState(FlightAnimationState animationState) {
        this.loadAnimationState(animationState);
    }

    @Override
    public float getFlyingAmount(float delta) {
        return FLY_AMOUNT_CURVE
                .eval(MathH.lerp(this.getPrevTimeFlying(), this.getTimeFlying(), delta) / MAX_TIME_FLYING);
    }

    private void setPrevTimeFlying(int prevTimeFlying) {
        this.prevTimeFlying = prevTimeFlying;
    }

    private void loadTimeFlying(int timeFlying) {
        this.setTimeFlying(timeFlying);
        this.setPrevTimeFlying(this.getTimeFlying());
    }

    private int getPrevTimeFlying() {
        return this.prevTimeFlying;
    }

    @Override
    public void registerFlyingListener(FlyingListener listener) {
        this.flyingListeners.add(listener);
    }

    @Override
    public void registerSyncListener(SyncListener listener) {
        this.syncListeners.add(listener);
    }

    @Override
    public boolean canFly(Player player) {
        return this.hasEffect(player)
                && player.getFoodData().getFoodLevel() > 0
                && this.flightApparatus.isUsable(player);
    }

    @Override
    public boolean hasEffect(Player player) {
        return WingsEffects.WINGS.isBound() && player.hasEffect(WingsEffects.WINGS);
    }

    @Override
    public boolean canLand(Player player) {
        return this.flightApparatus.isLandable(player);
    }

    private void onWornUpdate(Player player) {
        if (player.isEffectiveAi()) {
            if (this.isFlying()) {
                float speed = (float) Mth.clampedLerp(MIN_SPEED, MAX_SPEED, player.zza);
                float elevationBoost = MathH.transform(
                        Math.abs(player.getXRot()),
                        45.0F, 90.0F,
                        1.0F, 0.0F);
                float pitch = -MathH.toRadians(player.getXRot() - PITCH_OFFSET * elevationBoost);
                float yaw = -MathH.toRadians(player.getYRot()) - MathH.PI;
                float vxz = -Mth.cos(pitch);
                float vy = Mth.sin(pitch);
                // 仰头（俯仰<0）时垂直速度适当缩放，避免抬头飞速度过快
                if (player.getXRot() < 0.0F) {
                    float verticalSpeedScale = MathH.transform(
                            -player.getXRot(),
                            0.0F, 90.0F,
                            1.0F, 0.8F);
                    vy = vy * verticalSpeedScale;
                }
                // 向上因子：低头俯冲时升力递减，抬头超过 30° 时也递减（模拟失速）
                float upwardFactor = 1.0F;
                if (player.getXRot() > 0.0F) {
                    upwardFactor = elevationBoost;
                } else if (player.getXRot() < -30.0F) {
                    float pitchAbs = -player.getXRot();
                    upwardFactor = MathH.transform(
                            pitchAbs,
                            30.0F, 90.0F,
                            1.0F, 0.72F);
                }
                float vz = Mth.cos(yaw);
                float vx = Mth.sin(yaw);
                player.setDeltaMovement(player.getDeltaMovement().add(
                        vx * vxz * speed,
                        vy * speed + Y_BOOST * upwardFactor,
                        vz * vxz * speed));
            }
            if (this.canLand(player)) {
                Vec3 mot = player.getDeltaMovement();
                if (mot.y() < 0.0D) {
                    player.setDeltaMovement(mot.multiply(1.0D, FALL_REDUCTION, 1.0D));
                }
                player.fallDistance = 0.0F;
            }
        }
        if (!player.level().isClientSide) {
            if (this.canFly(player)) {
                (this.state = this.state.next(this.flightApparatus)).onUpdate(player);
            } else if (this.isFlying()) {
                this.setIsFlying(false, PlayerSet.ofAll());
                this.state = this.state.notFlying();
            }
        }
    }

    @Override
    public void tick(Player player) {
        if (player.isSpectator()) {
            boolean changed = this.isFlying() || this.getTimeFlying() != INITIAL_TIME_FLYING;
            this.loadTimeFlying(INITIAL_TIME_FLYING);
            changed |= this.getAnimationState() != FlightAnimationState.IDLE;
            this.setAnimationState(FlightAnimationState.IDLE);
            this.state = this.state.notFlying();
            this.setIsFlying(false, PlayerSet.empty());
            if (changed && player instanceof ServerPlayer) {
                this.sync(PlayerSet.ofAll());
            }
            return;
        }

        boolean hasEffect = this.hasEffect(player);
        if (hasEffect || !player.isEffectiveAi()) {
            if (!hasEffect && !player.level().isClientSide) {
                this.setWing(FlightApparatus.NONE, PlayerSet.ofAll());
            }
            this.onWornUpdate(player);
        } else if (!player.level().isClientSide) {
            this.setWing(FlightApparatus.NONE, PlayerSet.ofAll());
            if (this.isFlying()) {
                this.setIsFlying(false, PlayerSet.ofAll());
            }
        }
        this.setPrevTimeFlying(this.getTimeFlying());
        if (this.isFlying()) {
            if (this.getTimeFlying() < MAX_TIME_FLYING) {
                this.setTimeFlying(this.getTimeFlying() + 1);
            } else if (player.isLocalPlayer() && player.onGround()) {
                this.setIsFlying(false, PlayerSet.ofOthers());
            }
        } else {
            if (this.getTimeFlying() > INITIAL_TIME_FLYING) {
                this.setTimeFlying(this.getTimeFlying() - 1);
            }
        }
        if (!player.level().isClientSide) {
            boolean shouldSyncAnimation = this.animationTracker.tick(this, player);
            this.animationState = this.animationTracker.getState();
            if (shouldSyncAnimation) {
                this.sync(PlayerSet.ofOthers());
            }
        }
        if (player instanceof ServerPlayer) {
            this.tickFullSync(player);
        }
    }

    private void tickFullSync(Player player) {
        if (this.fullSyncCountdown < 0) {
            this.fullSyncCountdown = Math.floorMod(player.getId(), FULL_SYNC_INTERVAL_TICKS);
        }
        if (--this.fullSyncCountdown > 0) {
            return;
        }
        this.fullSyncCountdown = FULL_SYNC_INTERVAL_TICKS;
        if (this.getWing() != FlightApparatus.NONE || this.isFlying() || this.getTimeFlying() != 0) {
            this.sync(PlayerSet.ofOthers());
        }
    }

    @Override
    public void onFlown(Player player, Vec3 direction) {
        if (this.isFlying()) {
            this.flightApparatus.onFlight(player, direction);
        } else if (player.getDeltaMovement().y() < -0.5D) {
            this.flightApparatus.onLanding(player, direction);
        }
    }

    @Override
    public void clone(Flight other) {
        this.setIsFlying(other.isFlying());
        this.loadTimeFlying(other.getTimeFlying());
        this.setWing(other.getWing());
        this.loadAnimationState(other.getAnimationState());
    }

    @Override
    public void sync(PlayerSet players) {
        this.syncListeners.forEach(SyncListener.onSyncUsing(players));
    }

    @Override
    public void serialize(FriendlyByteBuf buf) {
        buf.writeBoolean(this.isFlying());
        buf.writeVarInt(this.getTimeFlying());
        buf.writeVarInt(WingsMod.WINGS.getId(this.getWing()));
        buf.writeByte(this.getAnimationState().id());
    }

    @Override
    public void deserialize(FriendlyByteBuf buf) {
        this.setIsFlying(buf.readBoolean());
        this.loadTimeFlying(buf.readVarInt());
        // 未知 id 由 DefaultedMappedRegistry 回退到默认的 NONE。
        this.setWing(WingsMod.WINGS.byId(buf.readVarInt()));
        this.loadAnimationState(FlightAnimationState.byId(buf.readUnsignedByte()));
    }

    private void loadAnimationState(FlightAnimationState animationState) {
        this.animationState = Objects.requireNonNull(animationState, "animationState");
        this.animationTracker.load(animationState);
    }

    public static final class Serializer implements NBTSerializer<FlightDefault, CompoundTag> {
        private static final String IS_FLYING = "isFlying";

        private static final String TIME_FLYING = "timeFlying";

        private static final String WING = "wing";

        private final Supplier<FlightDefault> factory;

        public Serializer(Supplier<FlightDefault> factory) {
            this.factory = factory;
        }

        @Override
        public CompoundTag serialize(FlightDefault instance) {
            CompoundTag compound = new CompoundTag();
            compound.putBoolean(IS_FLYING, instance.isFlying());
            compound.putInt(TIME_FLYING, instance.getTimeFlying());
            compound.putString(WING, wingIdFor(instance.getWing()).toString());
            return compound;
        }

        @Override
        public FlightDefault deserialize(CompoundTag compound) {
            FlightDefault f = this.factory.get();
            f.setIsFlying(compound.getBoolean(IS_FLYING));
            f.loadTimeFlying(compound.getInt(TIME_FLYING));
            String wingIdRaw = compound.contains(WING, net.minecraft.nbt.Tag.TAG_STRING)
                    ? compound.getString(WING)
                    : DEFAULT_WING_ID.toString();
            f.setWing(wingFrom(wingIdRaw));
            return f;
        }
    }

    private final class WingState {
        private final FlightApparatus apparatus;

        private final FlightApparatus.FlightState activity;

        private WingState(FlightApparatus apparatus, FlightApparatus.FlightState activity) {
            this.apparatus = apparatus;
            this.activity = activity;
        }

        private WingState notFlying() {
            return FlightDefault.this.voidState;
        }

        private WingState next(FlightApparatus wf) {
            if (this.apparatus.equals(wf)) {
                return this;
            }
            return new WingState(wf, wf.createState(FlightDefault.this));
        }

        private void onUpdate(Player player) {
            this.activity.onUpdate(player);
        }
    }
}
