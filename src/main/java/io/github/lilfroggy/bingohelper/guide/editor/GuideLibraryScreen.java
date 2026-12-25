package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.ClipboardUtils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideLibraryScreen extends Screen {
    private final Screen parent;
    private final GuideEditorScreen editor;
    private List<Path> items = List.of();
    private List<Integer> visibleItems = List.of();
    private EditBox searchField;
    private String search = "";
    private int selected = -1;
    private int offset;
    private String status = "";

    GuideLibraryScreen(Screen parent, GuideEditorScreen editor) {
        super(Component.literal("BingoHelper Library"));
        this.parent = parent;
        this.editor = editor;
        refresh();
    }

    @Override
    protected void init() {
        searchField = new EditBox(font, 12, 42, Math.max(180, Math.min(380, width - 24)), 20,
            Component.literal("Search library"));
        searchField.setMaxLength(120);
        searchField.setValue(search);
        searchField.setResponder(value -> {
            search = value;
            offset = 0;
            rebuild();
        });
        addRenderableWidget(searchField);
        setInitialFocus(searchField);
        visibleItems = filterItems();
        int rowHeight = 27;
        int visible = Math.max(1, (height - 156) / rowHeight);
        for (int row = 0; row < visible && row + offset < visibleItems.size(); row++) {
            int index = visibleItems.get(row + offset);
            try {
                JsonObject item = GuideLibraryStore.load(items.get(index));
                String label = "[" + item.get("category").getAsString() + "] " +
                    item.get("name").getAsString() + " · " + countSteps(item.getAsJsonObject("root")) + " steps";
                addRenderableWidget(Button.builder(Component.literal(shorten(label, Math.max(20, (width - 28) / 6))),
                    button -> { selected = index; rebuild(); })
                    .bounds(12, 70 + row * rowHeight, width - 24, 22).build());
            } catch (IOException | RuntimeException exception) {
                int failed = index;
                addRenderableWidget(Button.builder(Component.literal(items.get(index).getFileName() + " (invalid)"),
                    button -> { selected = failed; status = "This library item is invalid."; rebuild(); })
                    .bounds(12, 70 + row * rowHeight, width - 24, 22).build());
            }
        }

        int firstRowY = height - 84;
        int x = 12;
        x = addButton("Save Selected", x, firstRowY, 94, this::saveSelection);
        x = addButton("Edit", x, firstRowY, 44, this::edit);
        x = addButton("Duplicate", x, firstRowY, 70, this::duplicate);
        addButton("Delete", x, firstRowY, 54, this::delete);

        int secondRowY = height - 58;
        x = 12;
        x = addButton("Insert", x, secondRowY, 54, this::insert);
        x = addButton("Export", x, secondRowY, 50, this::export);
        addButton("Import", x, secondRowY, 50, this::importItem);
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> close())
            .bounds(width - 82, height - 31, 74, 20).build());
    }

    private int addButton(String label, int x, int y, int buttonWidth, Runnable action) {
        if (x + buttonWidth <= width - 8) {
            addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
                .bounds(x, y, buttonWidth, 20).build());
        }
        return x + buttonWidth + 4;
    }

    private void saveSelection() {
        if (editor == null || editor.selectedStepIds().isEmpty()) {
            status = "Select one or more steps in the guide first.";
            rebuild();
            return;
        }
        JsonObject root = GuideProjectStore.templateForSteps(editor.selectedStepIds(), editor.draft(),
            "Saved Sequence", editor.project());
        JsonObject item = GuideLibraryStore.create("Library Item", "", "General", List.of(), root);
        Client.MINECRAFT.setScreenAndShow(new GuideLibraryMetadataScreen(this, item, null, fileName -> {
            refresh();
            selected = find(fileName);
            status = "Guide steps saved as an independent library template.";
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        }));
    }

    private void edit() {
        JsonObject item = selectedItem();
        if (item == null) return;
        String fileName = items.get(selected).getFileName().toString();
        Client.MINECRAFT.setScreenAndShow(new GuideLibraryMetadataScreen(this, item, fileName, savedName -> {
            refresh();
            selected = find(savedName);
            status = "Library metadata saved.";
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        }));
    }

    private void duplicate() {
        JsonObject item = selectedItem();
        if (item == null) return;
        item.addProperty("name", item.get("name").getAsString() + " copy");
        item.addProperty("createdAt", System.currentTimeMillis());
        Client.MINECRAFT.setScreenAndShow(new GuideLibraryMetadataScreen(this, item, null, fileName -> {
            refresh();
            selected = find(fileName);
            status = "Library item duplicated.";
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        }));
    }

    private void delete() {
        if (!hasSelection()) {
            status = "Select a library item first.";
            rebuild();
            return;
        }
        try {
            GuideLibraryStore.delete(items.get(selected).getFileName().toString());
            refresh();
            selected = Math.min(selected, items.size() - 1);
            status = "Library item deleted.";
            rebuild();
        } catch (IOException | RuntimeException exception) {
            status = message(exception, "Could not delete the library item.");
            rebuild();
        }
    }

    private void insert() {
        JsonObject item = selectedItem();
        if (item == null) return;
        if (editor == null || editor.project() == null) {
            status = "The open guide's project metadata is unavailable; insertion cannot preserve its folders.";
            rebuild();
            return;
        }
        editor.insertLibraryItem(item);
    }

    private void export() {
        JsonObject item = selectedItem();
        if (item == null) return;
        ClipboardUtils.setClipboard(item.toString());
        status = "Library item copied to clipboard.";
    }

    private void importItem() {
        try {
            JsonObject item = GuideLibraryStore.parse(ClipboardUtils.getClipboard());
            item.addProperty("name", item.get("name").getAsString() + " copy");
            item.addProperty("createdAt", System.currentTimeMillis());
            Client.MINECRAFT.setScreenAndShow(new GuideLibraryMetadataScreen(this, item, null, fileName -> {
                refresh();
                selected = find(fileName);
                status = "Library item imported.";
                rebuild();
                Client.MINECRAFT.setScreenAndShow(this);
            }));
        } catch (RuntimeException exception) {
            status = message(exception, "Clipboard does not contain a valid library item.");
            rebuild();
        }
    }

    void saveFolder(JsonObject template) {
        JsonObject item = GuideLibraryStore.create("Library Folder", "", "General", List.of(), template);
        Client.MINECRAFT.setScreenAndShow(new GuideLibraryMetadataScreen(this, item, null, fileName -> {
            refresh();
            selected = find(fileName);
            status = "Folder saved to the library.";
            rebuild();
            Client.MINECRAFT.setScreenAndShow(this);
        }));
    }

    private JsonObject selectedItem() {
        if (!hasSelection()) {
            status = "Select a library item first.";
            rebuild();
            return null;
        }
        try {
            return GuideLibraryStore.load(items.get(selected));
        } catch (IOException | RuntimeException exception) {
            status = message(exception, "Could not read the selected library item.");
            rebuild();
            return null;
        }
    }

    private boolean hasSelection() {
        return selected >= 0 && selected < items.size();
    }

    private void refresh() {
        try {
            items = GuideLibraryStore.list();
        } catch (IOException exception) {
            items = List.of();
            status = message(exception, "Could not list the guide library.");
        }
    }

    private List<Integer> filterItems() {
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            try {
                if (query.isEmpty() || GuideLibraryStore.load(items.get(i)).toString().toLowerCase(Locale.ROOT).contains(query)) {
                    matches.add(i);
                }
            } catch (IOException | RuntimeException exception) {
                if (items.get(i).getFileName().toString().toLowerCase(Locale.ROOT).contains(query)) matches.add(i);
            }
        }
        return matches;
    }

    private int find(String fileName) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getFileName().toString().equals(fileName)) return i;
        }
        return -1;
    }

    private static int countSteps(JsonObject folder) {
        int count = 0;
        for (var element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            count += child.get("type").getAsString().equals("folder")
                ? countSteps(child) : 1;
        }
        return count;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private void close() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    private static String message(Exception exception, String fallback) {
        return exception.getMessage() == null ? fallback : exception.getMessage();
    }

    private static String shorten(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, Math.max(0, limit - 1)) + "…";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 156) / 27);
        offset = Math.max(0, Math.min(Math.max(0, visibleItems.size() - visible),
            offset - (int) Math.signum(scrollY)));
        rebuild();
        return true;
    }

    @Override
    public void onClose() {
        close();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Library — independent copies of steps, sequences, and nested folders",
            width / 2, 20, 0xFFFFFFFF);
        graphics.text(font, "Save selected steps here; use Folders → Save to Library for complete folder trees.",
            12, 28, 0xFFAAAAAA);
        if (!status.isBlank()) graphics.text(font, status, 12, height - 27, 0xFFFFCC55);
    }
}
