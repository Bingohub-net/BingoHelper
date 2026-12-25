package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideGuiCaptureResultScreen extends Screen {
    private final GuideEditorScreen editor;
    private final GuideGuiCapture capture;

    GuideGuiCaptureResultScreen(GuideEditorScreen editor, GuideGuiCapture capture) {
        super(Component.literal("Captured menu data"));
        this.editor = editor;
        this.capture = capture;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int y = height / 2 + 20;
        if (!capture.title().isBlank()) {
            addRenderableWidget(Button.builder(Component.literal("Create GUI Open step"), button -> create("guiOpen"))
                .bounds(center - 150, y, 300, 22).build());
        }
        if (capture.slotIndex() != null) {
            y += capture.title().isBlank() ? 0 : 28;
            addRenderableWidget(Button.builder(Component.literal("Create GUI Item step"), button -> create("guiItem"))
                .bounds(center - 150, y, 146, 22).build());
            addRenderableWidget(Button.builder(Component.literal("Create GUI Click step"), button -> create("clickSlot"))
                .bounds(center + 4, y, 146, 22).build());
        }
        int bottomY = y + (capture.slotIndex() == null ? (capture.title().isBlank() ? 0 : 28) : 28);
        addRenderableWidget(Button.builder(Component.literal("Capture another slot"), button -> editor.continueGuiRecording())
            .bounds(center - 150, bottomY, 146, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Back to Editor"), button -> Client.MINECRAFT.setScreenAndShow(editor))
            .bounds(center + 4, bottomY, 146, 22).build());
    }

    private void create(String type) {
        editor.addCapturedGuiStep(type, capture);
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(editor);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Captured GUI data", width / 2, height / 2 - 112, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "Menu title: " + (capture.title().isBlank() ? "(not captured)" : capture.title()),
            width / 2, height / 2 - 86, 0xFFE0E0E0);
        if (capture.slotIndex() == null) {
            graphics.drawCenteredString(font, capture.title().isBlank()
                    ? "No menu was detected. Reopen a container and arm recording again."
                    : "No slot was under the cursor. The title can create a GUI Open step.",
                width / 2, height / 2 - 64, 0xFFFFCC55);
        } else {
            graphics.drawCenteredString(font, "Container slot index: " + capture.slotIndex() +
                (capture.playerInventory() ? " (player inventory)" : " (menu inventory)"), width / 2, height / 2 - 64, 0xFFE0E0E0);
            graphics.drawCenteredString(font, "SkyBlock ID: " + (capture.skyblockId().isBlank() ? "(not present)" : capture.skyblockId()),
                width / 2, height / 2 - 44, 0xFFBBBBBB);
            graphics.drawCenteredString(font, "Item: " + (capture.itemName().isBlank() ? "(empty)" : capture.itemName()),
                width / 2, height / 2 - 24, 0xFFBBBBBB);
            graphics.drawCenteredString(font, "Matching text conditions: " + (capture.lore().size() + (capture.itemName().isBlank() ? 0 : 1)),
                width / 2, height / 2 - 4, 0xFFBBBBBB);
        }
    }
}
