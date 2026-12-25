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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class GuideEditorScreen extends Screen {
    private static final int LIST_ROW_HEIGHT = 32;

    private GuideDraft draft;
    private String fileName;
    private JsonObject project;
    private String projectError = "";
    private int selectedStep = -1;
    private int selectionAnchor = -1;
    private final Set<Integer> selectedSteps = new LinkedHashSet<>();
    private EditBox searchField;
    private String searchQuery = "";
    private List<Integer> visibleStepIndices = List.of();
    private int stepOffset;
    private String status = "";
    private boolean errorStatus;
    private boolean editorInitialized;

    public GuideEditorScreen() {
        this((GuideDraft) null, null);
    }

    GuideEditorScreen(GuideDraft draft, String fileName) {
        super(Component.literal("BingoHelper Guide Editor"));
        this.draft = draft;
        this.fileName = fileName;
        if (draft != null) {
            try {
                project = GuideProjectStore.load(fileName, draft);
            } catch (IOException | RuntimeException exception) {
                projectError = exception.getMessage() == null
                    ? "Could not load project metadata." : exception.getMessage();
                status = "Folder project unavailable: " + projectError;
                errorStatus = true;
            }
            if (project != null) {
                draft.attachProject(project);
                try {
                    refreshPlaceReferences(PlaceCatalogStore.load());
                } catch (IOException | RuntimeException exception) {
                    setStatus("Saved place references could not be refreshed: " +
                        (exception.getMessage() == null ? "unknown error" : exception.getMessage()), true);
                }
            }
            if (draft.steps().size() > 0) selectOnly(0);
        }
    }

    @Override
    protected void init() {
        if (draft == null) {
            addMenuButton("Create New Guide", this::createGuide);
            addMenuButton("Open Saved Guide", () -> Client.MINECRAFT.setScreenAndShow(new GuideDraftListScreen(this)));
            addMenuButton("Edit Current Guide", this::loadCurrentGuide);
            addMenuButton("Import Guide from Clipboard", this::importClipboard);
            addMenuButton("Places", () -> Client.MINECRAFT.setScreenAndShow(new PlaceScreen(this, null)));
            addMenuButton("Close", () -> Client.MINECRAFT.setScreenAndShow(null));
            editorInitialized = true;
            return;
        }

        int searchWidth = Math.max(130, Math.min(220, width / 4));
        searchField = new EditBox(font, 12, 38, searchWidth, 18, Component.literal("Search guide"));
        searchField.setMaxLength(100);
        searchField.setValue(searchQuery);
        searchField.setResponder(value -> {
            searchQuery = value;
            stepOffset = 0;
            updateVisibleSteps();
        });
        addRenderableWidget(searchField);
        updateVisibleSteps();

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
            addRenderableWidget(Button.builder(Component.literal("Preview"), button -> openPreview())
                .bounds(width - 82, firstRow, 74, 20).build());
            if (width >= 400) {
                addRenderableWidget(Button.builder(Component.literal("Check"), button -> validateGuide())
                    .bounds(238, firstRow, 72, 20).build());
            }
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
            addRenderableWidget(Button.builder(Component.literal("Actions"), button -> openQuickActions())
                .bounds(width - 82, 8, 74, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Undo"), button -> undo())
                .bounds(width - 190, 8, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Redo"), button -> redo())
                .bounds(width - 136, 8, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal(isGroupedSelection() ? "Ungroup" : "Together"),
                button -> toggleAsyncGroup()).bounds(width - 278, 8, 80, 20).build());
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
            addRenderableWidget(Button.builder(Component.literal("Quick Actions"), button -> openQuickActions())
                .bounds(width - 112, height - 31, 104, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Menu"), button -> confirmLeave())
                .bounds(width - 48, 8, 40, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Rename"), button -> rename())
                .bounds(width - 124, 8, 68, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Undo"), button -> undo())
                .bounds(width - 236, 8, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Redo"), button -> redo())
                .bounds(width - 180, 8, 48, 20).build());
            addRenderableWidget(Button.builder(Component.literal(isGroupedSelection() ? "Ungroup" : "Do Together"),
                button -> toggleAsyncGroup()).bounds(width - 446, 8, 90, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Preview"), button -> openPreview())
                .bounds(width - 352, 8, 72, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Check"), button -> validateGuide())
                .bounds(width - 278, 8, 40, 20).build());
        }
        editorInitialized = true;
    }

    private void addMenuButton(String label, Runnable action) {
        int buttonWidth = Math.min(280, width - 40);
        addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
            .bounds((width - buttonWidth) / 2, height / 2 - 68 + (children().size() * 30), buttonWidth, 22).build());
    }

    private void openQuickActions() {
        Client.MINECRAFT.setScreenAndShow(new QuickActionScreen(this));
    }

    private void openFolders() {
        if (project == null) {
            setStatus("Folder metadata cannot be edited: " + projectError, true);
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideFolderScreen(this, this, project));
    }

    JsonObject project() {
        return project;
    }

    GuideDraft draft() {
        return draft;
    }

    List<String> selectedStepIds() {
        return selectedSteps.stream().sorted().map(draft::stepId).toList();
    }

    int indexOfStepId(String id) {
        return draft.stepIds().indexOf(id);
    }

    JsonObject stepById(String id) {
        int index = indexOfStepId(id);
        return index < 0 ? null : draft.step(index);
    }

    void selectStepId(String id) {
        int index = indexOfStepId(id);
        if (index >= 0) selectOnly(index);
    }

    void projectChanged() {
        if (project == null) return;
        GuideProjectStore.reconcile(project, draft);
        setStatus(fileName == null
            ? "Folder changes are in this unsaved project; save the guide to persist them."
            : "Folder changes are staged; save the guide to persist project metadata.", false);
    }

    void refreshAfterFolderEdit() {
        selectOnly(draft.steps().isEmpty() ? -1 : Math.min(selectedStep, draft.steps().size() - 1));
        rebuild();
    }

    void waypointRemoved(String stepId, int index) {
        if (project == null) return;
        GuideProjectStore.removeWaypointReferences(project, stepId, index);
        projectChanged();
    }

    private void openPreview() {
        Client.MINECRAFT.setScreenAndShow(new GuidePreviewScreen(this, draft, selectedStep));
    }

    private void validateGuide() {
        Client.MINECRAFT.setScreenAndShow(new GuideValidationScreen(this, draft));
    }

    void insertSteps(com.google.gson.JsonArray steps) {
        int insertionIndex = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
        draft.addSteps(steps, insertionIndex);
        if (!steps.isEmpty()) selectRange(insertionIndex, insertionIndex + steps.size() - 1);
        setStatus("Inserted " + steps.size() + " independent step(s). Existing guide steps were preserved.", false);
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    void insertLibraryItem(JsonObject item) {
        if (project == null) {
            setStatus("Cannot insert library folders because project metadata is unavailable: " + projectError, true);
            return;
        }
        int insertionIndex = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
        int previousSize = draft.steps().size();
        try {
            GuideProjectStore.insertTemplate(project, item.getAsJsonObject("root"), draft, "root", insertionIndex);
            int inserted = draft.steps().size() - previousSize;
            if (inserted > 0) selectRange(insertionIndex, insertionIndex + inserted - 1);
            projectChanged();
            setStatus("Inserted library item as independent editable steps.", false);
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        } catch (RuntimeException exception) {
            setStatus(exception.getMessage() == null ? "Could not insert this library item." : exception.getMessage(), true);
        }
    }

    private void createGuide() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            draft = GuideDraft.create(name);
            fileName = null;
            project = GuideProjectStore.create(draft);
            draft.attachProject(project);
            projectError = "";
            selectOnly(-1);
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
            project = GuideProjectStore.create(draft);
            draft.attachProject(project);
            projectError = "";
            selectOnly(draft.steps().size() > 0 ? 0 : -1);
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
            project = GuideProjectStore.create(draft);
            draft.attachProject(project);
            projectError = "";
            selectOnly(draft.steps().size() > 0 ? 0 : -1);
            setStatus("Imported into a separate draft. The active guide is unchanged.", false);
            rebuild();
        } catch (RuntimeException exception) {
            setStatus("Clipboard does not contain a readable BingoHelper guide.", true);
        }
    }

    void addStep(GuideStepType type) {
        int newIndex = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
        draft.addStep(type.createStep(), newIndex);
        selectOnly(newIndex);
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
        selectOnly(newIndex);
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
        draft.checkpoint();
        Client.MINECRAFT.setScreenAndShow(new GuideStepEditorScreen(this, draft, selectedStep));
    }

    private void editWaypoints() {
        if (!hasSelection()) {
            setStatus("Select a step before adding waypoints.", true);
            return;
        }
        draft.checkpoint();
        Client.MINECRAFT.setScreenAndShow(new GuideWaypointScreen(this, draft, selectedStep));
    }

    private void undo() {
        if (!draft.undo()) {
            setStatus("Nothing to undo.", false);
            return;
        }
        if (project != null) GuideProjectStore.reconcile(project, draft);
        selectOnly(Math.min(selectedStep, draft.steps().size() - 1));
        setStatus("Undid the last guide edit.", false);
        rebuild();
    }

    private void redo() {
        if (!draft.redo()) {
            setStatus("Nothing to redo.", false);
            return;
        }
        if (project != null) GuideProjectStore.reconcile(project, draft);
        selectOnly(Math.min(selectedStep, draft.steps().size() - 1));
        setStatus("Redid the guide edit.", false);
        rebuild();
    }

    private void duplicateStep() {
        if (!hasSelection()) return;
        JsonArray copies = copySelectedSteps();
        int newIndex = selectedStep + 1;
        draft.addSteps(copies, newIndex);
        selectRange(newIndex, newIndex + copies.size() - 1);
        setStatus(copies.size() == 1 ? "Step duplicated." : copies.size() + " selected steps duplicated.", false);
        rebuild();
    }

    private void removeStep() {
        if (!hasSelection()) return;
        int first = selectedSteps.stream().mapToInt(Integer::intValue).min().orElse(selectedStep);
        int count = selectedSteps.size();
        draft.removeSteps(new ArrayList<>(selectedSteps));
        selectOnly(draft.steps().isEmpty() ? -1 : Math.min(first, draft.steps().size() - 1));
        setStatus(count == 1 ? "Step removed." : count + " selected steps removed.", false);
        rebuild();
    }

    private void moveStep(int delta) {
        if (!hasSelection()) return;
        List<Integer> moved = draft.moveSteps(new ArrayList<>(selectedSteps), delta);
        selectRange(moved);
        rebuild();
    }

    private void toggleAsyncGroup() {
        if (selectedSteps.size() < 2) {
            setStatus("Select at least two steps to group them.", true);
            return;
        }
        if (isGroupedSelection()) {
            try {
                draft.ungroupSteps(new ArrayList<>(selectedSteps));
                setStatus("Ungrouped the selected steps; their other async requirements were preserved.", false);
            } catch (IllegalArgumentException exception) {
                setStatus(exception.getMessage(), true);
            }
            rebuild();
            return;
        }

        try {
            int dueAt = draft.groupSteps(new ArrayList<>(selectedSteps));
            setStatus("Grouped " + selectedSteps.size() + " consecutive steps. They become due together at step " +
                (dueAt + 1) + ".", false);
        } catch (IllegalArgumentException exception) {
            setStatus(exception.getMessage(), true);
        }
        rebuild();
    }

    private boolean isGroupedSelection() {
        if (selectedSteps.size() < 2) return false;
        List<Integer> indices = selectedSteps.stream().sorted().toList();
        for (int i = 1; i < indices.size(); i++) if (indices.get(i) != indices.get(i - 1) + 1) return false;
        Integer dueAt = null;
        for (int index : indices) {
            JsonObject async = jsonObject(draft.step(index).get("async"));
            if (async == null || !async.has("effectiveAt")) return false;
            Integer effectiveAt = integerProperty(async, "effectiveAt");
            if (effectiveAt == null) return false;
            if (dueAt != null && dueAt != effectiveAt) return false;
            dueAt = effectiveAt;
        }
        return dueAt != null && dueAt == Math.min(indices.get(indices.size() - 1) + 1, draft.steps().size() - 1);
    }

    private static JsonObject jsonObject(com.google.gson.JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static Integer integerProperty(JsonObject object, String key) {
        if (!object.has(key) || !object.get(key).isJsonPrimitive() ||
            !object.getAsJsonPrimitive(key).isNumber()) return null;
        try {
            return object.get(key).getAsInt();
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    JsonArray copySelectedSteps() {
        JsonArray copies = new JsonArray();
        selectedSteps.stream().sorted().forEach(index -> copies.add(draft.step(index).deepCopy()));
        return copies;
    }

    boolean applyPlace(JsonObject place) {
        if (!hasSelection()) return false;
        String navTarget = place.has("navTarget") && place.get("navTarget").isJsonPrimitive()
            ? place.get("navTarget").getAsString().trim() : "";
        String entityType = place.has("entityType") && place.get("entityType").isJsonPrimitive()
            ? place.get("entityType").getAsString().trim() : "";
        String skinId = place.has("skinId") && place.get("skinId").isJsonPrimitive()
            ? place.get("skinId").getAsString().trim() : "";
        boolean hasCoordinates = PlaceCatalogStore.hasCoordinates(place);
        if (navTarget.isBlank() && !hasCoordinates && entityType.isBlank() && skinId.isBlank()) return false;

        JsonObject step = draft.step(selectedStep);
        JsonObject waypoint = jsonObject(step.get("waypoint"));
        boolean listWaypoint = waypoint != null && waypoint.has("type") && waypoint.get("type").isJsonPrimitive()
            && waypoint.get("type").getAsString().equals("list");
        if (step.has("waypoint") && (waypoint == null ||
            !waypoint.has("list") || !waypoint.get("list").isJsonArray() ||
            (waypoint.has("type") && !listWaypoint))) return false;
        if (step.has("outlineEntities") && !step.get("outlineEntities").isJsonArray()) return false;

        draft.checkpoint();
        int waypointIndex = -1;
        int entityIndex = -1;
        if (!navTarget.isBlank()) step.addProperty("navTo", navTarget);
        if (hasCoordinates) {
            JsonArray list = waypoint == null ? new JsonArray() : waypoint.getAsJsonArray("list").deepCopy();
            JsonObject entry = new JsonObject();
            entry.addProperty("text", place.has("name") ? place.get("name").getAsString() : "Saved place");
            JsonArray position = new JsonArray();
            position.add(place.get("x").getAsDouble());
            position.add(place.get("y").getAsDouble());
            position.add(place.get("z").getAsDouble());
            entry.add("position", position);
            entry.addProperty("radius", 4);
            list.add(entry);
            waypointIndex = list.size() - 1;

            if (waypoint == null) waypoint = new JsonObject();
            waypoint.addProperty("type", "list");
            if (!waypoint.has("beam")) waypoint.addProperty("beam", true);
            waypoint.add("list", list);
            waypoint.addProperty("index", list.size() - 1);
            step.add("waypoint", waypoint);
        }
        if (!entityType.isBlank() || !skinId.isBlank()) {
            JsonArray outlines = step.has("outlineEntities")
                ? step.getAsJsonArray("outlineEntities") : new JsonArray();
            JsonObject predicate = new JsonObject();
            predicate.addProperty("line", "NEAREST");
            if (!entityType.isBlank()) predicate.addProperty("type", entityType);
            if (!skinId.isBlank()) predicate.addProperty("skin", skinId);
            if (hasCoordinates) {
                JsonArray position = new JsonArray();
                position.add(place.get("x").getAsDouble());
                position.add(place.get("y").getAsDouble());
                position.add(place.get("z").getAsDouble());
                predicate.add("position", position);
            }
            outlines.add(predicate);
            entityIndex = outlines.size() - 1;
            step.add("outlineEntities", outlines);
        }
        if (project != null && place.has("id") && place.get("id").isJsonPrimitive()) {
            GuideProjectStore.addPlaceReference(project, draft.stepId(selectedStep), place.get("id").getAsString(),
                !navTarget.isBlank(), waypointIndex, entityIndex);
            projectChanged();
        }
        setStatus(project == null
            ? "Resolved the place, but project metadata is unavailable so its reusable reference was not saved."
            : "Applied saved place to step " + (selectedStep + 1) + ".", project == null);
        rebuild();
        return true;
    }

    void refreshPlaceReferences(JsonArray places) {
        if (project == null || !project.has("placeRefs") || !project.get("placeRefs").isJsonObject()) return;
        Map<String, JsonObject> catalog = new HashMap<>();
        for (com.google.gson.JsonElement element : places) {
            if (element.isJsonObject() && element.getAsJsonObject().has("id")) {
                catalog.put(element.getAsJsonObject().get("id").getAsString(), element.getAsJsonObject());
            }
        }
        JsonObject references = project.getAsJsonObject("placeRefs");
        boolean hasChanges = false;
        for (var entry : references.entrySet()) {
            int index = indexOfStepId(entry.getKey());
            if (index < 0) continue;
            JsonObject step = draft.step(index);
            for (com.google.gson.JsonElement referenceElement : entry.getValue().getAsJsonArray()) {
                JsonObject reference = referenceElement.getAsJsonObject();
                JsonObject place = catalog.get(reference.get("placeId").getAsString());
                if (place != null && referenceNeedsUpdate(step, reference, place)) hasChanges = true;
            }
        }
        if (!hasChanges) return;
        draft.checkpoint();
        for (var entry : references.entrySet()) {
            int index = indexOfStepId(entry.getKey());
            if (index < 0) continue;
            JsonObject step = draft.step(index);
            for (com.google.gson.JsonElement referenceElement : entry.getValue().getAsJsonArray()) {
                JsonObject reference = referenceElement.getAsJsonObject();
                JsonObject place = catalog.get(reference.get("placeId").getAsString());
                if (place != null) applyPlaceReference(step, reference, place);
            }
        }
        projectChanged();
        if (editorInitialized) rebuild();
    }

    private static boolean referenceNeedsUpdate(JsonObject step, JsonObject reference, JsonObject place) {
        if (reference.get("navigation").getAsBoolean()) {
            boolean hasTarget = place.has("navTarget") && !place.get("navTarget").getAsString().isBlank();
            if (hasTarget != step.has("navTo")) return true;
            if (hasTarget && !step.get("navTo").equals(place.get("navTarget"))) return true;
        }
        int waypointIndex = reference.get("waypointIndex").getAsInt();
        if (PlaceCatalogStore.hasCoordinates(place)) {
            if (waypointIndex >= 0) {
                JsonObject waypoint = step.has("waypoint") && step.get("waypoint").isJsonObject()
                    ? step.getAsJsonObject("waypoint") : null;
                if (waypoint != null && waypoint.has("list") && waypoint.get("list").isJsonArray() &&
                    waypointIndex < waypoint.getAsJsonArray("list").size()) {
                    JsonObject point = waypoint.getAsJsonArray("list").get(waypointIndex).getAsJsonObject();
                    JsonArray position = position(place);
                    String name = place.has("name") ? place.get("name").getAsString() : "Saved place";
                    if (!point.has("position") || !point.get("position").equals(position) ||
                        !point.has("text") || !point.get("text").getAsString().equals(name)) return true;
                }
            }
            int entityIndex = reference.has("entityIndex") ? reference.get("entityIndex").getAsInt() : -1;
            if (entityIndex >= 0 && step.has("outlineEntities") && step.get("outlineEntities").isJsonArray() &&
                entityIndex < step.getAsJsonArray("outlineEntities").size()) {
                JsonObject predicate = step.getAsJsonArray("outlineEntities").get(entityIndex).getAsJsonObject();
                if (!predicate.has("position") || !predicate.get("position").equals(position(place))) return true;
                if (place.has("entityType") && !place.get("entityType").getAsString().isBlank()) {
                    if (!predicate.has("type") || !predicate.get("type").equals(place.get("entityType"))) return true;
                } else if (predicate.has("type")) return true;
                if (place.has("skinId") && !place.get("skinId").getAsString().isBlank()) {
                    if (!predicate.has("skin") || !predicate.get("skin").equals(place.get("skinId"))) return true;
                } else if (predicate.has("skin")) return true;
            }
        }
        return false;
    }

    private static void applyPlaceReference(JsonObject step, JsonObject reference, JsonObject place) {
        if (reference.get("navigation").getAsBoolean()) {
            if (place.has("navTarget") && !place.get("navTarget").getAsString().isBlank()) {
                step.addProperty("navTo", place.get("navTarget").getAsString());
            } else {
                step.remove("navTo");
            }
        }
        int waypointIndex = reference.get("waypointIndex").getAsInt();
        if (!PlaceCatalogStore.hasCoordinates(place)) return;
        if (waypointIndex >= 0) {
            JsonObject waypoint = step.getAsJsonObject("waypoint");
            JsonObject point = waypoint.getAsJsonArray("list").get(waypointIndex).getAsJsonObject();
            point.addProperty("text", place.has("name") ? place.get("name").getAsString() : "Saved place");
            point.add("position", position(place));
        }
        int entityIndex = reference.has("entityIndex") ? reference.get("entityIndex").getAsInt() : -1;
        if (entityIndex >= 0 && step.has("outlineEntities") && step.get("outlineEntities").isJsonArray() &&
            entityIndex < step.getAsJsonArray("outlineEntities").size()) {
            JsonObject predicate = step.getAsJsonArray("outlineEntities").get(entityIndex).getAsJsonObject();
            predicate.add("position", position(place));
            setOptionalString(predicate, "type", place, "entityType");
            setOptionalString(predicate, "skin", place, "skinId");
        }
    }

    private static JsonArray position(JsonObject place) {
        JsonArray position = new JsonArray();
        position.add(place.get("x").getAsDouble());
        position.add(place.get("y").getAsDouble());
        position.add(place.get("z").getAsDouble());
        return position;
    }

    private static void setOptionalString(JsonObject target, String property, JsonObject source, String sourceProperty) {
        if (source.has(sourceProperty) && !source.get(sourceProperty).getAsString().isBlank()) {
            target.add(property, source.get(sourceProperty).deepCopy());
        } else {
            target.remove(property);
        }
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
            if (project != null) {
                try {
                    GuideProjectStore.save(fileName, project, draft);
                } catch (IOException | RuntimeException exception) {
                    setStatus("Draft saved, but folder metadata could not be saved: " +
                        (exception.getMessage() == null ? "unknown error" : exception.getMessage()), true);
                    return;
                }
            }
            List<String> errors = GuideDraftStore.validationErrors(draft.toJson());
            if (errors.isEmpty()) {
                setStatus(project == null
                    ? "Draft saved; folder metadata is unavailable: " + projectError
                    : "Project saved to config/bingohelper/guides/projects/" + fileName, project == null);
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
                JsonObject copiedProject = project == null
                    ? GuideProjectStore.create(duplicate)
                    : GuideProjectStore.copyForDraft(project, draft, duplicate);
                GuideDraftStore.save(newFile, duplicate);
                GuideProjectStore.save(newFile, copiedProject, duplicate);
                draft = duplicate;
                project = copiedProject;
                draft.attachProject(project);
                projectError = "";
                fileName = newFile;
                selectOnly(draft.steps().size() > 0 ? Math.min(selectedStep, draft.steps().size() - 1) : -1);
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
                if (project != null) GuideProjectStore.save(newFile, project, draft);
                if (previousFile != null && !previousFile.equals(newFile)) {
                    fileName = newFile;
                    try {
                        GuideDraftStore.delete(previousFile);
                        if (project != null) GuideProjectStore.delete(previousFile);
                    } catch (IOException exception) {
                        setStatus("Draft renamed, but old files could not be removed: " + exception.getMessage(), true);
                        Client.MINECRAFT.setScreenAndShow(this);
                        return;
                    }
                }
                fileName = newFile;
                setStatus(project == null
                    ? "Draft renamed; folder metadata could not be moved: " + projectError
                    : "Draft renamed.", project == null);
                Client.MINECRAFT.setScreenAndShow(this);
            } catch (IOException | IllegalArgumentException exception) {
                setStatus(exception.getMessage() == null ? "Could not rename this draft." : exception.getMessage(), true);
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Rename Guide"));
    }

    private void exportGuide() {
        validateGuide();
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

    private void updateVisibleSteps() {
        if (draft == null) {
            visibleStepIndices = List.of();
            return;
        }
        String query = searchQuery.trim().toLowerCase(java.util.Locale.ROOT);
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < draft.steps().size(); i++) {
            if (query.isEmpty() || draft.step(i).toString().toLowerCase(java.util.Locale.ROOT).contains(query)) {
                matches.add(i);
            }
        }
        visibleStepIndices = matches;
    }

    private void selectOnly(int index) {
        selectedSteps.clear();
        selectedStep = index >= 0 && index < draft.steps().size() ? index : -1;
        selectionAnchor = selectedStep;
        if (selectedStep >= 0) selectedSteps.add(selectedStep);
    }

    private void selectRange(int first, int last) {
        selectedSteps.clear();
        if (first > last) {
            selectedStep = -1;
            return;
        }
        for (int index = Math.max(0, first); index <= Math.min(last, draft.steps().size() - 1); index++) {
            selectedSteps.add(index);
        }
        selectedStep = selectedSteps.stream().mapToInt(Integer::intValue).max().orElse(-1);
        selectionAnchor = selectedStep;
    }

    private void selectRange(List<Integer> indices) {
        selectedSteps.clear();
        selectedSteps.addAll(indices);
        selectedStep = indices.isEmpty() ? -1 : indices.get(indices.size() - 1);
        selectionAnchor = selectedStep;
    }

    private void copyToClipboard() {
        if (!hasSelection()) return;
        ClipboardUtils.setClipboard(copySelectedSteps().toString());
        setStatus("Copied " + selectedSteps.size() + " step(s).", false);
    }

    private void pasteFromClipboard() {
        try {
            JsonArray pasted = JsonParser.parseString(ClipboardUtils.getClipboard()).getAsJsonArray();
            for (var step : pasted) if (!step.isJsonObject()) throw new IllegalArgumentException();
            int index = selectedStep < 0 ? draft.steps().size() : selectedStep + 1;
            draft.addSteps(pasted, index);
            if (!pasted.isEmpty()) selectRange(index, index + pasted.size() - 1);
            setStatus("Pasted " + pasted.size() + " independent step(s).", false);
            rebuild();
        } catch (RuntimeException exception) {
            setStatus("Clipboard does not contain copied BingoHelper steps.", true);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean control = Client.MINECRAFT.hasControlDown();
        if (control && Client.MINECRAFT.hasShiftDown() && event.key() == InputConstants.KEY_F) {
            openFolders();
            return true;
        }
        if (control && Client.MINECRAFT.hasShiftDown() && event.key() == InputConstants.KEY_I) {
            openQuickActions();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_F) {
            if (searchField != null) setInitialFocus(searchField);
            return true;
        }
        if (searchField != null && searchField.isFocused()) return super.keyPressed(event);
        if (control && event.key() == InputConstants.KEY_Z) {
            if (Client.MINECRAFT.hasShiftDown()) redo();
            else undo();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_Y) {
            redo();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_S) {
            save();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_D) {
            duplicateStep();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_C) {
            copyToClipboard();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_V) {
            pasteFromClipboard();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_A) {
            selectRange(0, draft.steps().size() - 1);
            rebuild();
            return true;
        }
        if (control && event.key() == InputConstants.KEY_G) {
            toggleAsyncGroup();
            return true;
        }
        if (Client.MINECRAFT.hasAltDown() && event.key() == InputConstants.KEY_UP) {
            moveStep(-1);
            return true;
        }
        if (Client.MINECRAFT.hasAltDown() && event.key() == InputConstants.KEY_DOWN) {
            moveStep(1);
            return true;
        }
        if (event.key() == InputConstants.KEY_DELETE) {
            removeStep();
            return true;
        }
        return super.keyPressed(event);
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
            int listY = 64;
            int listWidth = Math.max(130, Math.min(220, width / 4));
            int visibleRows = Math.max(1, (height - 170) / LIST_ROW_HEIGHT);
            int row = (int) ((event.y() - listY) / LIST_ROW_HEIGHT) + stepOffset;
            if (event.x() >= listX && event.x() <= listX + listWidth &&
                event.y() >= listY && event.y() < listY + visibleRows * LIST_ROW_HEIGHT &&
                row >= 0 && row < visibleStepIndices.size()) {
                row = visibleStepIndices.get(row);
                if (Client.MINECRAFT.hasShiftDown() && selectionAnchor >= 0) {
                    int anchor = selectionAnchor;
                    selectRange(Math.min(anchor, row), Math.max(anchor, row));
                    selectionAnchor = anchor;
                } else if (Client.MINECRAFT.hasControlDown()) {
                    if (!selectedSteps.add(row)) selectedSteps.remove(row);
                    selectedStep = selectedSteps.contains(row) ? row :
                        selectedSteps.stream().mapToInt(Integer::intValue).max().orElse(-1);
                } else {
                    selectOnly(row);
                }
                rebuild();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (draft == null) return super.mouseScrolled(x, y, scrollX, scrollY);
        int visibleRows = Math.max(1, (height - 170) / LIST_ROW_HEIGHT);
        stepOffset = Math.max(0, Math.min(stepOffset - (int) Math.signum(scrollY),
            Math.max(0, visibleStepIndices.size() - visibleRows)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        if (draft == null) {
            graphics.centeredText(font, "Create and manage local guide drafts", width / 2, 72, 0xFFE0E0E0);
            graphics.centeredText(font, status, width / 2, height - 30, errorStatus ? 0xFFFF7777 : 0xFF88FF88);
            return;
        }
        String version = draft.root().has("version") ? draft.root().get("version").getAsString() : "?";
        graphics.text(font, draft.name() + "  |  v" + version,
            12, 12, 0xFFFFFFFF);
        graphics.text(font, fileName == null ? "Unsaved draft" : fileName, 12, 28, 0xFFAAAAAA);

        int listX = 12;
        int listY = 64;
        int listWidth = Math.max(130, Math.min(220, width / 4));
        int visibleRows = Math.max(1, (height - 170) / LIST_ROW_HEIGHT);
        graphics.fill(listX - 2, listY - 2, listX + listWidth + 2, listY + visibleRows * LIST_ROW_HEIGHT, 0x80303030);
        for (int i = 0; i < visibleRows && i + stepOffset < visibleStepIndices.size(); i++) {
            int stepIndex = visibleStepIndices.get(i + stepOffset);
            JsonObject step = draft.step(stepIndex);
            int y = listY + i * LIST_ROW_HEIGHT;
            boolean selected = selectedSteps.contains(stepIndex);
            boolean primary = stepIndex == selectedStep;
            graphics.fill(listX, y, listX + listWidth, y + LIST_ROW_HEIGHT - 2,
                primary ? 0xFF496C9D : selected ? 0xFF38577E : 0xFF282828);
            String type = step.has("type") ? step.get("type").getAsString() : "unknown";
            GuideStepType definition = GuideStepType.fromId(type);
            String typeLabel = definition == null ? type : definition.label;
            if (isDueHere(stepIndex)) typeLabel += "  [DUE HERE]";
            graphics.text(font, (stepIndex + 1) + ". " + typeLabel, listX + 5, y + 3, 0xFFFFFFFF);
            String instruction = step.has("instruction") ? step.get("instruction").getAsString() : "";
            graphics.text(font, shorten(instruction, Math.max(10, listWidth / 6)), listX + 5, y + 17, 0xFFCCCCCC);
        }

        int previewX = listX + listWidth + 18;
        int previewWidth = width - previewX - 16;
        String shortcuts = width < 400 ? "Ctrl+F / Ctrl+Shift+F"
            : width < 520 ? "Ctrl+F Search · Alt+↑↓ Move"
            : width < 800 ? "Ctrl+F Search · Ctrl+Shift+F Folders · Alt+↑↓ Move"
            : "Ctrl+F Search · Ctrl+A All · Ctrl+D Duplicate · Ctrl+G Group · Alt+↑↓ Move";
        graphics.text(font, shortcuts,
            previewX, 38, 0xFFAAAAAA);
        graphics.text(font, "Step preview", previewX, 54, 0xFFFFCC55);
        graphics.fill(previewX - 4, 70, previewX + previewWidth, height - (width < 520 ? 106 : 78), 0x80303030);
        if (!hasSelection()) {
            graphics.text(font, "Select a step or add one to begin.", previewX + 8, 82, 0xFFE0E0E0);
        } else {
            JsonObject step = draft.step(selectedStep);
            String instruction = step.has("instruction") ? step.get("instruction").getAsString() : "";
            int lineY = 84;
            for (String line : instruction.split("\\n", -1)) {
                graphics.text(font, Component.literal(line.replace('&', '§')), previewX + 8, lineY, 0xFFFFFFFF);
                lineY += 12;
            }
            graphics.text(font, "Type: " + (step.has("type") ? step.get("type").getAsString() : "unknown"),
                previewX + 8, lineY + 10, 0xFFAAAAAA);
            graphics.text(font, "Preview only; this does not activate guide steps.", previewX + 8, lineY + 25, 0xFF888888);
        }
        graphics.text(font, status, 12, height - (width < 520 ? 101 : 74), errorStatus ? 0xFFFF7777 : 0xFF88FF88);
    }

    private static String shorten(String text, int limit) {
        String line = text.replace('\n', ' ');
        return line.length() <= limit ? line : line.substring(0, Math.max(0, limit - 1)) + "…";
    }

    private boolean isDueHere(int index) {
        for (int stepIndex = 0; stepIndex < draft.steps().size(); stepIndex++) {
            JsonObject async = jsonObject(draft.step(stepIndex).get("async"));
            if (async == null) continue;
            Integer effectiveAt;
            if (async.has("effectiveIn")) {
                Integer effectiveIn = integerProperty(async, "effectiveIn");
                if (effectiveIn == null) continue;
                effectiveAt = stepIndex + effectiveIn;
            } else if (async.has("effectiveAt")) effectiveAt = integerProperty(async, "effectiveAt");
            else continue;
            if (effectiveAt != null && effectiveAt == index) return true;
        }
        return false;
    }

    private static String labelForType(String type) {
        GuideStepType definition = GuideStepType.fromId(type);
        return definition == null ? type : definition.label;
    }
}
