package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.PlayerUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.network.chat.Component;

final class PlaceScreen extends Screen {
    private final Screen parent;
    private final GuideEditorScreen editor;
    private JsonArray places = new JsonArray();
    private List<Integer> visiblePlaces = List.of();
    private EditBox searchField;
    private EditBox nameField;
    private EditBox islandField;
    private EditBox npcField;
    private EditBox navTargetField;
    private EditBox entityTypeField;
    private EditBox skinIdField;
    private EditBox xField;
    private EditBox yField;
    private EditBox zField;
    private EditBox notesField;
    private String search = "";
    private String status = "";
    private int selected = -1;
    private int offset;
    private boolean dirty;

    PlaceScreen(Screen parent, GuideEditorScreen editor) {
        super(Component.literal("BingoHelper Places"));
        this.parent = parent;
        this.editor = editor;
        reload();
    }

    private static void setOptional(JsonObject object, String key, String value) {
        if (value.isBlank()) object.remove(key);
        else object.addProperty(key, value);
    }

    @Override
    protected void init() {
        labels.clear();
        int listWidth = Math.max(160, Math.min(240, width / 3));
        searchField = new EditBox(font, 12, 38, listWidth, 20, Component.literal("Search places"));
        searchField.setMaxLength(100);
        searchField.setValue(search);
        searchField.setResponder(value -> {
            search = value;
            offset = 0;
            rebuild();
        });
        addRenderableWidget(searchField);
        setInitialFocus(searchField);
        filterPlaces();

        int visibleRows = Math.max(1, (height - 180) / 24);
        for (int row = 0; row < visibleRows && row + offset < visiblePlaces.size(); row++) {
            int placeIndex = visiblePlaces.get(row + offset);
            JsonObject place = places.get(placeIndex).getAsJsonObject();
            String name = text(place, "name", "Unnamed");
            String island = text(place, "island", "Unknown island");
            String source = text(place, "source", "unknown");
            int index = placeIndex;
            addRenderableWidget(Button.builder(Component.literal(shorten(name + " · " + island + " · " + source,
                Math.max(14, listWidth / 6))), button -> select(index))
                .bounds(12, 64 + row * 24, listWidth, 20).build());
        }

        int formX = 24 + listWidth;
        int formWidth = Math.max(120, width - formX - 16);
        nameField = input(formX, 62, formWidth, "Place name", selectedValue("name"));
        islandField = input(formX, 96, formWidth, "Island", selectedValue("island"));
        npcField = input(formX, 130, formWidth, "NPC (optional)", selectedValue("npc"));
        navTargetField = input(formX, 164, formWidth, "SkyHanni target (optional)", selectedValue("navTarget"));
        int coordinateWidth = Math.max(36, (formWidth - 8) / 3);
        xField = input(formX, 202, coordinateWidth, "X", selectedValue("x"));
        yField = input(formX + coordinateWidth + 4, 202, coordinateWidth, "Y", selectedValue("y"));
        zField = input(formX + (coordinateWidth + 4) * 2, 202, coordinateWidth, "Z", selectedValue("z"));
        entityTypeField = input(formX, 240, formWidth, "Runtime entity type (optional)", selectedValue("entityType"));
        skinIdField = input(formX, 274, formWidth, "Player skin texture (optional)", selectedValue("skinId"));
        skinIdField.setMaxLength(8192);
        notesField = input(formX, 308, formWidth, "Notes", selectedValue("notes"));
        for (EditBox box : List.of(nameField, islandField, npcField, navTargetField, entityTypeField,
            skinIdField, xField, yField, zField, notesField)) {
            box.setResponder(value -> dirty = true);
        }

        int row1 = height - 58;
        addButton("New", 12, row1, 50, this::newPlace);
        addButton("Capture Position", 66, row1, 86, this::capturePosition);
        addButton("Save Place", 156, row1, 76, this::savePlace);
        addButton("Update Data", Math.min(236, width - 84), row1, Math.min(80, width - Math.min(236, width - 84) - 8),
            this::updateData);
        addButton("Delete", 12, height - 31, 56, this::deletePlace);
        if (editor != null && width >= 400) {
            addButton("Capture Targeted Entity", width - 308, height - 31, 106, this::captureEntity);
        }
        if (editor != null) addButton("Apply to Step", width - 192, height - 31, 100, this::applyToStep);
        addButton("Done", width - 86, height - 31, 78, () -> Client.MINECRAFT.setScreenAndShow(parent));
    }

    private EditBox input(int x, int y, int inputWidth, String label, String value) {
        graphicsLabel(label, x, y - 12);
        EditBox box = new EditBox(font, x, y, inputWidth, 20, Component.literal(label));
        box.setMaxLength(512);
        box.setValue(value);
        addRenderableWidget(box);
        return box;
    }

    private void graphicsLabel(String label, int x, int y) {
        labels.add(new Label(label, x, y));
    }

    private final List<Label> labels = new ArrayList<>();

    private void addButton(String label, int x, int y, int buttonWidth, Runnable action) {
        if (buttonWidth < 40) return;
        addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
            .bounds(x, y, buttonWidth, 20).build());
    }

    private String selectedValue(String key) {
        if (selected < 0 || selected >= places.size()) return "";
        JsonObject place = places.get(selected).getAsJsonObject();
        if (!place.has(key) || place.get(key).isJsonNull()) return "";
        return place.get(key).getAsString();
    }

    private void select(int index) {
        if (dirty) {
            status = "Save or close this place before selecting another.";
            return;
        }
        selected = index;
        rebuild();
    }

    private void newPlace() {
        if (dirty) { status = "Save or close the current edits before starting a new place."; return; }
        selected = -1;
        dirty = false;
        status = "Enter the place details, then save.";
        rebuild();
    }

    private void capturePosition() {
        if (Client.MINECRAFT.player == null) { status = "Join a world before capturing your position."; return; }
        xField.setValue(Double.toString(Client.MINECRAFT.player.getX()));
        yField.setValue(Double.toString(Client.MINECRAFT.player.getY()));
        zField.setValue(Double.toString(Client.MINECRAFT.player.getZ()));
        dirty = true;
        status = "Captured the player's current coordinates.";
    }

    private void captureEntity() {
        if (!(Client.MINECRAFT.hitResult instanceof EntityHitResult hit)) {
            status = "Look at an entity first.";
            return;
        }
        var entity = hit.getEntity();
        xField.setValue(Double.toString(entity.getX()));
        yField.setValue(Double.toString(entity.getY()));
        zField.setValue(Double.toString(entity.getZ()));
        entityTypeField.setValue(entity.getType().getDescription().getString());
        skinIdField.setValue(entity instanceof AbstractClientPlayer player ? PlayerUtils.getSkin(player) : "");
        dirty = true;
        status = "Captured entity type and position" +
            (skinIdField.getValue().isBlank() ? "." : " and player skin texture.");
    }

    private void savePlace() {
        String name = nameField.getValue().trim();
        String island = islandField.getValue().trim();
        if (name.isBlank() || island.isBlank()) { status = "Name and island are required."; return; }
        try {
            double x = coordinate(xField.getValue(), "X");
            double y = coordinate(yField.getValue(), "Y");
            double z = coordinate(zField.getValue(), "Z");
            JsonObject place;
            if (selected >= 0 && text(places.get(selected).getAsJsonObject(), "source", "").equals("manual")) {
                place = places.get(selected).getAsJsonObject().deepCopy();
                place.addProperty("name", name);
                place.addProperty("island", island);
                place.addProperty("x", x);
                place.addProperty("y", y);
                place.addProperty("z", z);
                place.addProperty("npc", npcField.getValue().trim());
                place.addProperty("navTarget", navTargetField.getValue().trim());
                setOptional(place, "entityType", entityTypeField.getValue().trim());
                setOptional(place, "skinId", skinIdField.getValue().trim());
                place.addProperty("notes", notesField.getValue().trim());
                place.addProperty("updatedAt", System.currentTimeMillis());
            } else {
                place = PlaceCatalogStore.createManual(name, island, x, y, z,
                    navTargetField.getValue().trim(), npcField.getValue().trim(), notesField.getValue().trim(),
                    entityTypeField.getValue().trim(), skinIdField.getValue().trim());
            }
            PlaceCatalogStore.upsert(places, place);
            PlaceCatalogStore.save(places);
            if (editor != null) editor.refreshPlaceReferences(places);
            selected = findId(place.get("id").getAsString());
            dirty = false;
            status = "Saved custom place. Imported records remain unchanged.";
            rebuild();
        } catch (NumberFormatException | IOException exception) {
            status = exception.getMessage() == null ? "Coordinates must be finite numbers." : exception.getMessage();
        }
    }

    private void deletePlace() {
        if (selected < 0 || selected >= places.size()) { status = "Select a saved place first."; return; }
        JsonObject place = places.get(selected).getAsJsonObject();
        if (!text(place, "source", "").equals("manual")) {
            status = "Imported records cannot be deleted here. Save a custom copy to edit it.";
            return;
        }
        if (dirty) { status = "Save or close edits before deleting this place."; return; }
        places.remove(selected);
        try {
            PlaceCatalogStore.save(places);
            selected = -1;
            status = "Custom place deleted.";
            rebuild();
        } catch (IOException exception) {
            reload();
            status = exception.getMessage() == null ? "Could not save the place catalog." : exception.getMessage();
        }
    }

    private void updateData() {
        status = "Updating SkyHanni and NEU place data…";
        PlaceDataUpdater.update(message -> {
            status = message;
            if (message.startsWith("Place catalog updated:") ||
                message.startsWith("Place catalog partially updated:")) {
                reload();
                if (editor != null) editor.refreshPlaceReferences(places);
            }
        });
    }

    private void applyToStep() {
        if (dirty) {
            status = "Save or close the current place edits before applying a saved place.";
            return;
        }
        if (editor == null || selected < 0 || selected >= places.size()) {
            status = "Select a place first.";
            return;
        }
        if (!editor.applyPlace(places.get(selected).getAsJsonObject())) {
            status = "This place has no usable navigation target or coordinates.";
            return;
        }
        status = "Resolved place data into the selected step.";
    }

    private void reload() {
        try {
            places = PlaceCatalogStore.load();
            filterPlaces();
        } catch (IOException | RuntimeException exception) {
            status = exception.getMessage() == null ? "Could not read saved places." : exception.getMessage();
            places = new JsonArray();
            visiblePlaces = List.of();
        }
    }

    private void filterPlaces() {
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            JsonObject place = places.get(i).getAsJsonObject();
            if (query.isEmpty() || place.toString().toLowerCase(Locale.ROOT).contains(query)) matches.add(i);
        }
        visiblePlaces = matches;
    }

    private int findId(String id) {
        for (int i = 0; i < places.size(); i++) {
            if (places.get(i).getAsJsonObject().get("id").getAsString().equals(id)) return i;
        }
        return -1;
    }

    private static double coordinate(String value, String label) {
        double result = Double.parseDouble(value.trim());
        if (!Double.isFinite(result)) throw new NumberFormatException(label + " must be finite.");
        return result;
    }

    private static String text(JsonObject place, String key, String fallback) {
        return place.has(key) && place.get(key).isJsonPrimitive() ? place.get(key).getAsString() : fallback;
    }

    private static String shorten(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit - 1) + "…";
    }

    private void rebuild() {
        labels.clear();
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 180) / 24);
        offset = Math.max(0, Math.min(Math.max(0, visiblePlaces.size() - visible),
            offset - (int) Math.signum(scrollY)));
        rebuild();
        return true;
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Places — imported catalogs are cached separately from BingoHelper runtime data",
            width / 2, 22, 0xFFFFFFFF);
        graphics.text(font, "Source entries are read-only; saving edits creates a new manual place.", 12, 28, 0xFFAAAAAA);
        for (Label label : labels) graphics.text(font, label.text, label.x, label.y, 0xFFCCCCCC);
        if (!status.isBlank()) graphics.text(font, status, 12, height - 78, 0xFFFFCC55);
    }

    private record Label(String text, int x, int y) {}
}
