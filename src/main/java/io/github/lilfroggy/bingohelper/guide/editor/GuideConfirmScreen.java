package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideConfirmScreen extends Screen {
    private final Screen parent;
    private final Runnable onConfirm;

    GuideConfirmScreen(Screen parent, Runnable onConfirm) {
        super(Component.literal("Apply this guide?"));
        this.parent = parent;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Apply and replace active guide"), button -> onConfirm.run())
            .bounds(width / 2 - 130, height / 2 + 16, 260, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 - 48, height / 2 + 44, 96, 20).build());
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Apply this draft?", width / 2, height / 2 - 35, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "This replaces the active guide and resets its progress and navigation.", width / 2,
            height / 2 - 16, 0xFFFFCC55);
        graphics.drawCenteredString(font, "Saving a draft does not affect the active guide.", width / 2, height / 2, 0xFFBBBBBB);
    }
}
