package cc.lvjia.wings.server.net.serverbound;

import cc.lvjia.wings.WingsCore;
import cc.lvjia.wings.server.net.Message;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 客户端 -> 服务端：请求重新同步指定玩家的飞行状态。
 * <p>
 * 客户端实体刚加载、首包应用失败（实体尚未创建）或本地快照明显过期时，
 * 可以主动请求一次权威快照，避免只能等待服务的周期补包。
 */
public record MessageRequestFlightSync(int playerId) implements Message {
    public static final CustomPacketPayload.Type<MessageRequestFlightSync> TYPE = new CustomPacketPayload.Type<>(
            WingsCore.locate("r"));
    public static final StreamCodec<FriendlyByteBuf, MessageRequestFlightSync> STREAM_CODEC = StreamCodec.of(
            (buf, message) -> buf.writeVarInt(message.playerId()),
            buf -> new MessageRequestFlightSync(buf.readVarInt()));

    @Override
    public CustomPacketPayload.Type<MessageRequestFlightSync> type() {
        return TYPE;
    }
}
