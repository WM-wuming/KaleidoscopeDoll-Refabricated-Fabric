package com.kaleidoscopedoll.command;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.command.subcommand.PackCommand;
import com.kaleidoscopedoll.command.subcommand.ReloadCommand;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class RootCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(KaleidoscopeDoll.MOD_ID);
        root.then(ReloadCommand.get().requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)));
        root.then(PackCommand.get());
        dispatcher.register(root);
    }
}
