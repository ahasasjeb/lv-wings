package cc.lvjia.wings.server.command;

import cc.lvjia.wings.WingsMod;
import cc.lvjia.wings.server.apparatus.FlightApparatus;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

public final class WingsArgument implements SerializableArgument.ContextFree<FlightApparatus> {
    private static final WingsArgument INSTANCE = new WingsArgument();
    public static final SerializableArgument.Type<WingsArgument> TYPE = SerializableArgument.singletonType(INSTANCE);

    public static final DynamicCommandExceptionType ERROR_UNKNOWN_WING = new DynamicCommandExceptionType(e -> Component.translatable("wings.wingsNotFound", e));
    private static final Collection<String> EXAMPLES = Arrays.asList("wings:angel_wings", "wings:dragon_wings");

    private WingsArgument() {
    }

    public static ArgumentType<FlightApparatus> wings() {
        return INSTANCE.toBrigadier();
    }

    @Override
    public SerializableArgument.Type<WingsArgument> type() {
        return TYPE;
    }

    public static FlightApparatus getWings(CommandContext<CommandSourceStack> ctx, String value) {
        return ctx.getArgument(value, FlightApparatus.class);
    }

    @Override
    public FlightApparatus parse(StringReader reader) throws CommandSyntaxException {
        Identifier key = Identifier.read(reader);
        return WingsMod.WINGS.getOptional(key).orElseThrow(() -> ERROR_UNKNOWN_WING.create(key));
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> ctx,
                                                         SuggestionsBuilder builder) {
        return SuggestionContext.suggestResource(WingsMod.WINGS.keySet(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }
}
