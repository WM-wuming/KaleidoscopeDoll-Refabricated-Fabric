package com.kaleidoscopedoll.command.subcommand;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.data.custom.ServerCustomDollLoader;
import com.kaleidoscopedoll.data.custom.ServerCustomDollLoader.PackStatus;
import com.kaleidoscopedoll.event.EnterServerEvent;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public final class PackCommand {
    private static final String ID = "pack";
    private static final String MESSAGE = "message.kaleidoscope_doll.packs.";

    private PackCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> get() {
        return Commands.literal("packs")
                .then(Commands.literal("list").executes(PackCommand::list))
                .then(Commands.literal("info").then(packArgument().executes(PackCommand::info)))
                .then(Commands.literal("enable").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(packArgument().executes(context -> change(context, true))))
                .then(Commands.literal("disable").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(packArgument().executes(context -> change(context, false))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> packArgument() {
        return Commands.argument(ID, StringArgumentType.greedyString())
                .suggests((context, builder) -> suggestPacks(builder));
    }

    private static CompletableFuture<Suggestions> suggestPacks(SuggestionsBuilder builder) {
        String prefix = builder.getRemainingLowerCase();
        ServerCustomDollLoader.getPacks().keySet().stream()
                .filter(id -> id.toLowerCase(Locale.ROOT).startsWith(prefix))
                .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        var packs = ServerCustomDollLoader.getPacks();
        if (packs.isEmpty()) {
            source.sendSuccess(() -> text("empty"), false);
            return 0;
        }
        source.sendSuccess(() -> text("list", packs.size()), false);
        packs.forEach((id, pack) -> source.sendSuccess(() -> entry(id, pack), false));
        return packs.size();
    }

    private static int info(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        String id = StringArgumentType.getString(context, ID);
        var pack = ServerCustomDollLoader.getPacks().get(id);
        if (pack == null) return notFound(source, id);
        source.sendSuccess(() -> entry(id, pack), false);
        source.sendSuccess(() -> text("description", pack.metadata().description()), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int change(CommandContext<CommandSourceStack> context, boolean enabled) {
        var source = context.getSource();
        String id = StringArgumentType.getString(context, ID);
        var pack = ServerCustomDollLoader.getPacks().get(id);
        if (pack == null) return notFound(source, id);
        if (pack.enabled() == enabled) {
            source.sendSuccess(() -> text("unchanged", id, state(enabled)), false);
            return Command.SINGLE_SUCCESS;
        }
        try {
            if (!ServerCustomDollLoader.setPackEnabled(id, enabled)) {
                source.sendFailure(text("unavailable", id));
                return 0;
            }
            EnterServerEvent.syncAll(source.getServer());
            source.sendSuccess(() -> text("changed", id, state(enabled)), true);
            return Command.SINGLE_SUCCESS;
        } catch (IOException e) {
            KaleidoscopeDoll.LOGGER.error("Failed to change state for custom doll pack {}", id, e);
            source.sendFailure(text("failed", id));
            return 0;
        }
    }

    private static int notFound(CommandSourceStack source, String id) {
        source.sendFailure(text("not_found", id));
        return 0;
    }

    private static Component entry(String id, PackStatus pack) {
        return text("entry", pack.metadata().name(), id, state(pack.enabled()));
    }

    private static Component state(boolean enabled) {
        return text(enabled ? "enabled" : "disabled");
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(MESSAGE + key, args);
    }
}
