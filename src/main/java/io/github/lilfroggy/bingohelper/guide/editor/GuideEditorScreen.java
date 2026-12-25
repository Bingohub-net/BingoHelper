package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.guide.GuideImporter;
import io.github.lilfroggy.bingohelper.guide.GuideSaver;
import io.github.lilfroggy.bingohelper.util.ClipboardUtils;
import io.github.lilfroggy.bingohelper.util.FileLib;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class GuideEditorScreen extends Screen {
    private static final int LIST_ROW_HEIGHT = 32;

    private GuideDraft draft;
    private String fileName;
    private int selectedStep = -1;
    private int stepOffset;
    private String status = "";
    private boolean errorStatus;

    public GuideEditorScreen() {
        this((GuideDraft) null, null);
    }

    GuideEditorScreen(GuideDraft draft, String fileName) {
        super(Component.literal("BingoHelper Guide Editor"));
        this.draft = draft;
        this.fileName = fileName;
        if (draft != null && draft.steps().size() > 0) selectedStep = 0;
    }

    @Override
    protected void init() {
        if (draft == null) {
            addMenuButton("Create New Guide", this::createGuide);
            addMenuButton("Open Saved Guide", () -> Client.MINECRAFT.setScreenAndShow(new GuideDraftListScreen(this)));
            addMenuButton("Edit Current Guide", this::loadCurrentGuide);
            addMenuButton("Import Guide from Clipboard", this::importClipboard);
            addMenuButton("Close", () -> Client.MINECRAFT.setScreenAndShow(null));
            return;
        }

        if (width < 520) {
            int firstRow = height - 83;
            int secondRow = height - 57;
            addRenderableWidget(Button.builder(Component.literal("Waypoints"), button -> editWaypoints())
                .bounds(8, firstRow, 62, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Record"), button -> beginGuiRecording())
                .bounds(74, firstRow, 62, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Save"), button -> save())
                .bounds(140, firstRow, 40, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Save As"), button -> saveAs())
                .bounds(184, firstRow, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Duplicate"), button -> duplicateGuide())
                .bounds(8, secondRow, 54, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Export"), button -> exportGuide())
                .bounds(66, secondRow, 44, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Apply"), button -> confirmApply())
                .bounds(114, secondRow, 68, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), button -> rename())
                .bounds(186, secondRow, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Menu"), button -> confirmLeave())
                .bounds(242, secondRow, 40, 20).build());

            addRenderableWidget(Button.builder(Component.literal("Add"), button ->
                Client.MINECRAFT.setScreenAndShow(new GuideStepTypeScreen(this))
            ).bounds(8, height - 31, 56, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Edit"), button -> editSelected())
                .bounds(68, height - 31, 42, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Duplicate"), button -> duplicateStep())
                .bounds(114, height - 31, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete"), button -> removeStep())
                .bounds(170, height - 31, 46, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Up"), button -> moveStep(-1))
                .bounds(220, height - 31, 32, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Down"), button -> moveStep(1))
                .bounds(256, height - 31, 38, 20).build());
        } else {
            int topActionsY = height - 57;
            addRenderableWidget(Button.builder(Component.literal("Waypoints"), button -> editWaypoints())
                .bounds(10, topActionsY, 76, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Record GUI"), button -> beginGuiRecording())
                .bounds(90, topActionsY, 84, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Save"), button -> save())
                .bounds(178, topActionsY, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Save As"), button -> saveAs())
                .bounds(234, topActionsY, 62, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Duplicate"), button -> duplicateGuide())
                .bounds(300, topActionsY, 58, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Export"), button -> exportGuide())
                .bounds(362, topActionsY, 54, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Apply Guide"), button -> confirmApply())
                .bounds(420, topActionsY, 82, 20).build());

            addRenderableWidget(Button.builder(Component.literal("Add Step"), button ->
                Client.MINECRAFT.setScreenAndShow(new GuideStepTypeScreen(this))
            ).bounds(10, height - 31, 82, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Edit"), button -> editSelected())
                .bounds(98, height - 31, 54, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Duplicate"), button -> duplicateStep())
                .bounds(158, height - 31, 76, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Delete"), button -> removeStep())
                .bounds(240, height - 31, 58, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Up"), button -> moveStep(-1))
                .bounds(304, height - 31, 42, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Down"), button -> moveStep(1))
                .bounds(352, height - 31, 50, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Menu"), button -> confirmLeave())
                .bounds(width - 48, 8, 40, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), button -> rename())
                .bounds(width - 124, 8, 68, 20).build());
        }
    }

    private void addMenuButton(String label, Runnable action) {
        int buttonWidth = Math.min(280, width - 40);
        addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
            .bounds((width - buttonWidth) / 2, height / 2 - 68 + (children().size() * 30), buttonWidth, 22).build());
    }

    private void createGuide() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            draft = GuideDraft.create(name);
            fileName = null;
            selectedStep = -1;
            status = "New guide created. Add your first step.";
            errorStatus = false;
            Client.MINECRAFT.setScreenAndShow(this);
        }));
    }

    private void loadCurrentGuide() {
        String content = FileLib.read(GuideSaver.ACTIVE_SAVE_PATH, null);
        if (content == null) {
            setStatus("There is no saved active guide to edit.", true);
            return;
        }
        try {
            draft = GuideDraft.parse(content);
            draft.root().getAsJsonObject("data").addProperty("stepIndex", 0);
            fileName = null;
            selectedStep = draft.steps().size() > 0 ? 0 : -1;
            setStatus("Opened a separate draft. The active guide is unchanged.", false);
            rebuild();
        } catch (RuntimeException exception) {
            setStatus("The active guide could not be opened as an editor draft.", true);
        }
    }

    private void importClipboard() {
        try {
            draft = GuideDraft.parse(ClipboardUtils.getClipboard());
            draft.root().getAsJsonObject("data").addProperty("stepIndex", 0);
            fileName = null;
            selectedStep = draft.steps().size() > 0 ? 0 : -1;
            setStatus("Imported into a separate draft. The active guide is unchanged.", false);
            rebuild();
        } catch (RuntimeException exception) {
            setStatus("Clipboard does not contain a readable BingoHelper guide.", true);
        }
    }

    void addStep(GuideStepType type) {
        int newIndex = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
        draft.addStep(type.createStep(), newIndex);
        selectedStep = newIndex;
        setStatus(type.label + " step added.", false);
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    private void beginGuiRecording() {
        io.github.lilfroggy.bingohelper.guide.editor.GuideGuiRecorder.arm(this);
        status = "GUI recording armed. Open a menu, hover a slot and press the Guide Editor Capture key.";
        errorStatus = false;
        io.github.lilfroggy.bingohelper.util.ChatLib.chat("§eGUI recording armed. Open the menu, hover a slot and press the configured Guide Editor Capture key. No click is intercepted.");
        Client.MINECRAFT.setScreenAndShow(null);
    }

    void receiveGuiCapture(GuideGuiCapture capture) {
        if (capture.title().isBlank()) {
            setStatus("No menu title was detected. Reopen a container and try recording again.", true);
        }
        Client.MINECRAFT.setScreenAndShow(new GuideGuiCaptureResultScreen(this, capture));
    }

    void addCapturedGuiStep(String type, GuideGuiCapture capture) {
        JsonObject step = new JsonObject();
        String runtimeType = type.equals("guiOpen") ? "guiItem" : type;
        step.addProperty("type", runtimeType);
        String title = capture.title().isBlank() ? "menu" : capture.title();
        String item = capture.itemName().isBlank() ? "item" : capture.itemName();
        step.addProperty("instruction", switch (type) {
            case "clickSlot" -> "Click " + item;
            case "guiOpen" -> "Open " + title;
            default -> "Find " + item + " in " + title;
        });
        step.addProperty("guiName", capture.title());
        if (!type.equals("guiOpen") && capture.slotIndex() != null) {
            step.addProperty("slotIndex", capture.slotIndex());
            if (!capture.skyblockId().isBlank()) step.addProperty("skyblockId", capture.skyblockId());
            if (!capture.itemName().isBlank() || !capture.lore().isEmpty()) {
                var has = new com.google.gson.JsonArray();
                if (!capture.itemName().isBlank()) has.add(capture.itemName());
                capture.lore().stream().filter(line -> !line.isBlank()).forEach(has::add);
                step.add("has", has);
            }
            step.addProperty("playerInv", capture.playerInventory());
        }
        int newIndex = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
        draft.addStep(step, newIndex);
        selectedStep = newIndex;
        status = "Recorded " + capture.title() + (capture.slotIndex() == null ? "" : " slot " + capture.slotIndex()) + ". Edit the generated step to refine it.";
        errorStatus = false;
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    void continueGuiRecording() {
        beginGuiRecording();
    }

    private void editSelected() {
        if (!hasSelection()) return;
        Client.MINECRAFT.setScreenAndShow(new GuideStepEditorScreen(this, draft, selectedStep));
    }

    private void editWaypoints() {
        if (!hasSelection()) {
            setStatus("Select a step before adding waypoints.", true);
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideWaypointScreen(this, draft, selectedStep));
    }

    private void duplicateStep() {
        if (!hasSelection()) return;
        JsonObject copy = draft.step(selectedStep).deepCopy();
        int newIndex = selectedStep + 1;
        draft.addStep(copy, newIndex);
        selectedStep = newIndex;
        setStatus("Step duplicated.", false);
        rebuild();
    }

    private void removeStep() {
        if (!hasSelection()) return;
        draft.removeStep(selectedStep);
        selectedStep = Math.min(selectedStep, draft.steps().size() - 1);
        setStatus("Step removed.", false);
        rebuild();
    }

    private void moveStep(int delta) {
        if (!hasSelection()) return;
        int destination = selectedStep + delta;
        if (destination < 0 || destination >= draft.steps().size()) return;
        draft.moveStep(selectedStep, destination);
        selectedStep = destination;
        rebuild();
    }

    private void save() {
        try {
            if (fileName == null) {
                Path target = GuideDraftStore.resolve(safeBaseName(draft.name()));
                if (Files.exists(target)) {
                    setStatus("A draft with that filename already exists. Use Save As to choose another name.", true);
                    return;
                }
                fileName = target.getFileName().toString();
            }
            GuideDraftStore.save(fileName, draft);
            List<String> errors = GuideDraftStore.validationErrors(draft.toJson());
            if (errors.isEmpty()) {
                setStatus("Draft saved to config/bingohelper/guides/drafts/" + fileName, false);
            } else {
                setStatus("Draft saved but not ready to export/apply: " + humanize(errors.get(0)), true);
            }
        } catch (IOException | IllegalArgumentException exception) {
            setStatus(exception.getMessage() == null ? "Could not save this draft." : exception.getMessage(), true);
        }
    }

    private void confirmLeave() {
        Client.MINECRAFT.setScreenAndShow(new GuideLeaveConfirmScreen(this));
    }

    private void saveAs() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            String newName = stripJson(name);
            String newFile = safeBaseName(newName) + ".json";
            try {
                if (!newFile.equals(fileName) && Files.exists(GuideDraftStore.resolve(newFile))) {
                    setStatus("A draft with that filename already exists. Choose a different name.", true);
                    Client.MINECRAFT.setScreenAndShow(this);
                    return;
                }
            } catch (IllegalArgumentException exception) {
                setStatus(exception.getMessage(), true);
                Client.MINECRAFT.setScreenAndShow(this);
                return;
            }
            fileName = newFile;
            draft.setName(newName);
            save();
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        }, "Save As"));
    }

    private void duplicateGuide() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            try {
                GuideDraft duplicate = GuideDraft.parse(draft.toJson());
                duplicate.setName(name);
                String newFile = safeBaseName(name) + ".json";
                if (Files.exists(GuideDraftStore.resolve(newFile))) {
                    setStatus("A draft with that filename already exists. Choose a different name.", true);
                    Client.MINECRAFT.setScreenAndShow(this);
                    return;
                }
                GuideDraftStore.save(newFile, duplicate);
                draft = duplicate;
                fileName = newFile;
                selectedStep = draft.steps().size() > 0 ? Math.min(selectedStep, draft.steps().size() - 1) : -1;
                setStatus("Guide duplicated to " + newFile + ".", false);
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            } catch (IOException | RuntimeException exception) {
                setStatus(exception.getMessage() == null ? "Could not duplicate this guide." : exception.getMessage(), true);
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Duplicate Guide"));
    }

    private void rename() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            String previousFile = fileName;
            String newName = stripJson(name);
            String newFile = safeBaseName(newName) + ".json";
            try {
                Path target = GuideDraftStore.resolve(newFile);
                if (previousFile != null && !previousFile.equals(newFile) && Files.exists(target)) {
                    setStatus("A draft with that filename already exists. Use Save As to create a copy.", true);
                    Client.MINECRAFT.setScreenAndShow(this);
                    return;
                }
                draft.setName(newName);
                GuideDraftStore.save(newFile, draft);
                if (previousFile != null && !previousFile.equals(newFile)) GuideDraftStore.delete(previousFile);
                fileName = newFile;
                setStatus("Draft renamed.", false);
                Client.MINECRAFT.setScreenAndShow(this);
            } catch (IOException | IllegalArgumentException exception) {
                setStatus(exception.getMessage() == null ? "Could not rename this draft." : exception.getMessage(), true);
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Rename Guide"));
    }

    private void exportGuide() {
        List<String> errors = GuideDraftStore.validationErrors(draft.toJson());
        if (!errors.isEmpty()) {
            setStatus("Cannot export: " + humanize(errors.get(0)), true);
            return;
        }
        ClipboardUtils.setClipboard(draft.toJson());
        setStatus("Valid guide copied to clipboard.", false);
    }

    private void confirmApply() {
        List<String> errors = GuideDraftStore.validationErrors(draft.toJson());
        if (!errors.isEmpty()) {
            setStatus("Cannot apply: " + humanize(errors.get(0)), true);
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideConfirmScreen(this, () -> {
            GuideImporter.importGuide(draft.toJson());
            Client.MINECRAFT.setScreenAndShow(null);
        }));
    }

    private static String safeBaseName(String name) {
        String normalized = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
        normalized = normalized.replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        return normalized.isBlank() ? "untitled-guide" : normalized;
    }

    private static String stripJson(String name) {
        return name.endsWith(".json") ? name.substring(0, name.length() - 5) : name;
    }

    private static String humanize(String error) {
        String message = error.replace("$.", "").replace("instance.", "").replace("property", "field");
        return message.length() > 120 ? message.substring(0, 117) + "..." : message;
    }

    private boolean hasSelection() {
        return draft != null && selectedStep >= 0 && selectedStep < draft.steps().size();
    }

    @Override
    public void onClose() {
        if (draft == null) Client.MINECRAFT.setScreenAndShow(null);
        else confirmLeave();
    }

    private void setStatus(String text, boolean isError) {
        status = text;
        errorStatus = isError;
    }

    void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (draft != null && event.button() == 0) {
            int listX = 12;
            int listY = 54;
            int listWidth = Math.max(130, Math.min(220, width / 4));
            int visibleRows = Math.max(1, (height - 160) / LIST_ROW_HEIGHT);
            int row = (int) ((event.y() - listY) / LIST_ROW_HEIGHT) + stepOffset;
            if (event.x() >= listX && event.x() <= listX + listWidth &&
                event.y() >= listY && event.y() < listY + visibleRows * LIST_ROW_HEIGHT &&
                row >= 0 && row < draft.steps().size()) {
                selectedStep = row;
                rebuild();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (draft == null) return super.mouseScrolled(x, y, scrollX, scrollY);
        int visibleRows = Math.max(1, (height - 160) / LIST_ROW_HEIGHT);
        stepOffset = Math.max(0, Math.min(stepOffset - (int) Math.signum(scrollY),
            Math.max(0, draft.steps().size() - visibleRows)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (draft == null) {
            graphics.drawCenteredString(font, "Create and manage local guide drafts", width / 2, 72, 0xFFE0E0E0);
            graphics.drawCenteredString(font, status, width / 2, height - 30, errorStatus ? 0xFFFF7777 : 0xFF88FF88);
            return;
        }
        String version = draft.root().has("version") ? draft.root().get("version").getAsString() : "?";
        graphics.drawString(font, draft.name() + "  |  v" + version,
            12, 12, 0xFFFFFFFF);
        graphics.drawString(font, fileName == null ? "Unsaved draft" : fileName, 12, 28, 0xFFAAAAAA);

        int listX = 12;
        int listY = 54;
        int listWidth = Math.max(130, Math.min(220, width / 4));
        int visibleRows = Math.max(1, (height - 160) / LIST_ROW_HEIGHT);
        graphics.fill(listX - 2, listY - 2, listX + listWidth + 2, listY + visibleRows * LIST_ROW_HEIGHT, 0x80303030);
        for (int i = 0; i < visibleRows && i + stepOffset < draft.steps().size(); i++) {
            int stepIndex = i + stepOffset;
            JsonObject step = draft.step(stepIndex);
            int y = listY + i * LIST_ROW_HEIGHT;
            boolean selected = stepIndex == selectedStep;
            graphics.fill(listX, y, listX + listWidth, y + LIST_ROW_HEIGHT - 2, selected ? 0xFF496C9D : 0xFF282828);
            String type = step.has("type") ? step.get("type").getAsString() : "unknown";
            GuideStepType definition = GuideStepType.fromId(type);
            String typeLabel = definition == null ? type : definition.label;
            graphics.drawString(font, (stepIndex + 1) + ". " + typeLabel, listX + 5, y + 3, 0xFFFFFFFF);
            String instruction = step.has("instruction") ? step.get("instruction").getAsString() : "";
            graphics.drawString(font, shorten(instruction, Math.max(10, listWidth / 6)), listX + 5, y + 17, 0xFFCCCCCC);
        }

        int previewX = listX + listWidth + 18;
        int previewWidth = width - previewX - 16;
        graphics.drawString(font, "Step preview", previewX, 54, 0xFFFFCC55);
        graphics.fill(previewX - 4, 70, previewX + previewWidth, height - (width < 520 ? 106 : 78), 0x80303030);
        if (!hasSelection()) {
            graphics.drawString(font, "Select a step or add one to begin.", previewX + 8, 82, 0xFFE0E0E0);
        } else {
            JsonObject step = draft.step(selectedStep);
            String instruction = step.has("instruction") ? step.get("instruction").getAsString() : "";
            int lineY = 84;
            for (String line : instruction.split("\\n", -1)) {
                graphics.drawString(font, Component.literal(line.replace('&', '§')), previewX + 8, lineY, 0xFFFFFFFF);
                lineY += 12;
            }
            graphics.drawString(font, "Type: " + (step.has("type") ? step.get("type").getAsString() : "unknown"),
                previewX + 8, lineY + 10, 0xFFAAAAAA);
            graphics.drawString(font, "Preview only; this does not activate guide steps.", previewX + 8, lineY + 25, 0xFF888888);
        }
        graphics.drawString(font, status, 12, height - (width < 520 ? 101 : 74), errorStatus ? 0xFFFF7777 : 0xFF88FF88);
    }

    private static String shorten(String text, int limit) {
        String line = text.replace('\n', ' ');
        return line.length() <= limit ? line : line.substring(0, Math.max(0, limit - 1)) + "…";
    }

    private static String labelForType(String type) {
        GuideStepType definition = GuideStepType.fromId(type);
        return definition == null ? type : definition.label;
    }
}
