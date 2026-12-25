package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideDraftListScreen extends Screen {
    private final GuideEditorScreen parent;
    private List<Path> drafts = List.of();
    private String status = "";
    private int offset;
    private Path selected;
    private boolean confirmDelete;

    GuideDraftListScreen(GuideEditorScreen parent) {
        super(Component.literal("Open a saved guide"));
        this.parent = parent;
        refresh();
    }

    private void refresh() {
        try {
            drafts = GuideDraftStore.list();
        } catch (IOException exception) {
            status = "Could not read the draft folder.";
        }
    }

    @Override
    protected void init() {
        int visible = Math.max(1, (height - 110) / 28);
        for (int i = 0; i < visible && i + offset < drafts.size(); i++) {
            Path file = drafts.get(i + offset);
            int y = 62 + i * 28;
            addRenderableWidget(Button.builder(Component.literal(file.getFileName().toString()), button -> {
                selected = file;
                confirmDelete = false;
                clearWidgets();
                init();
            })
                .bounds(width / 2 - 150, y, 300, 22).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Open"), button -> open())
            .bounds(width / 2 - 154, height - 58, 72, 20).build());
        addRenderableWidget(Button.builder(Component.literal(confirmDelete ? "Confirm Delete" : "Delete"), button -> delete())
            .bounds(width / 2 - 78, height - 58, 104, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Back"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 - 48, height - 32, 96, 20).build());
    }

    private void open() {
        if (selected == null) {
            status = "Select a draft first.";
            return;
        }
        try {
            GuideDraft draft = GuideDraftStore.load(selected);
            Client.MINECRAFT.setScreenAndShow(new GuideEditorScreen(draft, selected.getFileName().toString()));
        } catch (IOException | RuntimeException exception) {
            status = "This saved draft could not be opened.";
            refresh();
            clearWidgets();
            init();
        }
    }

    private void delete() {
        if (selected == null) {
            status = "Select a draft first.";
            return;
        }

        if (!confirmDelete) {
            confirmDelete = true;
            status = "Press Confirm Delete to permanently remove " + selected.getFileName() + ".";
            clearWidgets();
            init();
            return;
        }
        try {
            GuideDraftStore.delete(selected.getFileName().toString());
            String deletedFile = selected.getFileName().toString();
            selected = null;
            confirmDelete = false;
            status = "Draft deleted.";
            try {
                GuideProjectStore.delete(deletedFile);
            } catch (IOException exception) {
                status = "Draft deleted, but its project metadata could not be removed: " + exception.getMessage();
            }
            refresh();
            clearWidgets();
            init();
        } catch (IOException | IllegalArgumentException exception) {
            status = "Could not delete the selected draft.";
        }
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 110) / 28);
        offset = Math.max(0, Math.min(offset - (int) Math.signum(scrollY), Math.max(0, drafts.size() - visible)));
        clearWidgets();
        init();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Saved drafts", width / 2, 28, 0xFFFFFFFF);
        if (drafts.isEmpty()) graphics.centeredText(font, "No local drafts yet.", width / 2, 68, 0xFFBBBBBB);
        for (int i = 0; i < visibleRows() && i + offset < drafts.size(); i++) {
            Path file = drafts.get(i + offset);
            if (file.equals(selected)) {
                int y = 62 + i * 28;
                graphics.fill(width / 2 - 152, y, width / 2 + 152, y + 24, 0x60496C9D);
            }
        }
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 76, 0xFFFF7777);
    }

    private int visibleRows() {
        return Math.max(1, (height - 110) / 28);
    }
}
