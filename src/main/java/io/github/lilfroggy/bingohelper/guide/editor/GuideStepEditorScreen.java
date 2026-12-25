package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import io.github.lilfroggy.bingohelper.Client;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideStepEditorScreen extends Screen {
    private final GuideEditorScreen parent;
    private final Screen parentScreen;
    private final GuideDraft draft;
    private final int stepIndex;
    private final JsonObject step;
    private final List<Field> fields;
    private final Runnable afterSave;
    private final Map<String, EditBox> inputs = new LinkedHashMap<>();
    private final Set<String> unreadableFields = new HashSet<>();
    private String status = "";
    private int scroll;

    GuideStepEditorScreen(GuideEditorScreen parent, GuideDraft draft, int stepIndex) {
        super(Component.literal("Edit Guide Step"));
        this.parent = parent;
        this.parentScreen = parent;
        this.draft = draft;
        this.stepIndex = stepIndex;
        this.step = draft.step(stepIndex);
        this.fields = createFields();
        this.afterSave = parent::rebuild;
    }

    GuideStepEditorScreen(Screen parent, JsonObject step, Runnable afterSave) {
        super(Component.literal("Edit prerequisite step"));
        this.parent = null;
        this.parentScreen = parent;
        this.draft = null;
        this.stepIndex = -1;
        this.step = step;
        this.fields = createFields();
        this.afterSave = afterSave;
    }

    @Override
    protected void init() {
        inputs.clear();
        unreadableFields.clear();
        int fieldWidth = Math.max(100, Math.min(390, width - 190));
        int labelX = Math.max(24, width / 2 - fieldWidth / 2);
        int inputX = labelX;
        int inputY = 76;
        int rowHeight = 48;
        int visible = Math.max(1, (height - 150) / rowHeight);
        int end = Math.min(fields.size(), scroll + visible);
        for (int i = scroll; i < end; i++) {
            Field field = fields.get(i);
            int rowY = inputY + (i - scroll) * rowHeight;
            if (field.kind == Kind.BOOLEAN) {
                boolean value = step.has(field.key) && step.get(field.key).getAsBoolean();
                addRenderableWidget(Button.builder(Component.literal(field.label + ": " + (value ? "On" : "Off")), button -> {
                    step.addProperty(field.key, !step.has(field.key) || !step.get(field.key).getAsBoolean());
                    rebuild();
                }).bounds(inputX, rowY + 16, fieldWidth, 20).build());
            } else {
                EditBox input = new EditBox(font, inputX, rowY + 16, fieldWidth, 20, Component.literal(field.label));
                input.setMaxLength(2048);
                input.setValue(display(field));
                inputs.put(field.key, input);
                addRenderableWidget(input);
            }
        }
        if (!unreadableFields.isEmpty()) {
            status = "Unexpected saved field format; unchanged values will be preserved.";
        }

        int bottomY = height - 31;
        boolean compact = width < 480;
        addRenderableWidget(Button.builder(Component.literal("Waypoint…"), button -> {
            if (commit()) Client.MINECRAFT.setScreenAndShow(new GuideWaypointScreen(this, step, stepIndex));
        }).bounds(8, bottomY, compact ? 64 : 92, 20).build());
        addRenderableWidget(Button.builder(Component.literal(compact ? "Advanced" : "Advanced…"), button -> {
            if (commit()) Client.MINECRAFT.setScreenAndShow(new GuideAdvancedScreen(this, step));
        }).bounds(compact ? 76 : 106, bottomY, compact ? 64 : 96, 20).build());
        if (step.has("type") && (step.get("type").getAsString().equals("enchant") ||
            step.get("type").getAsString().equals("reforge"))) {
            addRenderableWidget(Button.builder(Component.literal(compact ? "Items" : "Item requirements…"), button -> {
                if (commit()) Client.MINECRAFT.setScreenAndShow(new GuideItemRequirementScreen(this, step));
            }).bounds(compact ? 144 : 206, bottomY, compact ? 64 : 124, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - (compact ? 80 : 104), bottomY, compact ? 72 : 96, 20).build());
    }

    private List<Field> createFields() {
        List<Field> result = new ArrayList<>();
        result.add(new Field("instruction", "Instruction", Kind.STRING, false));
        result.add(new Field("command", "Command to show (optional)", Kind.STRING, true));
        result.add(new Field("navTo", "Navigate to (optional)", Kind.STRING, true));
        GuideStepType type = GuideStepType.fromId(step.has("type") ? step.get("type").getAsString() : "");
        if (type != null) {
            for (String property : type.properties) {
                if (result.stream().anyMatch(field -> field.key.equals(property))) continue;
                result.add(new Field(property, friendly(property, type), kindFor(property, type), false));
            }
        }
        return result;
    }

    private static Kind kindFor(String property, GuideStepType type) {
        if (property.equals("playerInv")) return Kind.BOOLEAN;
        if (property.equals("level") && type.id.equals("skill")) return Kind.NUMBER;
        if (property.equals("slotIndex") || property.equals("fromLevel") || property.equals("toLevel") || property.equals("level")) return Kind.INTEGER;
        if (property.equals("items") && (type.id.equals("buy") || type.id.equals("has") || type.id.equals("supercraft"))) return Kind.INTEGER_MAP;
        if (property.equals("items") && (type.id.equals("enchant") || type.id.equals("reforge"))) return Kind.LIST_MAP;
        if (property.equals("items") || property.equals("mobTypes") || property.equals("has") || property.equals("doesntHave")) return Kind.STRING_LIST;
        return Kind.STRING;
    }

    private String display(Field field) {
        JsonElement element = step.get(field.key);
        if (element == null || element.isJsonNull()) return "";
        try {
            return switch (field.kind) {
                case STRING_LIST -> {
                    List<String> values = new ArrayList<>();
                    for (JsonElement value : element.getAsJsonArray()) values.add(value.getAsString());
                    yield String.join(", ", values);
                }
                case INTEGER_MAP -> {
                    List<String> pairs = new ArrayList<>();
                    for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                        pairs.add(entry.getKey() + "=" + entry.getValue().getAsString());
                    }
                    yield String.join("; ", pairs);
                }
                case LIST_MAP -> {
                    List<String> pairs = new ArrayList<>();
                    for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                        List<String> values = new ArrayList<>();
                        for (JsonElement value : entry.getValue().getAsJsonArray()) values.add(value.getAsString());
                        pairs.add(entry.getKey() + "=" + String.join(",", values));
                    }
                    yield String.join("; ", pairs);
                }
                default -> element.getAsString();
            };
        } catch (RuntimeException exception) {
            unreadableFields.add(field.key);
            return element.toString();
        }
    }

    private boolean commit() {
        try {
            for (Field field : fields) {
                EditBox input = inputs.get(field.key);
                if (input == null) continue;
                String value = input.getValue().trim();
                JsonElement original = step.get(field.key);
                if (unreadableFields.contains(field.key) && original != null && value.equals(original.toString())) continue;
                if (value.isEmpty() && field.optional) {
                    step.remove(field.key);
                    continue;
                }
                step.add(field.key, convert(field, value));
            }
            status = "";
            return true;
        } catch (IllegalArgumentException exception) {
            status = exception.getMessage();
            return false;
        }
    }

    private static JsonElement convert(Field field, String value) {
        try {
            return switch (field.kind) {
                case STRING -> new JsonPrimitive(value);
                case INTEGER -> new JsonPrimitive(Integer.parseInt(value));
                case NUMBER -> {
                    double number = Double.parseDouble(value);
                    if (!Double.isFinite(number)) throw new IllegalArgumentException(field.label + " must be a finite number.");
                    yield new JsonPrimitive(number);
                }
                case BOOLEAN -> new JsonPrimitive(Boolean.parseBoolean(value));
                case STRING_LIST -> stringArray(value);
                case INTEGER_MAP -> integerMap(value, field.label);
                case LIST_MAP -> listMap(value, field.label);
            };
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(field.label + " must contain a valid number.");
        }
    }

    private static JsonArray stringArray(String value) {
        JsonArray array = new JsonArray();
        for (String part : value.split(",")) {
            String item = part.trim();
            if (!item.isEmpty()) array.add(item);
        }
        return array;
    }

    private static JsonObject integerMap(String value, String label) {
        JsonObject object = new JsonObject();
        for (String pair : value.split(";")) {
            if (pair.isBlank()) continue;
            String[] parts = pair.split("=", 2);
            if (parts.length != 2 || parts[0].isBlank()) {
                throw new IllegalArgumentException(label + " uses ID=quantity pairs separated by semicolons.");
            }
            object.addProperty(parts[0].trim(), Integer.parseInt(parts[1].trim()));
        }
        return object;
    }

    private static JsonObject listMap(String value, String label) {
        JsonObject object = new JsonObject();
        for (String pair : value.split(";")) {
            if (pair.isBlank()) continue;
            String[] parts = pair.split("=", 2);
            if (parts.length != 2 || parts[0].isBlank()) {
                throw new IllegalArgumentException(label + " uses ID=value1,value2 pairs separated by semicolons.");
            }
            object.add(parts[0].trim(), stringArray(parts[1]));
        }
        return object;
    }

    private void finish() {
        if (!commit()) return;
        if (draft != null) draft.discardLastCheckpointIfUnchanged();
        afterSave.run();
        Client.MINECRAFT.setScreenAndShow(parentScreen);
    }

    @Override
    public void onClose() {
        finish();
    }

    void rebuild() {
        clearWidgets();
        init();
    }

    void waypointRemoved(int index) {
        if (parent != null && draft != null && stepIndex >= 0) {
            parent.waypointRemoved(draft.stepId(stepIndex), index);
        }
    }

    private static String friendly(String key, GuideStepType type) {
        return switch (key) {
            case "guiName" -> "Menu title (prefix)";
            case "slotIndex" -> "Container slot index";
            case "skyblockId" -> "SkyBlock item ID (optional)";
            case "has" -> "Text that must appear in item name or lore (comma-separated)";
            case "doesntHave" -> "Text that must not appear in item lore (comma-separated)";
            case "playerInv" -> "Match player inventory only (true/false)";
            case "items" -> {
                if (type.id.equals("sell") || type.id.equals("store") || type.id.equals("retrieve")) {
                    yield "Item IDs (comma-separated)";
                }
                if (type.id.equals("enchant") || type.id.equals("reforge")) {
                    yield "Item ID=enchantment names; separate entries with semicolons";
                }
                yield "Item ID=quantity; separate entries with semicolons";
            }
            case "mobTypes" -> "Mob type IDs (comma-separated)";
            case "fromLevel" -> "Current minion level";
            case "toLevel" -> "Required minion level";
            case "level" -> type.id.equals("skill") ? "Required skill level (can be decimal)" : "Required level";
            default -> Character.toUpperCase(key.charAt(0)) + key.substring(1);
        };
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 150) / 48);
        int max = Math.max(0, fields.size() - visible);
        int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        if (next != scroll && commit()) {
            scroll = next;
            clearWidgets();
            init();
        }
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Edit Step " + (stepIndex + 1), width / 2, 26, 0xFFFFFFFF);
        graphics.centeredText(font, "Use commas for lists; use ID=value pairs separated by semicolons for maps.",
            width / 2, 45, 0xFFAAAAAA);
        for (int i = scroll; i < Math.min(fields.size(), scroll + Math.max(1, (height - 150) / 48)); i++) {
            Field field = fields.get(i);
            graphics.text(font, field.label, Math.max(24, width / 2 - Math.min(390, width - 190) / 2),
                76 + (i - scroll) * 48, 0xFFE0E0E0);
        }
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 52, 0xFFFF7777);
    }

    private enum Kind { STRING, INTEGER, NUMBER, BOOLEAN, STRING_LIST, INTEGER_MAP, LIST_MAP }
    private record Field(String key, String label, Kind kind, boolean optional) {}
}
