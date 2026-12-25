package io.github.lilfroggy.bingohelper.command.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.command.ClientCommand;
import io.github.lilfroggy.bingohelper.guide.editor.GuideEditorScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;

public final class BhEditCommand implements ClientCommand {
    @Override
    public void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal("bhedit").executes(this::execute));
    }

    @Override
    public String getName() {
        return "bhedit";
    }

    @Override
    public String getDescription() {
        return "Opens the in-game guide editor";
    }

    private int execute(CommandContext<FabricClientCommandSource> context) {
        Client.MINECRAFT.schedule(() -> Client.MINECRAFT.setScreenAndShow(new GuideEditorScreen()));
        return 1;
    }
}
