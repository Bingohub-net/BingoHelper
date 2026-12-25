package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideLeaveConfirmScreen extends Screen {
    private final GuideEditorScreen parent;

    GuideLeaveConfirmScreen(GuideEditorScreen parent) {
        super(Component.literal("Leave guide editor?"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Keep Editing"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 - 106, height / 2 + 14, 102, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Discard and Return to Menu"), button ->
            Client.MINECRAFT.setScreenAndShow(new GuideEditorScreen()))
            .bounds(width / 2 + 2, height / 2 + 14, 184, 22).build());
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Leave the editor?", width / 2, height / 2 - 30, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "Unsaved draft edits will be discarded. Your active guide is not affected.",
            width / 2, height / 2 - 10, 0xFFFFCC55);
    }
}
