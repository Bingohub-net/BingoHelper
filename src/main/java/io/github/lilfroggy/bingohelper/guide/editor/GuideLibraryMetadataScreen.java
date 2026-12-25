package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideLibraryMetadataScreen extends Screen {
    private final Screen parent;
    private final JsonObject item;
    private final String existingFileName;
    private final Consumer<String> saved;
    private EditBox name;
    private EditBox description;
    private EditBox category;
    private EditBox tags;
    private String status = "";

    GuideLibraryMetadataScreen(Screen parent, JsonObject item, String existingFileName, Consumer<String> saved) {
        super(Component.literal("Guide Library Item"));
        this.parent = parent;
        this.item = item;
        this.existingFileName = existingFileName;
        this.saved = saved;
    }

    @Override
    protected void init() {
        int fieldWidth = Math.min(360, width - 32);
        int x = (width - fieldWidth) / 2;
        name = field(x, 54, fieldWidth, "Name", text("name", ""));
        description = field(x, 96, fieldWidth, "Description", text("description", ""));
        category = field(x, 138, fieldWidth, "Category", text("category", "General"));
        tags = field(x, 180, fieldWidth, "Tags (comma-separated)", tagsString());
        addRenderableWidget(Button.builder(Component.literal("Save"), button -> save())
            .bounds(width / 2 - 82, height - 34, 76, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> close())
            .bounds(width / 2 + 6, height - 34, 76, 20).build());
    }

    private EditBox field(int x, int y, int fieldWidth, String label, String value) {
        EditBox field = new EditBox(font, x, y, fieldWidth, 20, Component.literal(label));
        field.setMaxLength(label.equals("Description") ? 256 : 512);
        field.setValue(value);
        addRenderableWidget(field);
        return field;
    }

    private String text(String key, String fallback) {
        return item.has(key) && item.get(key).isJsonPrimitive() ? item.get(key).getAsString() : fallback;
    }

    private String tagsString() {
        if (!item.has("tags") || !item.get("tags").isJsonArray()) return "";
        List<String> values = new ArrayList<>();
        for (var tag : item.getAsJsonArray("tags")) values.add(tag.getAsString());
        return String.join(", ", values);
    }

    private void save() {
        String itemName = name.getValue().trim();
        if (itemName.isBlank()) {
            status = "Enter a library item name.";
            return;
        }
        String fileName;
        try {
            fileName = existingFileName == null ? GuideLibraryStore.fileName(itemName) : existingFileName;
            Path target = GuideLibraryStore.DIRECTORY.resolve(fileName);
            if (existingFileName == null && Files.exists(target)) {
                status = "An item with that name already exists; edit its name to create a copy.";
                return;
            }
            item.addProperty("name", itemName);
            item.addProperty("description", description.getValue().trim());
            item.addProperty("category", category.getValue().trim().isBlank()
                ? "General" : category.getValue().trim());
            JsonArray tagArray = new JsonArray();
            for (String tag : tags.getValue().split(",")) {
                String clean = tag.trim();
                if (!clean.isEmpty() && !contains(tagArray, clean)) tagArray.add(clean);
            }
            item.add("tags", tagArray);
            GuideLibraryStore.save(fileName, item);
            saved.accept(fileName);
            Client.MINECRAFT.setScreenAndShow(parent);
        } catch (IOException | IllegalArgumentException exception) {
            status = exception.getMessage() == null ? "Could not save the library item." : exception.getMessage();
        }
    }

    private static boolean contains(JsonArray values, String value) {
        for (var element : values) if (element.getAsString().equalsIgnoreCase(value)) return true;
        return false;
    }

    private void close() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void onClose() {
        close();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int fieldX = (width - Math.min(360, width - 32)) / 2;
        graphics.centeredText(font, "Reusable templates are stored separately from runtime guide JSON.",
            width / 2, 24, 0xFFFFFFFF);
        graphics.text(font, "Name", fieldX, 42, 0xFFCCCCCC);
        graphics.text(font, "Description", fieldX, 84, 0xFFCCCCCC);
        graphics.text(font, "Category", fieldX, 126, 0xFFCCCCCC);
        graphics.text(font, "Tags", fieldX, 168, 0xFFCCCCCC);
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 58, 0xFFFFCC55);
    }
}
