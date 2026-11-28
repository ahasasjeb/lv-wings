package cc.lvjia.wings.client;

import cc.lvjia.wings.WingsMod;
import cc.lvjia.wings.client.asm.AnimatePlayerModelEvent;
import cc.lvjia.wings.client.asm.ApplyPlayerRotationsEvent;
import cc.lvjia.wings.client.asm.GetCameraEyeHeightEvent;
import cc.lvjia.wings.client.audio.WingsSound;
import cc.lvjia.wings.client.event.EmptyOffHandPresentEvent;
import cc.lvjia.wings.client.flight.FlightViews;
import cc.lvjia.wings.client.net.ClientFlightSyncApplier;
import cc.lvjia.wings.server.flight.Flights;
import cc.lvjia.wings.server.net.serverbound.MessageRequestFlightSync;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(value = Dist.CLIENT, modid = WingsMod.ID)
public final class NeoForgeClientEventHandler {
    private NeoForgeClientEventHandler() {
    }

    @SubscribeEvent
    public static void onAnimatePlayerModel(AnimatePlayerModelEvent event) {
        ClientEventHandlerSupport.applyFlightPose(event.getEntity(), event.getModel(), event.getTicksExisted(),
                event.getPitch());
    }

    @SubscribeEvent
    public static void onApplyRotations(ApplyPlayerRotationsEvent event) {
        ClientEventHandlerSupport.applyPlayerRotations(event.getEntity(), event.getMatrixStack(), event.getDelta());
    }

    @SubscribeEvent
    public static void onGetCameraEyeHeight(GetCameraEyeHeightEvent event) {
        ClientEventHandlerSupport.tickCameraEyeHeight(event.getEntity(), event.getValue(), event::setValue);
    }

    @SubscribeEvent
    public static void onCameraSetup(ViewportEvent.ComputeCameraAngles event) {
        event.setRoll(ClientEventHandlerSupport.computeCameraRoll((float) event.getPartialTick()));
    }

    @SubscribeEvent
    public static void onEmptyOffHandPresentEvent(EmptyOffHandPresentEvent event) {
        if (Flights.get(event.getPlayer()).isFlying()) {
            event.allow();
        }
    }

    @SubscribeEvent
    public static void onEntityJoinWorld(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof AbstractClientPlayer player && !player.isLocalPlayer()) {
            // 客户端实体已经创建，但服务端 START_TRACKING 快照可能还没到/曾被丢弃。
            ClientPacketListener listener = Minecraft.getInstance().getConnection();
            if (listener != null && NetworkRegistry.hasChannel(listener, MessageRequestFlightSync.TYPE.id())) {
                ClientPacketDistributor.sendToServer(new MessageRequestFlightSync(player.getId()));
            }
        }
        Flights.ifPlayer(event.getEntity(), player -> player.isLocalPlayer(),
                (player, flight) -> Minecraft.getInstance().getSoundManager().play(new WingsSound(player, flight)));
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof AbstractClientPlayer player) {
            FlightViews.invalidate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player entity = event.getEntity();
        if (entity instanceof AbstractClientPlayer player) {
            Flights.get(player).tick(player);
            FlightViews.get(player).tick();
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientFlightSyncApplier.tick(Minecraft.getInstance().level);
        ClientEventHandlerSupport.tickClientDimension();
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientFlightSyncApplier.clear();
    }

}
