package io.github.lilfroggy.bingohelper.util;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;

import io.github.lilfroggy.bingohelper.BingoHelper;
import io.github.lilfroggy.bingohelper.config.Config;
import io.github.lilfroggy.bingohelper.events.Events;
import io.github.lilfroggy.bingohelper.guide.ActiveSteps;
import io.github.lilfroggy.bingohelper.guide.editor.GuideCaptureController;

public class KeyBindings {
    public static final KeyMapping.Category BINGO_HELPER_CATEGORY = KeyMapping.Category.register(BingoHelper.id("main"));
    
    static {
        Events.CLIENT_TICK_END.register(KeyBindings::onClientTickEnd);
    }
    
    public static KeyMapping BINGO_GUIDE_ACTION;
    public static KeyMapping EDITOR_CAPTURE;
    
    public static void init() {
        BINGO_GUIDE_ACTION = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.bingohelper.bingo_guide_action",
            InputConstants.KEY_F,
            BINGO_HELPER_CATEGORY
        ));
        EDITOR_CAPTURE = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.bingohelper.editor_capture",
            InputConstants.KEY_V,
            BINGO_HELPER_CATEGORY
        ));
    }
    
    public static void onClientTickEnd(int tick) {
        if (EDITOR_CAPTURE != null) GuideCaptureController.onTick(EDITOR_CAPTURE);
        if (!Skyblock.inBingo()) return;
        if (!Config.guide) return;
        if (ActiveSteps.isEmpty()) return;

        String command = ActiveSteps.getCommand();
        if (command == null) return;
        
        if (command.isEmpty() || !command.startsWith("/")) return;
        String keybindName = BINGO_GUIDE_ACTION.getTranslatedKeyMessage().getString();
        ChatLib.showTitle("", "§b" + command + " §7(§ePress " + keybindName + "§7)", 0, 2, 0);

        if (BINGO_GUIDE_ACTION.consumeClick()) {
            ChatLib.command(command);
        }
    }
} 