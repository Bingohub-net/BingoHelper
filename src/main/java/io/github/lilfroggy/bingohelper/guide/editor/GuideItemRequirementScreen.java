package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.ItemUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Edits the exact item-ID to lore-value map consumed by enchant and reforge steps. */
final class GuideItemRequirementScreen extends Screen {
    private final Screen parent;
    private final JsonObject step;
    private final String itemType;
    private final String valueLabel;
    private final Map<String, List<String>> requirements = new LinkedHashMap<>();
    private EditBox itemSearch;
    private EditBox itemId;
    private EditBox values;
    private String selectedId;
    private String status = "";
    private int offset;
    private boolean unreadableExisting;
    private String inventoryQuery = "";
    private List<ItemCatalogStore.Item> itemCatalog = List.of();
    private List<InventoryCandidate> filteredCandidates = List.of();

    GuideItemRequirementScreen(Screen parent, JsonObject step) {
        super(Component.literal("Item Requirements"));
        this.parent = parent;
        this.step = step;
        boolean enchant = step.has("type") && step.get("type").getAsString().equals("enchant");
        this.itemType = enchant ? "enchant" : "reforge";
        this.valueLabel = enchant ? "Required item-lore text" : "Accepted reforge names";
        if (step.has("items") && step.get("items").isJsonObject()) {
            for (var entry : step.getAsJsonObject("items").entrySet()) {
                if (!entry.getValue().isJsonArray()) {
                    status = "Existing item requirements have an unsupported format; they were left unchanged.";
                    requirements.clear();
                    unreadableExisting = true;
                    return;
                }
                List<String> strings = new ArrayList<>();
                for (var value : entry.getValue().getAsJsonArray()) {
                    if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                        status = "Existing item requirements have an unsupported format; they were left unchanged.";
                        requirements.clear();
                        unreadableExisting = true;
                        return;
                    }
                    strings.add(value.getAsString());
                }
                requirements.put(entry.getKey(), strings);
            }
        } else if (step.has("items")) {
            status = "Existing item requirements are not an object; they were left unchanged.";
            unreadableExisting = true;
            return;
        }
        if (!requirements.isEmpty()) selectedId = requirements.keySet().iterator().next();
        try {
            itemCatalog = ItemCatalogStore.search("");
        } catch (IOException exception) {
            status = "Cached NEU item data could not be read: " + exception.getMessage();
        }
    }

    @Override
    protected void init() {
        int listWidth = Math.max(140, Math.min(220, width / 3));
        int formX = listWidth + 32;
        int formWidth = Math.max(120, width - formX - 16);
        itemSearch = new EditBox(font, formX, 40, formWidth, 20,
            Component.literal("Search inventory by item name or ID"));
        itemSearch.setMaxLength(100);
        itemSearch.setValue(inventoryQuery);
        itemSearch.setResponder(value -> {
            inventoryQuery = value;
            offset = 0;
            rebuild();
        });
        addRenderableWidget(itemSearch);
        setInitialFocus(itemSearch);
        int visibleRows = Math.max(1, (height - 150) / 24);
        if (inventoryQuery.isBlank()) {
            filteredCandidates = List.of();
            List<String> ids = new ArrayList<>(requirements.keySet());
            for (int row = 0; row < visibleRows && row + offset < ids.size(); row++) {
                String id = ids.get(row + offset);
                addRenderableWidget(Button.builder(Component.literal(shorten(id, Math.max(14, listWidth / 6))),
                    button -> select(id)).bounds(12, 64 + row * 24, listWidth, 20).build());
            }
        } else {
            filteredCandidates = matchingInventoryCandidates();
            for (int row = 0; row < visibleRows && row + offset < filteredCandidates.size(); row++) {
                InventoryCandidate candidate = filteredCandidates.get(row + offset);
                addRenderableWidget(Button.builder(Component.literal(shorten(candidate.name() + " · " +
                    candidate.id(), Math.max(14, listWidth / 6))), button -> selectInventory(candidate))
                    .bounds(12, 64 + row * 24, listWidth, 20).build());
            }
        }

        itemId = new EditBox(font, formX, 82, formWidth, 20, Component.literal("SkyBlock item ID"));
        itemId.setMaxLength(256);
        itemId.setValue(selectedId == null ? "" : selectedId);
        addRenderableWidget(itemId);
        values = new EditBox(font, formX, 132, formWidth, 20, Component.literal(valueLabel));
        values.setMaxLength(2048);
        values.setValue(selectedId == null ? "" : String.join(", ", requirements.get(selectedId)));
        addRenderableWidget(values);
        addRenderableWidget(Button.builder(Component.literal("Choose from NEU Lore"), button -> openLoreSuggestions())
            .bounds(formX, 160, formWidth, 20).build());
        Button saveSet = Button.builder(Component.literal("Save Set"), button -> saveSet())
            .bounds(12, 40, 72, 20).build();
        Button applySet = Button.builder(Component.literal("Apply Set"), button -> openSavedSets())
            .bounds(88, 40, 72, 20).build();
        saveSet.active = !unreadableExisting;
        applySet.active = !unreadableExisting;
        addRenderableWidget(saveSet);
        addRenderableWidget(applySet);

        int bottom = height - 31;
        int doneWidth = Math.max(52, Math.min(72, (width - 24) / 5));
        int actionsWidth = width - 24 - doneWidth - 8;
        int firstWidth = actionsWidth * 40 / 100;
        int secondWidth = actionsWidth * 36 / 100;
        int thirdWidth = actionsWidth - firstWidth - secondWidth - 8;
        addRenderableWidget(Button.builder(Component.literal(width < 430 ? "Inventory IDs" : "Add Inventory Items"),
            button -> addInventoryItems())
            .bounds(12, bottom, firstWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(width < 430 ? "Save ID" : "Add / Update ID"),
            button -> saveCurrent())
            .bounds(16 + firstWidth, bottom, secondWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Remove"), button -> removeSelected())
            .bounds(20 + firstWidth + secondWidth, bottom, thirdWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - 8 - doneWidth, bottom, doneWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Import NEU Items"), button -> importNeuItems())
            .bounds(12, height - 58, 100, 20).build());
    }

    private void select(String id) {
        if (!saveCurrent()) return;
        selectedId = id;
        rebuild();
    }

    private void selectInventory(InventoryCandidate candidate) {
        if (selectedId != null && !saveCurrent()) return;
        requirements.computeIfAbsent(candidate.id(), ignored -> new ArrayList<>());
        selectedId = candidate.id();
        status = "Selected " + candidate.name() + " using exact ID " + candidate.id() + ".";
        inventoryQuery = "";
        offset = 0;
        rebuild();
    }

    private List<InventoryCandidate> inventoryCandidates() {
        if (Client.MINECRAFT.player == null) return List.of();
        Map<String, InventoryCandidate> unique = new LinkedHashMap<>();
        for (ItemStack stack : Client.MINECRAFT.player.getInventory()) {
            if (stack.isEmpty()) continue;
            String id = ItemUtils.getId(stack);
            if (id.isBlank()) continue;
            unique.putIfAbsent(id, new InventoryCandidate(id, stack.getHoverName().getString()));
        }
        return new ArrayList<>(unique.values());
    }

    private List<InventoryCandidate> matchingInventoryCandidates() {
        String query = inventoryQuery.trim().toLowerCase(java.util.Locale.ROOT);
        Map<String, InventoryCandidate> matches = new LinkedHashMap<>();
        inventoryCandidates().stream()
            .filter(candidate -> (candidate.name() + " " + candidate.id()).toLowerCase(java.util.Locale.ROOT)
                .contains(query))
            .forEach(candidate -> matches.putIfAbsent(candidate.id(), candidate));
        itemCatalog.stream()
            .filter(item -> (item.name() + " " + item.id()).toLowerCase(java.util.Locale.ROOT).contains(query))
            .forEach(item -> matches.putIfAbsent(item.id(), new InventoryCandidate(item.id(), item.name())));
        return new ArrayList<>(matches.values());
    }

    private void importNeuItems() {
        status = "Importing NEU item names from the local repository…";
        CompletableFuture.supplyAsync(() -> {
            try {
                return ItemCatalogStore.importLocalNeuRepository();
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }).whenComplete((result, error) -> Client.MINECRAFT.schedule(() -> {
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                status = cause.getMessage() == null ? "Could not import local NEU item data." : cause.getMessage();
            } else {
                try {
                    itemCatalog = ItemCatalogStore.search("");
                    status = "Imported " + result.imported() + " NEU item IDs (" + result.skipped() + " skipped).";
                } catch (IOException exception) {
                    status = "NEU items imported, but the cache could not be read: " + exception.getMessage();
                }
            }
            rebuild();
        }));
    }

    private void openLoreSuggestions() {
        String id = itemId == null ? "" : itemId.getValue().trim();
        if (id.isBlank()) {
            status = "Select or enter an exact item ID first.";
            return;
        }
        try {
            List<String> lore = ItemCatalogStore.loreFor(id);
            Client.MINECRAFT.setScreenAndShow(new GuideLoreSuggestionScreen(this, id, lore, phrase -> {
                String current = values == null ? "" : values.getValue().trim();
                boolean alreadyIncluded = java.util.Arrays.stream(current.split(","))
                    .anyMatch(value -> value.trim().equalsIgnoreCase(phrase));
                if (!alreadyIncluded) values.setValue(current.isBlank() ? phrase : current + ", " + phrase);
                status = "Added exact lore phrase: " + phrase;
            }));
        } catch (IOException exception) {
            status = exception.getMessage() == null ? "Could not read cached NEU lore." : exception.getMessage();
        }
    }

    private boolean saveCurrent() {
        if (itemId == null || values == null) return true;
        String id = itemId.getValue().trim();
        if (id.isBlank()) {
            status = "Enter the exact SkyBlock item ID.";
            return false;
        }
        List<String> parsed = new ArrayList<>();
        for (String value : values.getValue().split(",")) {
            String clean = value.trim();
            if (!clean.isEmpty()) parsed.add(clean);
        }
        if (parsed.isEmpty()) {
            status = "Add at least one " + valueLabel.toLowerCase() + ".";
            return false;
        }
        if (selectedId != null && !selectedId.equals(id)) requirements.remove(selectedId);
        requirements.put(id, parsed);
        selectedId = id;
        status = "Requirement saved.";
        return true;
    }

    private void addInventoryItems() {
        if (!saveCurrent() && itemId != null && !itemId.getValue().isBlank()) return;
        if (Client.MINECRAFT.player == null) {
            status = "Join a world to add item IDs from your inventory.";
            return;
        }
        int added = 0;
        String lastAdded = null;
        for (ItemStack stack : Client.MINECRAFT.player.getInventory()) {
            if (stack.isEmpty()) continue;
            String id = ItemUtils.getId(stack);
            if (id.isBlank() || requirements.containsKey(id)) continue;
            requirements.put(id, new ArrayList<>());
            lastAdded = id;
            added++;
        }
        if (lastAdded != null) {
            selectedId = lastAdded;
            status = "Added " + added + " exact item ID(s). Enter required values before finishing.";
            rebuild();
        } else {
            status = "No new SkyBlock item IDs found in the player inventory.";
        }
    }

    private void removeSelected() {
        if (selectedId == null) return;
        requirements.remove(selectedId);
        selectedId = requirements.isEmpty() ? null : requirements.keySet().iterator().next();
        status = "Removed item requirement.";
        rebuild();
    }

    private void finish() {
        if (unreadableExisting) {
            Client.MINECRAFT.setScreenAndShow(parent);
            return;
        }
        if (!saveCurrent()) return;
        JsonObject map = requirementsJson();
        if (map.isEmpty()) step.remove("items");
        else step.add("items", map);
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    private JsonObject requirementsJson() {
        JsonObject map = new JsonObject();
        for (Map.Entry<String, List<String>> entry : requirements.entrySet()) {
            JsonArray values = new JsonArray();
            entry.getValue().forEach(values::add);
            map.add(entry.getKey(), values);
        }
        return map;
    }

    private void saveSet() {
        if (selectedId != null && !saveCurrent()) return;
        JsonObject items = requirementsJson();
        if (items.isEmpty()) {
            status = "Add at least one item requirement before saving a set.";
            return;
        }
        if (requirements.values().stream().anyMatch(List::isEmpty)) {
            status = "Finish the requirement values for every item before saving the set.";
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            try {
                String fileName = GuideRequirementSetStore.fileName(name);
                Path path = GuideRequirementSetStore.DIRECTORY.resolve(fileName);
                if (Files.exists(path)) {
                    status = "A set with that name already exists.";
                    Client.MINECRAFT.setScreenAndShow(this);
                    return;
                }
                GuideRequirementSetStore.save(fileName,
                    GuideRequirementSetStore.create(name.trim(), itemType, items));
                status = "Reusable set saved.";
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            } catch (IOException | RuntimeException exception) {
                status = exception.getMessage() == null ? "Could not save the item set." : exception.getMessage();
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            }
        }, "Save Item Set"));
    }

    private void openSavedSets() {
        if (selectedId != null && !saveCurrent()) return;
        Client.MINECRAFT.setScreenAndShow(new GuideRequirementSetScreen(this, itemType, this::applySet));
    }

    private void applySet(JsonObject items) {
        for (Map.Entry<String, com.google.gson.JsonElement> entry : items.entrySet()) {
            List<String> values = new ArrayList<>();
            for (var value : entry.getValue().getAsJsonArray()) values.add(value.getAsString());
            requirements.put(entry.getKey(), values);
        }
        selectedId = requirements.isEmpty() ? null : requirements.keySet().iterator().next();
        status = "Applied set; matching IDs were replaced and other requirements were kept.";
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public void onClose() {
        finish();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visibleRows = Math.max(1, (height - 150) / 24);
        int entries = inventoryQuery.isBlank() ? requirements.size() : filteredCandidates.size();
        offset = Math.max(0, Math.min(Math.max(0, entries - visibleRows),
            offset - (int) Math.signum(scrollY)));
        rebuild();
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Exact SkyBlock IDs are keys; requirement values are matched against item lore.",
            width / 2, 22, 0xFFFFFFFF);
        int formX = Math.max(140, Math.min(220, width / 3)) + 32;
        graphics.text(font, "SkyBlock item ID", formX, 66, 0xFFE0E0E0);
        graphics.text(font, valueLabel + " (comma-separated)", formX,
            116, 0xFFE0E0E0);
        if (!inventoryQuery.isBlank() && filteredCandidates.isEmpty()) {
            graphics.centeredText(font, "No inventory or cached NEU item matches this search.", width / 2, height - 81, 0xFFAAAAAA);
        }
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 80, 0xFFFFCC55);
    }

    private static String shorten(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit - 1) + "…";
    }

    private record InventoryCandidate(String id, String name) {}
}
