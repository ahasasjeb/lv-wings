package com.toni.wings.mixin;

import com.toni.wings.server.asm.WingsHooks;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Player.class)
public abstract class PlayerPoseUpdater {

    /**
     * 让翅膀飞行中的玩家在 {@code updatePlayerPose()} 里被当作"滑翔"(fall flying),
     * 使姿态变为 {@code Pose.FALL_FLYING}(碰撞盒高度 0.6, 与鞘翅一致), 而不是站立的 1.8。
     *
     * 该 mixin 是"飞行/结束飞行时碰撞盒处理"的核心逻辑。
     * {@code updatePlayerPose()} 每 tick 重新评估, 因此:
     *  - 开始飞行: isFlying() 为 true -> onFlightCheck 返回 true -> 姿态 FALL_FLYING -> 碰撞盒收缩;
     *  - 结束飞行: isFlying() 为 false -> 回退到 vanilla -> 姿态 STANDING -> 碰撞盒恢复。
     *
     * 参考 mod 使用了 MixinExtras 的 @ModifyExpressionValue; 本项目没有该依赖,
     * 故改用等价的标准 @Redirect(INVOKE) 方式(与 ServerGamePacketListenerImplMixin 一致)。
     */
    @Redirect(method = "updatePlayerPose()V",
              at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isFallFlying()Z"))
    private boolean wings$redirectFallFlying(Player player) {
        boolean vanilla = player.isFallFlying();
        return WingsHooks.onFlightCheck(player, vanilla);
    }
}
