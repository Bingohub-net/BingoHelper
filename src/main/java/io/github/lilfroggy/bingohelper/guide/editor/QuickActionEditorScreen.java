package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class QuickActionEditorScreen extends Screen {
    private final Screen parent;
    private final JsonObject action;
    private final String fileName;
    private final Runnable onSaved;
    private EditBox nameField;
    private EditBox descriptionField;
    private EditBox categoryField;
    private EditBox tagsField;
    private int selected = -1;
    private int offset;
    private String status = "";

    QuickActionEditorScreen(Screen parent, JsonObject action, String fileName, Runnable onSaved) {
        super(Component.literal("Edit Quick Action"));
        this.parent = parent;
        this.action = action;
        this.fileName = fileName;
        this.onSaved = onSaved;
        if (action.getAsJsonArray("steps").size() > 0) selected = 0;
    }

    @Override
    protected void init() {
        int fieldWidth = Math.min(300, width - 32);
        nameField = new EditBox(font, width / 2 - fieldWidth / 2, 40, fieldWidth, 20, Component.literal("Action name"));
        nameField.setMaxLength(80);
        nameField.setValue(action.get("name").getAsString());
        addRenderableWidget(nameField);
        descriptionField = new EditBox(font, width / 2 - fieldWidth / 2, 68, fieldWidth, 20,
            Component.literal("Description"));
        descriptionField.setMaxLength(256);
        descriptionField.setValue(action.has("description") ? action.get("description").getAsString() : "");
        addRenderableWidget(descriptionField);
        categoryField = new EditBox(font, width / 2 - fieldWidth / 2, 96, fieldWidth, 20,
            Component.literal("Category"));
        categoryField.setMaxLength(48);
        categoryField.setValue(action.has("category") ? action.get("category").getAsString() : "General");
        addRenderableWidget(categoryField);
        tagsField = new EditBox(font, width / 2 - fieldWidth / 2, 124, fieldWidth, 20,
            Component.literal("Tags"));
        tagsField.setMaxLength(256);
        tagsField.setValue(tagsString());
        addRenderableWidget(tagsField);

        int listX = 12, listY = 154;
        int listWidth = Math.max(160, Math.min(260, width / 3));
        int rowHeight = 25;
        int visible = Math.max(1, (height - 222) / rowHeight);
        for (int i = offset; i < Math.min(action.getAsJsonArray("steps").size(), offset + visible); i++) {
            final int index = i;
            JsonObject step = action.getAsJsonArray("steps").get(i).getAsJsonObject();
            String type = step.has("type") ? step.get("type").getAsString() : "unknown";
            String instruction = step.has("instruction") ? step.get("instruction").getAsString() : "";
            addRenderableWidget(Button.builder(Component.literal((i + 1) + ". " + type + " — " + shorten(instruction, 20)),
                button -> { selected = index; rebuild(); }).bounds(listX, listY + (i - offset) * rowHeight, listWidth, 20).build());
        }
        int y = height - 60;
        addRenderableWidget(Button.builder(Component.literal("Add Step"), button ->
            Client.MINECRAFT.setScreenAndShow(new GuideStepTypeScreen(this, type -> {
                JsonObject step = type.createStep();
                action.getAsJsonArray("steps").add(step);
                selected = action.getAsJsonArray("steps").size() - 1;
                Client.MINECRAFT.setScreenAndShow(new GuideStepEditorScreen(this, step, this::rebuild));
            }))).bounds(12, y, 82, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Edit"), button -> edit())
            .bounds(98, y, 52, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Duplicate"), button -> duplicate())
            .bounds(154, y, 76, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Delete"), button -> delete())
            .bounds(234, y, 58, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Up"), button -> move(-1))
            .bounds(296, y, 42, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Down"), button -> move(1))
            .bounds(342, y, 50, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Save Action"), button -> save())
            .bounds(width - 178, height - 31, 86, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width - 86, height - 31, 78, 20).build());
    }

    private void edit() {
        if (!hasSelection()) return;
        JsonObject step = action.getAsJsonArray("steps").get(selected).getAsJsonObject();
        Client.MINECRAFT.setScreenAndShow(new GuideStepEditorScreen(this, step, this::rebuild));
    }

    private void duplicate() {
        if (!hasSelection()) return;
        JsonArray steps = action.getAsJsonArray("steps");
        JsonArray copy = new JsonArray();
        for (int i = 0; i < steps.size(); i++) {
            if (i == selected) copy.add(steps.get(i).deepCopy());
            copy.add(steps.get(i));
        }
        action.add("steps", copy);
        selected++;
        rebuild();
    }

    private void delete() {
        if (!hasSelection()) return;
        action.getAsJsonArray("steps").remove(selected);
        selected = Math.min(selected, action.getAsJsonArray("steps").size() - 1);
        rebuild();
    }

    private void move(int direction) {
        int target = selected + direction;
        JsonArray steps = action.getAsJsonArray("steps");
        if (!hasSelection() || target < 0 || target >= steps.size()) return;
        JsonObject moving = steps.get(selected).getAsJsonObject();
        JsonObject other = steps.get(target).getAsJsonObject();
        steps.set(selected, other);
        steps.set(target, moving);
        selected = target;
        rebuild();
    }

    private void save() {
        String name = nameField.getValue().trim();
        if (name.isBlank()) { status = "Enter an action name."; return; }
        if (action.getAsJsonArray("steps").isEmpty()) { status = "Add at least one step."; return; }
        action.addProperty("name", name);
        action.addProperty("description", descriptionField.getValue().trim());
        action.addProperty("category", categoryField.getValue().trim().isBlank() ? "General" : categoryField.getValue().trim());
        JsonArray tags = new JsonArray();
        for (String tag : tagsField.getValue().split(",")) if (!tag.isBlank()) tags.add(tag.trim());
        action.add("tags", tags);
        try {
            QuickActionStore.save(fileName, action);
            onSaved.run();
            Client.MINECRAFT.setScreenAndShow(parent);
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getMessage() == null ? "Could not save the action." : exception.getMessage();
        }
    }

    private boolean hasSelection() {
        return selected >= 0 && selected < action.getAsJsonArray("steps").size();
    }

    private String tagsString() {
        if (!action.has("tags") || !action.get("tags").isJsonArray()) return "";
        java.util.List<String> tags = new java.util.ArrayList<>();
        for (var tag : action.getAsJsonArray("tags")) tags.add(tag.getAsString());
        return String.join(", ", tags);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private static String shorten(String value, int limit) {
        String line = value.replace('\n', ' ');
        return line.length() <= limit ? line : line.substring(0, limit - 1) + "…";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 222) / 25);
        int max = Math.max(0, action.getAsJsonArray("steps").size() - visible);
        int next = Math.max(0, Math.min(max, offset - (int) Math.signum(scrollY)));
        if (next != offset) { offset = next; rebuild(); }
        return true;
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Reusable sequence — copies insert as ordinary editable steps", width / 2, 18, 0xFFFFFFFF);
        graphics.text(font, "Name", width / 2 - Math.min(300, width - 32) / 2, 29, 0xFFCCCCCC);
        graphics.text(font, "Description", width / 2 - Math.min(300, width - 32) / 2, 57, 0xFFCCCCCC);
        graphics.text(font, "Category", width / 2 - Math.min(300, width - 32) / 2, 85, 0xFFCCCCCC);
        graphics.text(font, "Tags (comma-separated)", width / 2 - Math.min(300, width - 32) / 2, 113, 0xFFCCCCCC);
        graphics.text(font, "Placeholders: ${item}, ${enchantment}, etc.", 12, 145, 0xFFAAAAAA);
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 70, 0xFFFF7777);
    }
}
