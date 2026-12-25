package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.ClipboardUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

final class QuickActionScreen extends Screen {
    private final GuideEditorScreen editor;
    private List<Path> actions = List.of();
    private List<Integer> visibleActions = List.of();
    private EditBox searchField;
    private String search = "";
    private int selected = -1;
    private int offset;
    private String status = "";

    QuickActionScreen(GuideEditorScreen editor) {
        super(Component.literal("BingoHelper Quick Actions"));
        this.editor = editor;
        refresh();
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Library"), button ->
            Client.MINECRAFT.setScreenAndShow(new GuideLibraryScreen(this, editor)))
            .bounds(12, 8, 72, 20).build());
        if (editor != null && editor.project() != null) {
            addRenderableWidget(Button.builder(Component.literal("Folders"), button ->
                Client.MINECRAFT.setScreenAndShow(new GuideFolderScreen(this, editor, editor.project())))
                .bounds(width - 164, 8, 72, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Places"), button ->
            Client.MINECRAFT.setScreenAndShow(new PlaceScreen(this, editor)))
            .bounds(width - 82, 8, 74, 20).build());
        int listWidth = Math.max(180, Math.min(340, width - 24));
        searchField = new EditBox(font, 12, 50, listWidth, 20, Component.literal("Search actions"));
        searchField.setMaxLength(120);
        searchField.setValue(search);
        searchField.setResponder(value -> {
            search = value;
            offset = 0;
            rebuild();
        });
        addRenderableWidget(searchField);
        setInitialFocus(searchField);
        visibleActions = filterActions();
        int listX = 12, listY = 78;
        int rowHeight = 27;
        int visible = Math.max(1, (height - 173) / rowHeight);
        for (int i = offset; i < Math.min(visibleActions.size(), offset + visible); i++) {
            final int index = visibleActions.get(i);
            try {
                JsonObject action = QuickActionStore.load(actions.get(i));
                String name = action.get("name").getAsString();
                String description = action.has("description") ? action.get("description").getAsString() : "";
                String category = action.has("category") ? action.get("category").getAsString() : "General";
                int stepCount = action.getAsJsonArray("steps").size();
                addRenderableWidget(Button.builder(Component.literal("[" + category + "] " + name + "  ·  " + stepCount + " steps" +
                    (description.isBlank() ? "" : "  —  " + shorten(description, 24))), button -> {
                    selected = index;
                    rebuild();
                }).bounds(listX, listY + (i - offset) * rowHeight, listWidth, 22).build());
            } catch (IOException | RuntimeException exception) {
                addRenderableWidget(Button.builder(Component.literal(actions.get(i).getFileName() + "  (invalid)"),
                    button -> { selected = index; status = "This action file is invalid and cannot be used."; rebuild(); })
                    .bounds(listX, listY + (i - offset) * rowHeight, listWidth, 22).build());
            }
        }

        int buttonsY = height - 84;
        int x = 12;
        x = button("New", x, buttonsY, 48, this::create);
        x = button("Edit", x, buttonsY, 48, this::edit);
        button("Duplicate", x, buttonsY, 72, this::duplicate);
        x = 12;
        x = button("Delete", x, buttonsY + 25, 54, this::delete);
        x = button("Export", x, buttonsY + 25, 54, this::export);
        x = button("Import", x, buttonsY + 25, 54, this::importAction);
        if (editor != null) {
            addRenderableWidget(Button.builder(Component.literal("Save Selected as Action"), button -> createFromSelection())
                .bounds(x, buttonsY + 25, Math.min(132, width - x - 8), 20).build());
        }
        if (editor != null) {
            addRenderableWidget(Button.builder(Component.literal("Insert Selected"), button -> insert())
                .bounds(12, height - 32, 112, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> Client.MINECRAFT.setScreenAndShow(editor))
            .bounds(width - 86, height - 32, 78, 20).build());
    }

    private int button(String label, int x, int y, int width, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), button -> action.run())
            .bounds(x, y, width, 20).build());
        return x + width + 4;
    }

    private void create() {
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            JsonObject action = QuickActionStore.create(name);
            action.getAsJsonArray("steps").add(GuideStepType.MESSAGE.createStep());
            openNewAction(name, action);
        }, "Create Quick Action"));
    }

    private void createFromSelection() {
        if (editor == null || editor.copySelectedSteps().isEmpty()) {
            status = "Select one or more guide steps first.";
            rebuild();
            return;
        }
        Client.MINECRAFT.setScreenAndShow(new GuideNameScreen(this, name -> {
            JsonObject action = QuickActionStore.create(name);
            action.add("steps", editor.copySelectedSteps());
            openNewAction(name, action);
        }, "Save Selected as Action"));
    }

    private void openNewAction(String name, JsonObject action) {
        String fileName;
        try {
            fileName = uniqueFileName(name);
            QuickActionStore.save(fileName, action);
            refresh();
            selected = find(fileName);
            Client.MINECRAFT.setScreenAndShow(new QuickActionEditorScreen(this, action, fileName, this::refresh));
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getMessage() == null ? "Could not create the action." : exception.getMessage();
            Client.MINECRAFT.setScreenAndShow(this);
        }
    }

    private void edit() {
        JsonObject action = selectedAction();
        if (action == null) return;
        String fileName = actions.get(selected).getFileName().toString();
        Client.MINECRAFT.setScreenAndShow(new QuickActionEditorScreen(this, action, fileName, this::refresh));
    }

    private void duplicate() {
        JsonObject action = selectedAction();
        if (action == null) return;
        try {
            String name = action.get("name").getAsString() + " copy";
            action.addProperty("name", name);
            action.addProperty("createdAt", System.currentTimeMillis());
            String fileName = uniqueFileName(name);
            QuickActionStore.save(fileName, action);
            refresh();
            selected = find(fileName);
            status = "Action duplicated.";
            rebuild();
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getMessage() == null ? "Could not duplicate this action." : exception.getMessage();
        }
    }

    private void delete() {
        if (selected < 0 || selected >= actions.size()) return;
        try {
            QuickActionStore.delete(actions.get(selected).getFileName().toString());
            refresh();
            selected = Math.min(selected, actions.size() - 1);
            status = "Action deleted.";
            rebuild();
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getMessage() == null ? "Could not delete this action." : exception.getMessage();
        }
    }

    private void export() {
        JsonObject action = selectedAction();
        if (action == null) return;
        ClipboardUtils.setClipboard(action.toString());
        status = "Reusable action copied to clipboard.";
    }

    private void importAction() {
        try {
            JsonObject action = QuickActionStore.parse(ClipboardUtils.getClipboard());
            String fileName = uniqueFileName(action.get("name").getAsString());
            QuickActionStore.save(fileName, action);
            refresh();
            selected = find(fileName);
            status = "Action imported.";
            rebuild();
        } catch (IOException | RuntimeException exception) {
            status = exception.getMessage() == null ? "Clipboard does not contain a valid Quick Action." : exception.getMessage();
        }
    }

    private void insert() {
        JsonObject action = selectedAction();
        if (action == null || editor == null) return;
        Client.MINECRAFT.setScreenAndShow(new QuickActionInsertScreen(this, action, editor::insertSteps));
    }

    private JsonObject selectedAction() {
        if (selected < 0 || selected >= actions.size()) {
            status = "Select an action first.";
            rebuild();
            return null;
        }
        try {
            return QuickActionStore.load(actions.get(selected));
        } catch (IOException | RuntimeException exception) {
            status = exception.getMessage() == null ? "Could not read this action." : exception.getMessage();
            rebuild();
            return null;
        }
    }

    private String uniqueFileName(String name) throws IOException {
        String base = QuickActionStore.fileName(name);
        Path candidate = QuickActionStore.DIRECTORY.resolve(base);
        if (!Files.exists(candidate)) return base;
        String stem = base.substring(0, base.length() - 5);
        for (int suffix = 2; suffix < Integer.MAX_VALUE; suffix++) {
            String suffixText = "-" + suffix;
            String next = stem.substring(0, Math.min(stem.length(), 80 - suffixText.length()))
                + suffixText + ".json";
            if (!Files.exists(QuickActionStore.DIRECTORY.resolve(next))) return next;
        }
        throw new IOException("Could not create a unique action filename.");
    }

    private int find(String fileName) {
        for (int i = 0; i < actions.size(); i++) if (actions.get(i).getFileName().toString().equals(fileName)) return i;
        return -1;
    }

    private void refresh() {
        try {
            actions = QuickActionStore.list();
        } catch (IOException exception) {
            status = exception.getMessage() == null ? "Could not list Quick Actions." : exception.getMessage();
            actions = List.of();
        }
    }

    private List<Integer> filterActions() {
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < actions.size(); i++) {
            if (query.isEmpty()) {
                matches.add(i);
                continue;
            }
            try {
                JsonObject action = QuickActionStore.load(actions.get(i));
                if (action.toString().toLowerCase(Locale.ROOT).contains(query)) matches.add(i);
            } catch (IOException | RuntimeException exception) {
                if (actions.get(i).getFileName().toString().toLowerCase(Locale.ROOT).contains(query)) matches.add(i);
            }
        }
        return matches;
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 173) / 27);
        offset = Math.max(0, Math.min(Math.max(0, visibleActions.size() - visible),
            offset - (int) Math.signum(scrollY)));
        rebuild();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Client.MINECRAFT.hasControlDown() &&
            event.key() == com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.enter").getValue()) {
            insert();
            return true;
        }
        if (Client.MINECRAFT.hasControlDown() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            setInitialFocus(searchField);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(editor);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Quick Actions — reusable, ordered sequences of normal guide steps",
            width / 2, 26, 0xFFFFFFFF);
        graphics.text(font, "Search saved steps/actions · Ctrl+Enter inserts the selected action.",
            12, 40, 0xFFAAAAAA);
        if (!status.isBlank()) graphics.text(font, status, 12, height - 78, 0xFFFFCC55);
    }

    private static String shorten(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit - 1) + "…";
    }
}
