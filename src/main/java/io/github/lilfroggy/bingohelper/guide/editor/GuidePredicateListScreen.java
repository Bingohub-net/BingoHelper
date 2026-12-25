package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.PlayerUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

final class GuidePredicateListScreen extends Screen {
    private final Screen parent;
    private final JsonObject step;
    private final String property;
    private final List<String> keys;
    private final Map<String, EditBox> widgets = new LinkedHashMap<>();
    private int selected = -1;
    private int offset;
    private int fieldOffset;
    private String status = "";

    GuidePredicateListScreen(Screen parent, JsonObject step, String property) {
        super(Component.literal(property.equals("outlineEntities") ? "Entity outline predicates" : "Highlighted slot predicates"));
        this.parent = parent;
        this.step = step;
        this.property = property;
        this.keys = property.equals("outlineEntities")
            ? List.of("line", "type", "position", "skin")
            : List.of("guiName", "slotIndex", "skyblockId", "has", "doesntHave", "playerInv", "highlightColor");
        if (array().size() > 0) selected = 0;
    }

    private void togglePlayerInventory() {
        if (selected < 0 || selected >= array().size()) return;
        if (!saveCurrent()) return;
        JsonObject entry = array().get(selected).getAsJsonObject();
        entry.addProperty("playerInv", !entry.has("playerInv") || !entry.get("playerInv").getAsBoolean());
        rebuild();
    }

    private JsonArray array() {
        if (!step.has(property) || !step.get(property).isJsonArray()) return new JsonArray();
        return step.getAsJsonArray(property);
    }

    @Override
    protected void init() {
        widgets.clear();
        int listWidth = Math.max(130, Math.min(205, width / 4));
        int x = listWidth + 34;
        int inputWidth = Math.max(130, Math.min(340, width - x - 20));
        int y = 76;
        for (int i = fieldOffset; i < Math.min(keys.size(), fieldOffset + visibleFields()); i++) {
            String key = keys.get(i);
            if (key.equals("playerInv")) {
                boolean value = selected >= 0 && selected < array().size() &&
                    array().get(selected).getAsJsonObject().has(key) &&
                    array().get(selected).getAsJsonObject().get(key).getAsBoolean();
                addRenderableWidget(Button.builder(Component.literal("Player inventory only: " + (value ? "On" : "Off")),
                    button -> togglePlayerInventory()).bounds(x, y + (i - fieldOffset) * 44 + 15, inputWidth, 20).build());
                continue;
            }
            EditBox box = new EditBox(font, x, y + (i - fieldOffset) * 44 + 15, inputWidth, 20, Component.literal(key));
            box.setMaxLength(1024);
            box.setValue(read(key));
            widgets.put(key, box);
            addRenderableWidget(box);
        }
        addRenderableWidget(Button.builder(Component.literal("Add"), button -> add())
            .bounds(8, height - 31, 52, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Remove"), button -> remove())
            .bounds(64, height - 31, 62, 20).build());
        if (property.equals("outlineEntities")) {
            addRenderableWidget(Button.builder(Component.literal("Capture Target"), button -> captureEntity())
                .bounds(132, height - 31, 88, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - 80, height - 31, 72, 20).build());
    }

    private int visibleFields() {
        return Math.max(1, (height - 160) / 44);
    }

    private String read(String key) {
        if (selected < 0 || selected >= array().size()) return key.equals("line") ? "NEAREST" : "";
        JsonObject entry = array().get(selected).getAsJsonObject();
        var value = entry.get(key);
        if (value == null) return "";
        if (value.isJsonArray()) {
            List<String> values = new ArrayList<>();
            for (var item : value.getAsJsonArray()) values.add(item.getAsString());
            return String.join(", ", values);
        }
        return value.getAsString();
    }

    private boolean saveCurrent() {
        if (selected < 0 || selected >= array().size()) return true;
        try {
            JsonObject entry = array().get(selected).getAsJsonObject();
            for (String key : keys) {
                if (key.equals("playerInv")) continue;
                String value = widgets.get(key).getValue().trim();
                if (value.isBlank()) {
                    entry.remove(key);
                    continue;
                }
                switch (key) {
                    case "slotIndex" -> entry.addProperty(key, Integer.parseInt(value));
                    case "playerInv" -> {
                        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
                            throw new IllegalArgumentException("Player inventory must be true or false.");
                        }
                        entry.addProperty(key, Boolean.parseBoolean(value));
                    }
                    case "has", "doesntHave" -> entry.add(key, strings(value));
                    case "position" -> {
                        String[] coordinates = value.split(",");
                        if (coordinates.length != 3) throw new IllegalArgumentException("Position requires X,Y,Z.");
                        JsonArray pos = new JsonArray();
                        for (String coordinate : coordinates) pos.add(Double.parseDouble(coordinate.trim()));
                        entry.add(key, pos);
                    }
                    default -> entry.addProperty(key, value);
                }
            }
            status = "";
            return true;
        } catch (NumberFormatException exception) {
            status = "Slot index must be a whole number; coordinates must be numbers.";
            return false;
        } catch (IllegalArgumentException exception) {
            status = exception.getMessage();
            return false;
        }
    }

    private void add() {
        if (!saveCurrent()) return;
        JsonObject entry = new JsonObject();
        if (property.equals("outlineEntities")) entry.addProperty("line", "NEAREST");
        else entry.addProperty("playerInv", false);
        array().add(entry);
        step.add(property, array());
        selected = array().size() - 1;
        rebuild();
    }

    private void remove() {
        if (selected < 0 || selected >= array().size()) return;
        array().remove(selected);
        if (array().isEmpty()) step.remove(property);
        selected = array().isEmpty() ? -1 : Math.min(selected, array().size() - 1);
        rebuild();
    }

    private void captureEntity() {
        HitResult hit = Client.MINECRAFT.hitResult;
        if (!(hit instanceof EntityHitResult entityHit)) {
            status = "Look at an entity first.";
            return;
        }
        if (!saveCurrent()) return;
        if (selected < 0 || selected >= array().size()) add();
        if (selected < 0) return;
        var entity = entityHit.getEntity();
        JsonObject entry = array().get(selected).getAsJsonObject();
        entry.addProperty("line", "NEAREST");
        entry.addProperty("type", entity.getType().getDescription().getString());
        JsonArray position = new JsonArray();
        position.add(entity.getX());
        position.add(entity.getY());
        position.add(entity.getZ());
        entry.add("position", position);
        if (entity instanceof AbstractClientPlayer player) {
            String skin = PlayerUtils.getSkin(player);
            if (!skin.isBlank()) entry.addProperty("skin", skin);
            else entry.remove("skin");
        } else {
            entry.remove("skin");
        }
        status = "Captured supported entity type and exact position" +
            (entry.has("skin") ? " and player skin." : ".");
        rebuild();
    }

    private void finish() {
        if (!saveCurrent()) return;
        Client.MINECRAFT.setScreenAndShow(parent);
        if (parent instanceof GuideAdvancedScreen advanced) advanced.rebuild();
    }

    @Override
    public void onClose() {
        finish();
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int listWidth = Math.max(130, Math.min(205, width / 4));
        int visible = Math.max(1, (height - 110) / 28);
        if (event.button() == 0 && event.x() >= 12 && event.x() < listWidth + 12 && event.y() >= 62 &&
            event.y() < 62 + visible * 28) {
            int index = (int) ((event.y() - 62) / 28) + offset;
            if (index >= 0 && index < array().size() && saveCurrent()) {
                selected = index;
                rebuild();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int listWidth = Math.max(130, Math.min(205, width / 4));
        if (x >= listWidth + 34) {
            int next = Math.max(0, Math.min(keys.size() - visibleFields(),
                fieldOffset - (int) Math.signum(scrollY)));
            if (next != fieldOffset) {
                fieldOffset = next;
                rebuild();
            }
            return true;
        }
        int visible = Math.max(1, (height - 110) / 28);
        offset = Math.max(0, Math.min(offset - (int) Math.signum(scrollY), Math.max(0, array().size() - visible)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, property.equals("outlineEntities") ? "Entity outlines" : "Highlighted slots",
            width / 2, 20, 0xFFFFFFFF);
        int listWidth = Math.max(130, Math.min(205, width / 4));
        int visible = Math.max(1, (height - 110) / 28);
        for (int i = 0; i < visible && i + offset < array().size(); i++) {
            int index = i + offset;
            int y = 62 + i * 28;
            graphics.fill(12, y, 12 + listWidth, y + 24, index == selected ? 0xFF496C9D : 0xFF282828);
            graphics.text(font, (index + 1) + ". " + predicateName(array().get(index).getAsJsonObject()),
                17, y + 7, 0xFFFFFFFF);
        }
        int x = listWidth + 34;
        for (int i = fieldOffset; i < Math.min(keys.size(), fieldOffset + visibleFields()); i++) {
            if (!keys.get(i).equals("playerInv")) {
                graphics.text(font, label(keys.get(i), width < 430), x, 76 + (i - fieldOffset) * 44, 0xFFE0E0E0);
            }
        }
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 52, 0xFF88FF88);
    }

    private static String predicateName(JsonObject entry) {
        if (entry.has("type")) return entry.get("type").getAsString();
        if (entry.has("guiName")) return entry.get("guiName").getAsString();
        if (entry.has("skyblockId")) return entry.get("skyblockId").getAsString();
        return "Predicate";
    }

    private static String label(String key, boolean compact) {
        return switch (key) {
            case "line" -> compact ? "Line style" : "Entity line style (NONE, NEAREST, ALL)";
            case "type" -> compact ? "Entity type" : "Entity type name";
            case "position" -> compact ? "Position X,Y,Z" : "Exact entity position X,Y,Z";
            case "skin" -> compact ? "Player skin" : "Player skin texture value";
            case "guiName" -> compact ? "Menu title prefix" : "Menu title prefix";
            case "slotIndex" -> compact ? "Container slot" : "Container slot index";
            case "skyblockId" -> "SkyBlock item ID";
            case "has" -> compact ? "Must match text (comma-separated)" : "All text must appear in item name or lore (comma-separated)";
            case "doesntHave" -> compact ? "Must not match text" : "No text may appear in item lore (comma-separated)";
            case "playerInv" -> compact ? "Player inventory only" : "Player inventory only (true/false)";
            case "highlightColor" -> compact ? "Highlight color" : "Highlight color (#RRGGBB)";
            default -> key;
        };
    }

    private static JsonArray strings(String value) {
        JsonArray result = new JsonArray();
        for (String part : value.split(",")) if (!part.isBlank()) result.add(part.trim());
        return result;
    }
}
