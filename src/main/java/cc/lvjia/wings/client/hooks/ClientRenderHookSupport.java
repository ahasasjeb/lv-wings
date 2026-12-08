package cc.lvjia.wings.client.hooks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

public final class ClientRenderHookSupport {
    private ClientRenderHookSupport() {
    }

    public static void withResolvedPlayer(@Nullable AvatarRenderState state, Consumer<AbstractClientPlayer> action) {
        AbstractClientPlayer player = resolvePlayer(state);
        if (player != null) {
            action.accept(player);
        }
    }

    public static @Nullable AbstractClientPlayer resolvePlayer(@Nullable AvatarRenderState state) {
        if (state == null) {
            return null;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            return null;
        }
        Entity entity = level.getEntity(state.id);
        return entity instanceof AbstractClientPlayer found ? found : null;
    }
}
