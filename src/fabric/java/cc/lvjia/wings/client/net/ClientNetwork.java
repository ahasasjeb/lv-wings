package cc.lvjia.wings.client.net;

import cc.lvjia.wings.WingsAttachments;
import cc.lvjia.wings.server.net.clientbound.MessageSyncFlight;
import cc.lvjia.wings.server.net.serverbound.MessageRequestFlightSync;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/**
 * Fabric 客户端网络接收注册。
 */
@SuppressWarnings("null")
public final class ClientNetwork {
    private ClientNetwork() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(MessageSyncFlight.TYPE, ClientNetwork::handleSyncFlight);
    }

    private static void handleSyncFlight(MessageSyncFlight message, ClientPlayNetworking.Context context) {
        // 网络线程回调：通过 client executor 切到主线程安全更新世界/实体数据。
        context.client().execute(() -> ClientFlightSyncApplier.apply(message.playerId(), message.flight(),
                Minecraft.getInstance().level, WingsAttachments::hasFlight, WingsAttachments::getFlight));
    }

    // 客户端实体刚加载时向服务端索取一次权威快照，弥补 START_TRACKING 与实体创建的时序差。
    public static void requestFlightSync(int playerId) {
        if (ClientPlayNetworking.canSend(MessageRequestFlightSync.TYPE)) {
            ClientPlayNetworking.send(new MessageRequestFlightSync(playerId));
        }
    }
}
