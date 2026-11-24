import cc.lvjia.wings.WingsMod;
import cc.lvjia.wings.client.model.ModelWingsAvian;
import cc.lvjia.wings.client.model.ModelWingsInsectoid;
import cc.lvjia.wings.server.flight.FlightAnimationState;
import cc.lvjia.wings.server.flight.FlightDefault;
import cc.lvjia.wings.server.item.WingsItems;
import cc.lvjia.wings.server.net.Network;
import cc.lvjia.wings.server.net.clientbound.MessageSyncFlight;
import cc.lvjia.wings.server.net.serverbound.MessageControlFlying;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.BrewingRecipe;
import java.nio.file.Files;
import java.nio.file.Path;

public final class MigrationProbe {
    public static void verify() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        WingsItems.register();
        verifyFlightPackets();
        new ModelWingsAvian(ModelWingsAvian.createBodyLayer().bakeRoot());
        new ModelWingsInsectoid(ModelWingsInsectoid.createBodyLayer().bakeRoot());
        System.out.println("WING_MODELS_OK");
        var lookup = net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup).forEach(pending -> pending.apply());
        var ops = RegistryOps.create(JsonOps.INSTANCE, lookup);
        try (var files = Files.list(Path.of(System.getProperty("wings.recipeDir")))) {
            int count = 0;
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var json = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                var recipe = BrewingRecipe.MAP_CODEC.codec().parse(ops, json).getOrThrow();
                var ingredientId = Identifier.parse(json.getAsJsonObject("reagent").get("item").getAsString());
                var reagent = new ItemStack(BuiltInRegistries.ITEM.getValue(ingredientId));
                for (var potion : java.util.List.of(Potions.SLOW_FALLING, Potions.LONG_SLOW_FALLING)) {
                    var input = new BrewingInput(PotionContents.createItemStack(Items.POTION, potion), reagent);
                    if (!recipe.matches(input)) throw new AssertionError("Recipe rejected " + path + " / " + potion);
                    var expected = Identifier.parse(json.getAsJsonObject("output").get("id").getAsString());
                    if (!BuiltInRegistries.ITEM.getKey(recipe.assemble(input).getItem()).equals(expected)) {
                        throw new AssertionError("Wrong result: " + path);
                    }
                }
                if (recipe.matches(new BrewingInput(PotionContents.createItemStack(Items.POTION, Potions.WATER), reagent))
                        || recipe.matches(new BrewingInput(PotionContents.createItemStack(Items.SPLASH_POTION, Potions.SLOW_FALLING), reagent))
                        || recipe.matches(new BrewingInput(PotionContents.createItemStack(Items.POTION, Potions.SLOW_FALLING), new ItemStack(Items.DIRT)))) {
                    throw new AssertionError("Recipe accepted wrong input: " + path);
                }
                count++;
            }
            if (count != 10) throw new AssertionError("Expected ten recipes, got " + count);
            System.out.println("BREWING_RECIPES_OK 10 recipes, 20 valid combinations, 30 rejected combinations");
        }
    }

    private static void verifyFlightPackets() {
        new Network().register();
        FlightDefault flight = new FlightDefault();
        flight.setWing(WingsMod.MONARCH_BUTTERFLY_WINGS);
        flight.setIsFlying(true);
        flight.setTimeFlying(12);
        flight.setAnimationState(FlightAnimationState.GLIDE);
        var sync = new MessageSyncFlight(Integer.MAX_VALUE, flight);
        var packet = roundTrip(ClientboundCustomPayloadPacket.GAMEPLAY_STREAM_CODEC,
                new ClientboundCustomPayloadPacket(sync), 18);
        if (!(packet.payload() instanceof MessageSyncFlight decoded) || decoded.playerId() != sync.playerId()
                || decoded.flight().getWing() != flight.getWing() || !decoded.flight().isFlying()
                || decoded.flight().getTimeFlying() != 12 || decoded.flight().getAnimationState() != FlightAnimationState.GLIDE) {
            throw new AssertionError("Flight sync changed during encoding and decoding");
        }
        var control = new MessageControlFlying(true);
        var request = roundTrip(ServerboundCustomPayloadPacket.STREAM_CODEC, new ServerboundCustomPayloadPacket(control), 12);
        if (!control.equals(request.payload())) {
            throw new AssertionError("Flight control changed during encoding and decoding");
        }
        System.out.println("FLIGHT_PACKETS_OK sync=18 bytes, control=12 bytes (including frame headers)");
    }

    private static <T> T roundTrip(StreamCodec<? super RegistryFriendlyByteBuf, T> codec, T packet, int frameBytes) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            codec.encode(buf, packet);
            // PLAY 的自定义包 ID 占一字节，启用压缩但未达到阈值时另写一字节 0。
            int packetBytes = 2 + buf.readableBytes();
            int actual = VarInt.getByteSize(packetBytes) + packetBytes;
            if (actual != frameBytes) {
                throw new AssertionError("Expected " + frameBytes + " frame bytes, got " + actual);
            }
            T decoded = codec.decode(buf);
            if (buf.isReadable()) {
                throw new AssertionError("Flight packet has unread bytes");
            }
            return decoded;
        } finally {
            buf.release();
        }
    }
}
