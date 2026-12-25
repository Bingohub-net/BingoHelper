package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GuideLoreSuggestionScreen extends Screen {
    private final Screen parent;
    private final String itemId;
    private final List<String> lore;
    private final Consumer<String> choose;
    private EditBox searchField;
    private String query = "";
    private List<String> matches = List.of();
    private int offset;

    GuideLoreSuggestionScreen(Screen parent, String itemId, List<String> lore, Consumer<String> choose) {
        super(Component.literal("NEU Item Lore"));
        this.parent = parent;
        this.itemId = itemId;
        this.lore = lore;
        this.choose = choose;
    }

    @Override
    protected void init() {
        searchField = new EditBox(font, 12, 42, width - 24, 20,
            Component.literal("Search lore and enchantment phrases"));
        searchField.setMaxLength(120);
        searchField.setValue(query);
        searchField.setResponder(value -> {
            query = value;
            offset = 0;
            rebuild();
        });
        addRenderableWidget(searchField);
        setInitialFocus(searchField);
        String needle = query.trim().toLowerCase(Locale.ROOT);
        matches = lore.stream().filter(line -> line.toLowerCase(Locale.ROOT).contains(needle)).toList();
        int visible = Math.max(1, (height - 118) / 25);
        offset = Math.min(offset, Math.max(0, matches.size() - visible));
        for (int row = 0; row < visible && row + offset < matches.size(); row++) {
            String value = matches.get(row + offset);
            addRenderableWidget(Button.builder(Component.literal(value), button -> {
                choose.accept(value);
                Client.MINECRAFT.setScreenAndShow(parent);
            }).bounds(12, 72 + row * 25, width - 24, 21).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> close())
            .bounds(width - 82, height - 31, 74, 20).build());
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
        int visible = Math.max(1, (height - 118) / 25);
        offset = Math.max(0, Math.min(Math.max(0, matches.size() - visible),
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
        graphics.centeredText(font, "NEU lore suggestions for " + itemId + " — choose exact runtime-matched text",
            width / 2, 20, 0xFFFFFFFF);
        if (matches.isEmpty()) {
            graphics.centeredText(font, lore.isEmpty() ? "No cached lore for this item." : "No matching lore lines.",
                width / 2, 82, 0xFFAAAAAA);
        }
    }
}
