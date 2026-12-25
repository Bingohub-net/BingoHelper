package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideNameScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> onSave;
    private final String title;
    private EditBox nameField;
    private String error = "";

    GuideNameScreen(Screen parent, Consumer<String> onSave) {
        this(parent, onSave, "Create New Guide");
    }

    GuideNameScreen(Screen parent, Consumer<String> onSave, String title) {
        super(Component.literal(title));
        this.parent = parent;
        this.onSave = onSave;
        this.title = title;
    }

    @Override
    protected void init() {
        int fieldWidth = Math.min(320, width - 40);
        nameField = new EditBox(font, width / 2 - fieldWidth / 2, height / 2 - 8, fieldWidth, 20, Component.literal("Guide name"));
        nameField.setMaxLength(80);
        addRenderableWidget(nameField);
        setInitialFocus(nameField);
        addRenderableWidget(Button.builder(Component.literal("Continue"), button -> submit())
            .bounds(width / 2 - 104, height / 2 + 28, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 + 4, height / 2 + 28, 100, 20).build());
    }

    private void submit() {
        String value = nameField.getValue().trim();
        if (value.isBlank()) {
            error = "Enter a guide name.";
            return;
        }

        onSave.accept(value);
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 45, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "Give this draft a name. It will not replace your active guide.", width / 2,
            height / 2 - 26, 0xFFBBBBBB);
        if (!error.isBlank()) graphics.drawCenteredString(font, error, width / 2, height / 2 + 54, 0xFFFF7777);
    }
}
