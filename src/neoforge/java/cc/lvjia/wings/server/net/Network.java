package cc.lvjia.wings.server.net;

import cc.lvjia.wings.WingsAttachments;
import cc.lvjia.wings.client.net.ClientFlightSyncApplier;
import cc.lvjia.wings.server.net.clientbound.MessageSyncFlight;
import cc.lvjia.wings.server.net.serverbound.FlightSyncRequestHandler;
import cc.lvjia.wings.server.net.serverbound.MessageControlFlying;
import cc.lvjia.wings.server.net.serverbound.MessageRequestFlightSync;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

// NeoForge 网络通道：注册 payload + 发送工具
public final class Network {
    private static final Logger LOGGER = LogManager.getLogger("WingsNetwork");
    // payload 注册版本号；新增 optional 通道不需要提高版本，保持旧客户端可连接。
    private static final String VERSION = "2";

    public void register(IEventBus modBus) {
        modBus.addListener(this::onRegisterPayloadHandlers);
    }

    // 在 RegisterPayloadHandlersEvent 中注册 payload 编解码和处理器
    private void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);

        // 控制指令走客户端→服务端（optional 表示非必须）
        registrar.optional()
                .playToServer(MessageControlFlying.TYPE, MessageControlFlying.STREAM_CODEC, MessageControlFlying::handle);
        registrar.optional()
                .playToServer(MessageRequestFlightSync.TYPE, MessageRequestFlightSync.STREAM_CODEC,
                        Network::handleRequestFlightSync);

        // 飞行快照走服务端→客户端
        registrar.playToClient(MessageSyncFlight.TYPE, MessageSyncFlight.STREAM_CODEC, Network::handleSyncFlight);

        LOGGER.info("Network payloads registered (version={})", VERSION);
    }

    private static void handleSyncFlight(MessageSyncFlight message, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 登录/断线切换瞬间 context.player() 可能为空，此时传 null 交给
            // ClientFlightSyncApplier 延迟到世界可用后再应用。
            Player receiver = context.player();
            Level level = receiver != null ? receiver.level() : null;
            ClientFlightSyncApplier.apply(message.playerId(), message.flight(), level,
                    player -> player.hasData(WingsAttachments.FLIGHT.get()),
                    player -> player.getData(WingsAttachments.FLIGHT.get()));
        });
    }

    private static void handleRequestFlightSync(MessageRequestFlightSync message, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                FlightSyncRequestHandler.handle(player, message.playerId(),
                        target -> target.getData(WingsAttachments.FLIGHT.get()));
            }
        });
    }

    // 向指定玩家发送消息
    public void sendToPlayer(Message message, ServerPlayer player) {
        LOGGER.debug("Sending {} to player {}", message.type().id(), player.getName().getString());
        PacketDistributor.sendToPlayer(player, message);
    }

    // 向追踪实体的所有玩家广播消息
    public void sendToAllTracking(Message message, Entity entity) {
        LOGGER.debug("Sending {} tracking entity={}", message.type().id(), entity.getName().getString());
        PacketDistributor.sendToPlayersTrackingEntity(entity, message);
    }
}
