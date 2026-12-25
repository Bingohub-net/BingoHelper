package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideStepTypeScreen extends Screen {
    private final Screen parent;
    private final Consumer<GuideStepType> onSelect;
    private int rowOffset;

    GuideStepTypeScreen(GuideEditorScreen editor) {
        this(editor, type -> editor.addStep(type));
    }

    GuideStepTypeScreen(Screen parent, Consumer<GuideStepType> onSelect) {
        super(Component.literal("Choose a guide step"));
        this.parent = parent;
        this.onSelect = onSelect;
    }

    private GuideStepTypeScreen(GuideEditorScreen editor, Consumer<GuideStepType> onSelect) {
        super(Component.literal("Choose a guide step"));
        this.parent = editor;
        this.onSelect = onSelect;
    }

    @Override
    protected void init() {
        int columns = columns();
        int buttonWidth = Math.min(176, (width - 32) / columns);
        int xStart = (width - (buttonWidth * columns + (columns - 1) * 8)) / 2;
        int yStart = 60;
        int endRow = Math.min(totalRows(), rowOffset + visibleRows());
        for (int row = rowOffset; row < endRow; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                if (index >= GuideStepType.values().length) break;
                GuideStepType type = GuideStepType.values()[index];
                int x = xStart + column * (buttonWidth + 8);
                int y = yStart + (row - rowOffset) * 46;
                addRenderableWidget(Button.builder(Component.literal(type.label), button -> onSelect.accept(type))
                    .bounds(x, y, buttonWidth, 22).build());
            }
        }

        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 - 48, height - 34, 96, 20).build());
    }

    private int columns() {
        return Math.max(1, Math.min(4, width / 190));
    }

    private int totalRows() {
        return (GuideStepType.values().length + columns() - 1) / columns();
    }

    private int visibleRows() {
        return Math.max(1, (height - 122) / 46);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int next = Math.max(0, Math.min(totalRows() - visibleRows(),
            rowOffset - (int) Math.signum(scrollY)));
        if (next != rowOffset) {
            rowOffset = next;
            clearWidgets();
            init();
        }
        return true;
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Choose what the player needs to do", width / 2, 30, 0xFFFFFFFF);
        int columns = columns();
        int buttonWidth = Math.min(176, (width - 32) / columns);
        int xStart = (width - (buttonWidth * columns + (columns - 1) * 8)) / 2;
        int yStart = 60;
        int endRow = Math.min(totalRows(), rowOffset + visibleRows());
        for (int row = rowOffset; row < endRow; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                if (index >= GuideStepType.values().length) break;
                GuideStepType type = GuideStepType.values()[index];
                graphics.drawCenteredString(font, type.description,
                    xStart + column * (buttonWidth + 8) + buttonWidth / 2,
                    yStart + (row - rowOffset) * 46 + 26, 0xFFBBBBBB);
            }
        }
        if (totalRows() > visibleRows()) {
            graphics.drawCenteredString(font, "Scroll to browse step types",
                width / 2, height - 54, 0xFFBBBBBB);
        }
    }
}
