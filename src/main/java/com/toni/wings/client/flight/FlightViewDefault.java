package com.toni.wings.client.flight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.toni.wings.client.apparatus.WingForm;
import com.toni.wings.server.flight.Flight;
import com.toni.wings.server.flight.FlightAnimationEngine;
import com.toni.wings.server.flight.FlightAnimationState;
import com.toni.wings.util.function.FloatConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

import java.util.function.Consumer;
import java.util.function.Supplier;

public final class FlightViewDefault implements FlightView {
    private static final WingState ABSENT_ANIMATOR = new WingState() {
        @Override
        public WingState nextAbsent() {
            return this;
        }

        @Override
        public WingState next(WingForm<?> form) {
            return PresentWingState.newState(form);
        }

        @Override
        public void update(Flight flight, Player player) {
        }

        @Override
        public void ifFormPresent(Consumer<FormRenderer> consumer) {
        }
    };

    private final Supplier<Flight> flight;

    private final Player player;

    private WingState animator = ABSENT_ANIMATOR;

    private int lastUpdateTick = Integer.MIN_VALUE;

    public FlightViewDefault(Player player, Supplier<Flight> flight) {
        this.player = player;
        this.flight = flight;
    }

    @Override
    public void ifFormPresent(Consumer<FormRenderer> consumer) {
        this.animator.ifFormPresent(consumer);
    }

    @Override
    public void tick() {
        int currentTick = this.player.tickCount;
        if (this.lastUpdateTick == currentTick) {
            return;
        }
        this.lastUpdateTick = currentTick;
        Flight flight = this.flight.get();
        this.animator = WingForm.get(flight.getWing())
            .map(view -> this.animator.next(view))
            .orElseGet(this.animator::nextAbsent);
        this.animator.update(flight, this.player);
    }

    @Override
    public void tickEyeHeight(float value, FloatConsumer valueOut) {
        Flight flight = this.flight.get();
        if (flight.isFlying() || (flight.getFlyingAmount(1.0F) > 0.0F && this.player.getPose() == Pose.FALL_FLYING)) {
            valueOut.accept(1.0F);
        }
    }

    private interface Strategy {
        void update(Flight flight, Player player);

        void ifFormPresent(Consumer<FormRenderer> consumer);
    }

    interface WingState {
        WingState nextAbsent();

        WingState next(WingForm<?> form);

        void update(Flight flight, Player player);

        void ifFormPresent(Consumer<FormRenderer> consumer);
    }

    private static final class PresentWingState implements WingState {
        private final WingForm<?> wing;

        private final Strategy behavior;

        private PresentWingState(WingForm<?> wing, Strategy behavior) {
            this.wing = wing;
            this.behavior = behavior;
        }

        @Override
        public WingState nextAbsent() {
            return ABSENT_ANIMATOR;
        }

        @Override
        public WingState next(WingForm<?> form) {
            if (this.wing.equals(form)) {
                return this;
            }
            return PresentWingState.newState(form);
        }

        @Override
        public void update(Flight flight, Player player) {
            this.behavior.update(flight, player);
        }

        @Override
        public void ifFormPresent(Consumer<FormRenderer> consumer) {
            this.behavior.ifFormPresent(consumer);
        }

        public static <T extends Animator> WingState newState(WingForm<T> shape) {
            return new PresentWingState(shape, new WingStrategy<>(shape));
        }

        private static class WingStrategy<T extends Animator> implements Strategy {
            private final WingForm<T> shape;

            private final T animator;

            private final FormRenderer renderer;

            private final FlightAnimationEngine animationEngine = new FlightAnimationEngine();

            private FlightAnimationState displayedAnimationState;

            public WingStrategy(WingForm<T> shape) {
                this.shape = shape;
                this.animator = shape.createAnimator();
                FlightAnimationVisuals.begin(FlightAnimationState.IDLE, this.animator);
                this.renderer = new FormRenderer() {
                    @Override
                    public ResourceLocation getTexture() {
                        return WingStrategy.this.shape.getTexture();
                    }

                    @Override
                    public RenderType getRenderType() {
                        return WingStrategy.this.shape.getRenderType();
                    }

                    @Override
                    public void render(PoseStack matrixStack, VertexConsumer buffer, int packedLight, int packedOverlay,
                                       float red, float green, float blue, float alpha, float delta) {
                        WingStrategy.this.shape.getModel().render(WingStrategy.this.animator, delta, matrixStack, buffer,
                            packedLight, packedOverlay, red, green, blue, alpha);
                    }
                };
            }

            @Override
            public void update(Flight flight, Player player) {
                this.animator.update();
                if (!player.isLocalPlayer()) {
                    this.applyRemoteAnimationState(flight.getAnimationState());
                    return;
                }
                if (this.animationEngine.tick(flight, player)) {
                    FlightAnimationVisuals.begin(this.animationEngine.getState(), this.animator);
                }
            }

            private void applyRemoteAnimationState(FlightAnimationState state) {
                if (this.displayedAnimationState == state) {
                    return;
                }
                this.displayedAnimationState = state;
                this.animationEngine.load(state);
                FlightAnimationVisuals.begin(state, this.animator);
            }

            @Override
            public void ifFormPresent(Consumer<FormRenderer> consumer) {
                consumer.accept(this.renderer);
            }
        }
    }
}
