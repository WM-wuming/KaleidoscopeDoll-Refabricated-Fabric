package com.kaleidoscopedoll.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.CompletableFuture;

record TestCommands(Commands commands) {
    int execute(String command, CommandSourceStack source) throws CommandSyntaxException {
        return commands.parseBox().parse(command, ParseContext.of(source)).unpack()
                .executeAll(source, (context, success, result) -> {});
    }

    CompletableFuture<Suggestions> suggestions(String partial, ServerPlayer player) {
        return commands.suggestionBox().parse(partial, new ServerPlayerSuggestionContext(player)).computeSuggestions();
    }
}
