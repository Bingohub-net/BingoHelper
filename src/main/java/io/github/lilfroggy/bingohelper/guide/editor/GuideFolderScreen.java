package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;

/** Organizes stable guide-step identities into an editor-only nested folder tree. */
final class GuideFolderScreen extends Screen {
    private final Screen returnScreen;
    private final GuideEditorScreen editor;
    private final JsonObject project;
    private List<GuideProjectStore.Row> rows = List.of();
    private int offset;
    private String selectedFolder = "root";
    private String selectedNode = "root";
    private String selectedNodeType = "folder";
    private String status = "";
    private GuideProjectStore.Row dragSource;
    private boolean dragging;
    private double dragStartX;
    private double dragStartY;
    private double dragX;
    private double dragY;
    GuideFolderScreen(Screen returnScreen, GuideEditorScreen editor, JsonObject project) {
        super(Component.literal("Guide Folders"));
        this.returnScreen = returnScreen;
        this.editor = editor;
        this.project = project;
        GuideProjectStore.reconcile(project, editor.draft());
    }

    @Override
    protected void init() {
        rows = GuideProjectStore.rows(project);
        int listWidth = Math.max(180, Math.min(360, width - 24));
        int visible = Math.max(1, (height - 160) / 25);
        offset = Math.min(offset, Math.max(0, rows.size() - visible));
        for (int row = 0; row < visible && row + offset < rows.size(); row++) {
            GuideProjectStore.Row item = rows.get(row + offset);
            int y = 52 + row * 25;
            String label;
            if (item.type().equals("folder")) {
                label = (item.expanded() ? "[-] " : "[+] ") + item.name();
            } else {
                int stepIndex = editor.indexOfStepId(item.id());
                JsonObject step = editor.stepById(item.id());
                String type = step != null && step.has("type") ? step.get("type").getAsString() : "unknown";
                String instruction = step != null && step.has("instruction") ? step.get("instruction").getAsString() : "";
                label = (stepIndex + 1) + ". " + type + " — " + instruction.replace('\n', ' ');
            }
            int depthX = Math.min(item.depth() * 10, Math.max(0, listWidth - 130));
            int rowX = 12 + depthX;
            int rowWidth = Math.max(72, listWidth - depthX - 26);
            addRenderableWidget(Button.builder(Component.literal(shorten(label, Math.max(14, rowWidth / 6))),
                button -> selectNode(item)).bounds(rowX, y, rowWidth, 21).build());
            if (item.type().equals("folder")) {
                addRenderableWidget(Button.builder(Component.literal(">"), button -> chooseTarget(item.id()))
                    .bounds(12 + listWidth - 24, y, 22, 21).build());
            }
        }

        int actionsY = height - 83;
        addButton("New Folder", 8, actionsY, 84, this::newFolder);
        addButton("Rename", 96, actionsY, 60, this::renameFolder);
        addButton("Delete", 160, actionsY, 58, this::deleteFolder);
        addButton("Duplicate", 222, actionsY, 72, this::duplicateFolder);
        if (width >= 470) {
            addButton("Up", 298, actionsY, 42, () -> reorder(-1));
            addButton("Down", 344, actionsY, 50, () -> reorder(1));
        }
        int moveY = height - 57;
        addButton("Move Selected Steps Here", 8, moveY, Math.min(132, width - 16), this::moveStepsHere);
        addButton("Move Folder Here", 144, moveY, Math.min(122, width - 152), this::moveFolderHere);
        if (width >= 430) addButton("Save Folder to Library", 272, moveY, 150, this::saveToLibrary);
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> close())
            .bounds(width - 80, height - 31, 72, 20).build());
    }

    private void selectNode(GuideProjectStore.Row row) {
        selectedNode = row.id();
        selectedNodeType = row.type();
        if (row.type().equals("folder")) {
            checkpoint();
            GuideProjectStore.toggleFolder(project, row.id());
        } else {
            editor.selectStepId(row.id());
        }
        rebuild();
    }

    private void chooseTarget(String folderId) {
        selectedFolder = folderId;
        rebuild();
    }

    private void newFolder() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            try {
                checkpoint();
                GuideProjectStore.createFolder(project, selectedFolder, name.trim());
                changed("Folder created.");
            } catch (RuntimeException exception) {
                discardCheckpoint();
                status = exception.getMessage();
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Create Folder"));
    }

    private void renameFolder() {
        if (!selectedNodeType.equals("folder") || selectedNode.equals("root")) {
            status = "Select a nested folder to rename.";
            rebuild();
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            try {
                checkpoint();
                GuideProjectStore.renameFolder(project, selectedNode, name.trim());
                changed("Folder renamed.");
            } catch (RuntimeException exception) {
                discardCheckpoint();
                status = exception.getMessage();
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Rename Folder"));
    }

    private void deleteFolder() {
        if (!selectedNodeType.equals("folder") || selectedNode.equals("root")) {
            status = "Select a nested folder to remove.";
            rebuild();
            return;
        }
        try {
            checkpoint();
            GuideProjectStore.deleteFolder(project, selectedNode);
            selectedNode = selectedFolder = "root";
            selectedNodeType = "folder";
            changed("Folder removed; its contents were moved to its parent.");
        } catch (RuntimeException exception) {
            discardCheckpoint();
            status = exception.getMessage();
            rebuild();
        }
    }

    private void duplicateFolder() {
        if (!selectedNodeType.equals("folder") || selectedNode.equals("root")) {
            status = "Select a nested folder to duplicate.";
            rebuild();
            return;
        }
        try {
            checkpoint();
            GuideProjectStore.duplicateFolder(project, selectedNode, editor.draft());
            changed("Folder duplicated with independent copies of its steps.");
        } catch (RuntimeException exception) {
            discardCheckpoint();
            status = exception.getMessage();
            rebuild();
        }
    }

    private void moveStepsHere() {
        try {
            checkpoint();
            GuideProjectStore.moveSteps(project, editor.selectedStepIds(), selectedFolder);
            changed("Selected steps moved into " + folderName(selectedFolder) + ".");
        } catch (RuntimeException exception) {
            discardCheckpoint();
            status = exception.getMessage();
            rebuild();
        }
    }

    private void moveFolderHere() {
        if (!selectedNodeType.equals("folder") || selectedNode.equals("root")) {
            status = "Select a nested folder to move.";
            rebuild();
            return;
        }
        try {
            checkpoint();
            GuideProjectStore.moveFolder(project, selectedNode, selectedFolder);
            changed("Folder moved into " + folderName(selectedFolder) + ".");
        } catch (RuntimeException exception) {
            discardCheckpoint();
            status = exception.getMessage();
            rebuild();
        }
    }

    private void saveToLibrary() {
        String folderId = selectedNodeType.equals("folder") ? selectedNode : selectedFolder;
        try {
            JsonObject template = GuideProjectStore.templateForFolder(project, folderId, editor.draft());
            GuideLibraryScreen library = new GuideLibraryScreen(this, editor);
            Client.MINECRAFT.setScreenAndShow(library);
            library.saveFolder(template);
        } catch (RuntimeException exception) {
            status = exception.getMessage();
            rebuild();
        }
    }

    private void reorder(int direction) {
        if (selectedNode.equals("root")) return;
        if (selectedNodeType.equals("step")) {
            int index = editor.indexOfStepId(selectedNode);
            if (index < 0 || index + direction < 0 || index + direction >= editor.draft().steps().size()) return;
        }
        checkpoint();
        if (selectedNodeType.equals("step")) {
            int index = editor.indexOfStepId(selectedNode);
            editor.draft().moveStep(index, index + direction);
        }
        GuideProjectStore.reorderNode(project, selectedNode, direction);
        changed("Folder order updated.");
    }

    private void checkpoint() {
        editor.draft().checkpoint();
    }

    private void discardCheckpoint() {
        editor.draft().discardLastCheckpointIfUnchanged();
    }

    private void undo() {
        if (!editor.draft().undo()) {
            status = "Nothing to undo in the folder editor.";
            rebuild();
            return;
        }
        selectedNode = selectedFolder = "root";
        selectedNodeType = "folder";
        changed("Undid the last folder or step organization change.");
    }

    private void redo() {
        if (!editor.draft().redo()) {
            status = "Nothing to redo in the folder editor.";
            rebuild();
            return;
        }
        selectedNode = selectedFolder = "root";
        selectedNodeType = "folder";
        changed("Redid the folder or step organization change.");
    }

    private void setSelectedFolderExpanded(boolean expanded) {
        if (!selectedNodeType.equals("folder")) return;
        for (GuideProjectStore.Row row : rows) {
            if (row.id().equals(selectedNode) && row.expanded() != expanded) {
                checkpoint();
                GuideProjectStore.toggleFolder(project, selectedNode);
                changed(expanded ? "Folder expanded." : "Folder collapsed.");
                return;
            }
        }
    }

    private GuideProjectStore.Row rowAt(double x, double y) {
        int listWidth = Math.max(180, Math.min(360, width - 24));
        if (x < 12 || x >= 12 + listWidth || y < 52) return null;
        int index = (int) ((y - 52) / 25) + offset;
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    private void dropOn(GuideProjectStore.Row target, double y) {
        if (dragSource == null || target == null || dragSource.id().equals("root") ||
            dragSource.id().equals(target.id())) return;
        try {
            if (dragSource.type().equals("step") && target.type().equals("folder")) {
                checkpoint();
                GuideProjectStore.moveSteps(project, List.of(dragSource.id()), target.id());
                selectedNode = dragSource.id();
                selectedNodeType = "step";
                editor.selectStepId(dragSource.id());
                changed("Step moved into " + target.name() + ".");
                return;
            }
            int targetRowY = 52 + (rows.indexOf(target) - offset) * 25;
            double relativeY = y - targetRowY;
            if (dragSource.type().equals("folder") && target.type().equals("folder") &&
                relativeY >= 8 && relativeY <= 17) {
                checkpoint();
                GuideProjectStore.moveFolder(project, dragSource.id(), target.id());
                selectedNode = dragSource.id();
                selectedNodeType = "folder";
                changed("Folder moved into " + target.name() + ".");
                return;
            }

            boolean before = relativeY < 12.5;
            checkpoint();
            if (dragSource.type().equals("step") && target.type().equals("step")) {
                int sourceIndex = editor.indexOfStepId(dragSource.id());
                int targetIndex = editor.indexOfStepId(target.id());
                if (sourceIndex >= 0 && targetIndex >= 0 && sourceIndex != targetIndex) {
                    int destination = before
                        ? targetIndex - (sourceIndex < targetIndex ? 1 : 0)
                        : targetIndex + (sourceIndex < targetIndex ? 0 : 1);
                    editor.draft().moveStep(sourceIndex, destination);
                }
            }
            GuideProjectStore.moveNodeRelative(project, dragSource.id(), target.id(), before);
            selectedNode = dragSource.id();
            selectedNodeType = dragSource.type();
            if (dragSource.type().equals("step")) editor.selectStepId(dragSource.id());
            changed("Guide structure reordered.");
        } catch (RuntimeException exception) {
            discardCheckpoint();
            status = exception.getMessage() == null ? "Could not move the selected item." : exception.getMessage();
            rebuild();
        }
    }

    private String folderName(String id) {
        for (GuideProjectStore.Row row : rows) {
            if (row.type().equals("folder") && row.id().equals(id)) return row.name();
        }
        return "the selected folder";
    }

    private void changed(String message) {
        editor.projectChanged();
        status = message;
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    private void close() {
        editor.projectChanged();
        editor.refreshAfterFolderEdit();
        Client.MINECRAFT.setScreenAndShow(returnScreen);
    }

    private void addButton(String label, int x, int y, int buttonWidth, Runnable action) {
        if (buttonWidth < 40 || x + buttonWidth > width - 8) return;
        addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
            .bounds(x, y, buttonWidth, 20).build());
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private static String shorten(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, Math.max(0, limit - 1)) + "…";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 160) / 25);
        offset = Math.max(0, Math.min(Math.max(0, rows.size() - visible),
            offset - (int) Math.signum(scrollY)));
        rebuild();
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            dragSource = rowAt(event.x(), event.y());
            dragStartX = dragX = event.x();
            dragStartY = dragY = event.y();
            dragging = false;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && dragSource != null) {
            dragX += dx;
            dragY += dy;
            if (Math.hypot(dragX - dragStartX, dragY - dragStartY) > 4) dragging = true;
            if (dragging) return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && dragging) {
            GuideProjectStore.Row target = rowAt(event.x(), event.y());
            dropOn(target, event.y());
            dragSource = null;
            dragging = false;
            clearWidgets();
            init();
            return true;
        }
        dragSource = null;
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Client.MINECRAFT.hasControlDown() && event.key() == InputConstants.KEY_Z) {
            if (Client.MINECRAFT.hasShiftDown()) redo();
            else undo();
            return true;
        }
        if (Client.MINECRAFT.hasControlDown() && event.key() == InputConstants.KEY_Y) {
            redo();
            return true;
        }
        if (Client.MINECRAFT.hasControlDown() && Client.MINECRAFT.hasShiftDown() &&
            event.key() == InputConstants.KEY_N) {
            newFolder();
            return true;
        }
        if (Client.MINECRAFT.hasControlDown() && event.key() == InputConstants.KEY_D) {
            duplicateFolder();
            return true;
        }
        if (event.key() == InputConstants.KEY_DELETE) {
            deleteFolder();
            return true;
        }
        if (event.key() == InputConstants.KEY_LEFT) {
            setSelectedFolderExpanded(false);
            return true;
        }
        if (event.key() == InputConstants.KEY_RIGHT) {
            setSelectedFolderExpanded(true);
            return true;
        }
        if (Client.MINECRAFT.hasAltDown() && event.key() == InputConstants.KEY_UP) {
            reorder(-1);
            return true;
        }
        if (Client.MINECRAFT.hasAltDown() && event.key() == InputConstants.KEY_DOWN) {
            reorder(1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        close();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Nested folders are saved in a separate versioned editor project.",
            width / 2, 20, 0xFFFFFFFF);
        graphics.text(font, "Use > for a destination; Ctrl+Shift+N new; arrows expand; Alt+Up/Down reorder.",
            12, 34, 0xFFAAAAAA);
        graphics.text(font, "Ctrl+Z/Y undo/redo; Ctrl+D duplicates; Delete removes; drag rows to move/reorder.",
            12, 45, 0xFFAAAAAA);
        graphics.text(font, "Destination: " + folderName(selectedFolder), width - 190, 34, 0xFFFFCC55);
        for (int row = 0; row < rows.size() && row < Math.max(1, (height - 160) / 25); row++) {
            GuideProjectStore.Row item = rows.get(row + offset);
            if (item.id().equals(selectedNode)) {
                int y = 51 + row * 25;
                graphics.fill(10, y, Math.min(width - 10, 14 + Math.max(180, Math.min(360, width - 24))),
                    y + 22, 0x403F6EA5);
            }
            if (dragging && dragSource != null) {
                graphics.text(font, "Moving " + dragSource.type() + ": " + dragSource.name(),
                    (int) dragX + 8, (int) dragY + 8, 0xFFFFFF55);
            }
        }
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 108, 0xFFFFCC55);
    }
}
