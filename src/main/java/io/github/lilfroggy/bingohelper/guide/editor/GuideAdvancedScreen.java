package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideAdvancedScreen extends Screen {
    private static final List<Input> INPUTS = List.of(
        new Input("bingoRanks", "Bingo ranks (comma-separated)", false),
        new Input("effectiveIn", "Async: effectiveIn (relative steps)", true),
        new Input("effectiveAt", "Async: effectiveAt (absolute step index)", true),
        new Input("entityType", "Async entity: entity type", true),
        new Input("entityLine", "Async entity: line (NONE, NEAREST, ALL)", true),
        new Input("entityPosition", "Async entity: position X,Y,Z (optional)", true),
        new Input("entitySkin", "Async entity: player skin ID (optional)", true),
        new Input("dwarvenEvent", "Async requirement: Dwarven event", true),
        new Input("skyblockLevel", "Async requirement: SkyBlock level", true),
        new Input("waitSeconds", "Async requirement: wait seconds", true)
    );

    private final Screen parent;
    private final JsonObject step;
    private final Map<String, EditBox> widgets = new LinkedHashMap<>();
    private String status = "";
    private int scroll;

    GuideAdvancedScreen(Screen parent, JsonObject step) {
        super(Component.literal("Advanced step settings"));
        this.parent = parent;
        this.step = step;
    }

    @Override
    protected void init() {
        widgets.clear();
        int visible = Math.max(1, (height - 180) / 42);
        int inputWidth = Math.min(380, width - 48);
        int inputX = (width - inputWidth) / 2;
        for (int i = scroll; i < Math.min(INPUTS.size(), scroll + visible); i++) {
            Input info = INPUTS.get(i);
            EditBox box = new EditBox(font, inputX, 62 + (i - scroll) * 42 + 15, inputWidth, 20, Component.literal(info.label));
            box.setMaxLength(1024);
            box.setValue(read(info.key));
            widgets.put(info.key, box);
            addRenderableWidget(box);
        }

        int y = height - 90;
        int groupWidth = Math.min(width - 16, 380);
        int buttonWidth = (groupWidth - 8) / 3;
        int startX = (width - groupWidth) / 2;
        String outlinesLabel = width < 430 ? "Outlines" : "Entity outlines…";
        String slotsLabel = width < 430 ? "Slots" : "Highlighted slots…";
        String prerequisitesLabel = width < 430 ? "Prerequisites" : "Prerequisites…";
        addRenderableWidget(Button.builder(Component.literal(outlinesLabel), button -> {
            if (commit()) Client.MINECRAFT.setScreenAndShow(new GuidePredicateListScreen(this, step, "outlineEntities"));
        }).bounds(startX, y, buttonWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal(slotsLabel), button -> {
            if (commit()) Client.MINECRAFT.setScreenAndShow(new GuidePredicateListScreen(this, step, "highlightSlots"));
        }).bounds(startX + buttonWidth + 4, y, buttonWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal(prerequisitesLabel), button -> {
            if (commit()) Client.MINECRAFT.setScreenAndShow(new GuidePrerequisitesScreen(this, step));
        }).bounds(startX + (buttonWidth + 4) * 2, y, buttonWidth, 22).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - 104, height - 31, 96, 20).build());
    }

    private String read(String key) {
        return switch (key) {
            case "bingoRanks" -> arrayString(step.get("bingoRanks"));
            case "effectiveIn" -> asyncValue("effectiveIn");
            case "effectiveAt" -> asyncValue("effectiveAt");
            case "entityType" -> requirementEntityValue("type");
            case "entityLine" -> requirementEntityValue("line");
            case "entityPosition" -> arrayString(requirementEntityValueElement("position"));
            case "entitySkin" -> requirementEntityValue("skin");
            default -> requirementValue(key);
        };
    }

    private String asyncValue(String key) {
        JsonObject async = object(step.get("async"));
        return string(async == null ? null : async.get(key));
    }

    private String requirementValue(String key) {
        JsonObject requirements = requirements();
        return string(requirements == null ? null : requirements.get(key));
    }

    private String requirementEntityValue(String key) {
        JsonObject entity = entityRequirement();
        return string(entity == null ? null : entity.get(key));
    }

    private com.google.gson.JsonElement requirementEntityValueElement(String key) {
        JsonObject entity = entityRequirement();
        return entity == null ? null : entity.get(key);
    }

    private JsonObject entityRequirement() {
        JsonObject requirements = requirements();
        return requirements == null ? null : object(requirements.get("entity"));
    }

    private JsonObject requirements() {
        JsonObject async = object(step.get("async"));
        return async == null ? null : object(async.get("requirements"));
    }

    private boolean commit() {
        try {
            for (Input input : INPUTS) {
                EditBox widget = widgets.get(input.key);
                if (widget != null) write(input.key, widget.getValue().trim());
            }
            cleanupAsync();
            status = "";
            return true;
        } catch (IllegalArgumentException exception) {
            status = exception.getMessage();
            return false;
        }
    }

    private void write(String key, String value) {
        if (key.equals("bingoRanks")) {
            if (value.isBlank()) {
                step.remove(key);
                return;
            }
            JsonArray ranks = new JsonArray();
            for (String part : value.split(",")) {
                if (!part.isBlank()) ranks.add(Integer.parseInt(part.trim()));
            }
            step.add(key, ranks);
            return;
        }

        JsonObject async = object(step.get("async"));
        if (async == null) {
            if (value.isBlank()) return;
            async = new JsonObject();
            step.add("async", async);
        }

        if (key.equals("effectiveIn") || key.equals("effectiveAt")) {
            if (value.isBlank()) async.remove(key);
            else async.addProperty(key, Integer.parseInt(value));
            return;
        }

        JsonObject requirements = object(async.get("requirements"));
        boolean entityField = key.startsWith("entity");
        if (entityField) {
            if (requirements == null) {
                if (value.isBlank()) return;
                requirements = new JsonObject();
                async.add("requirements", requirements);
            }
            JsonObject entity = object(requirements.get("entity"));
            if (entity == null) {
                if (value.isBlank()) return;
                entity = new JsonObject();
                requirements.add("entity", entity);
            }
            String property = switch (key) {
                case "entityType" -> "type";
                case "entityLine" -> "line";
                case "entityPosition" -> "position";
                default -> "skin";
            };
            if (value.isBlank()) {
                entity.remove(property);
            } else if (property.equals("position")) {
                String[] coordinates = value.split(",");
                if (coordinates.length != 3) throw new IllegalArgumentException("Entity position requires X,Y,Z.");
                JsonArray position = new JsonArray();
                for (String coordinate : coordinates) position.add(Double.parseDouble(coordinate.trim()));
                entity.add(property, position);
            } else {
                entity.addProperty(property, value);
            }
            if (entity.size() == 0) requirements.remove("entity");
            return;
        }

        if (requirements == null) {
            if (value.isBlank()) return;
            requirements = new JsonObject();
            async.add("requirements", requirements);
        }
        if (value.isBlank()) requirements.remove(key);
        else requirements.addProperty(key, Integer.parseInt(value));
    }

    private void cleanupAsync() {
        JsonObject async = object(step.get("async"));
        if (async == null) return;
        JsonObject requirements = object(async.get("requirements"));
        if (requirements != null && requirements.size() == 0) async.remove("requirements");
        if (async.size() == 0) step.remove("async");
    }

    private void finish() {
        if (!commit()) return;
        Client.MINECRAFT.setScreenAndShow(parent);
        if (parent instanceof GuideEditorScreen editor) editor.rebuild();
        if (parent instanceof GuideStepEditorScreen editor) editor.rebuild();
    }

    @Override
    public void onClose() {
        finish();
    }

    void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 180) / 42);
        int next = Math.max(0, Math.min(INPUTS.size() - visible, scroll - (int) Math.signum(scrollY)));
        if (next != scroll && commit()) {
            scroll = next;
            rebuild();
        }
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Advanced properties", width / 2, 22, 0xFFFFFFFF);
        graphics.drawCenteredString(font, "effectiveIn is relative; effectiveAt is an absolute guide step. They are exclusive.", width / 2,
            40, 0xFFFFCC55);
        for (int i = scroll; i < Math.min(INPUTS.size(), scroll + Math.max(1, (height - 180) / 42)); i++) {
            graphics.drawString(font, INPUTS.get(i).label, Math.max(24, width / 2 - Math.min(380, width - 48) / 2),
                62 + (i - scroll) * 42, 0xFFE0E0E0);
        }
        graphics.drawString(font, "Requirements combine together: entity, Dwarven event, SkyBlock level and wait time.",
            12, height - 57, 0xFFAAAAAA);
        if (!status.isBlank()) graphics.drawCenteredString(font, status, width / 2, height - 38, 0xFFFF7777);
    }

    private static JsonObject object(com.google.gson.JsonElement element) {
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static String string(com.google.gson.JsonElement element) {
        if (element == null || element.isJsonNull()) return "";
        if (element.isJsonArray()) return arrayString(element);
        return element.getAsString();
    }

    private static String arrayString(com.google.gson.JsonElement element) {
        if (element == null || !element.isJsonArray()) return "";
        List<String> values = new ArrayList<>();
        for (var value : element.getAsJsonArray()) values.add(value.getAsString());
        return String.join(", ", values);
    }

    private record Input(String key, String label, boolean optional) {}
}
