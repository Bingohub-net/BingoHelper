package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideRequirementSetScreen extends Screen {
    private final Screen parent;
    private final String type;
    private final Consumer<JsonObject> apply;
    private List<Path> sets = List.of();
    private int selected = -1;
    private int offset;
    private String status = "";

    GuideRequirementSetScreen(Screen parent, String type, Consumer<JsonObject> apply) {
        super(Component.literal(type.equals("enchant") ? "Enchantment Sets" : "Reforge Configurations"));
        this.parent = parent;
        this.type = type;
        this.apply = apply;
        refresh();
    }

    private void refresh() {
        try {
            sets = GuideRequirementSetStore.list(type);
        } catch (IOException | RuntimeException exception) {
            sets = List.of();
            status = exception.getMessage() == null ? "Could not read saved item sets." : exception.getMessage();
        }
    }

    @Override
    protected void init() {
        int visible = Math.max(1, (height - 135) / 27);
        for (int row = 0; row < visible && row + offset < sets.size(); row++) {
            int index = row + offset;
            try {
                JsonObject set = GuideRequirementSetStore.load(sets.get(index));
                String name = set.get("name").getAsString();
                int count = set.getAsJsonObject("items").size();
                addRenderableWidget(Button.builder(Component.literal(name + " · " + count + " items"),
                    button -> { selected = index; rebuild(); })
                    .bounds(12, 54 + row * 27, Math.min(360, width - 24), 22).build());
            } catch (IOException | RuntimeException exception) {
                int invalid = index;
                addRenderableWidget(Button.builder(Component.literal(sets.get(index).getFileName() + " (invalid)"),
                    button -> { selected = invalid; status = "This saved item set is invalid."; rebuild(); })
                    .bounds(12, 54 + row * 27, Math.min(360, width - 24), 22).build());
            }
        }
        int bottom = height - 31;
        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> insert())
            .bounds(12, bottom, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Delete"), button -> delete())
            .bounds(84, bottom, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> close())
            .bounds(width - 80, bottom, 72, 20).build());
    }

    private void insert() {
        if (selected < 0 || selected >= sets.size()) {
            status = "Select a saved set first.";
            rebuild();
            return;
        }
        try {
            JsonObject set = GuideRequirementSetStore.load(sets.get(selected));
            apply.accept(set.getAsJsonObject("items").deepCopy());
            Client.MINECRAFT.setScreenAndShow(parent);
        } catch (IOException | RuntimeException exception) {
            status = exception.getMessage() == null ? "Could not apply this item set." : exception.getMessage();
            rebuild();
        }
    }

    private void delete() {
        if (selected < 0 || selected >= sets.size()) {
            status = "Select a saved set first.";
            rebuild();
            return;
        }
        try {
            GuideRequirementSetStore.delete(sets.get(selected).getFileName().toString());
            refresh();
            selected = Math.min(selected, sets.size() - 1);
            status = "Saved item set deleted.";
            rebuild();
        } catch (IOException | RuntimeException exception) {
            status = exception.getMessage() == null ? "Could not delete this item set." : exception.getMessage();
            rebuild();
        }
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private void close() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 135) / 27);
        offset = Math.max(0, Math.min(Math.max(0, sets.size() - visible),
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
        graphics.centeredText(font, type.equals("enchant") ? "Reusable item-ID to lore-phrase sets" :
            "Reusable item-ID to exact reforge-name configurations", width / 2, 22, 0xFFFFFFFF);
        if (sets.isEmpty()) graphics.centeredText(font, "No saved sets of this type yet.", width / 2, 60, 0xFFAAAAAA);
        if (!status.isBlank()) graphics.text(font, status, 12, height - 58, 0xFFFFCC55);
    }
}
