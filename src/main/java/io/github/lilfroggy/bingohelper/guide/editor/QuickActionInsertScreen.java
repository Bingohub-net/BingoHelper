package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class QuickActionInsertScreen extends Screen {
    private final Screen parent;
    private final JsonObject action;
    private final java.util.function.Consumer<JsonArray> insert;
    private final Map<String, EditBox> values = new LinkedHashMap<>();

    QuickActionInsertScreen(Screen parent, JsonObject action, java.util.function.Consumer<JsonArray> insert) {
        super(Component.literal("Insert Quick Action"));
        this.parent = parent;
        this.action = action;
        this.insert = insert;
    }

    @Override
    protected void init() {
        values.clear();
        for (String key : QuickActionStore.placeholders(action.getAsJsonArray("steps"))) {
            EditBox input = new EditBox(font, width / 2 - 130, 54 + values.size() * 34, 260, 20,
                Component.literal(key));
            input.setMaxLength(256);
            values.put(key, input);
            addRenderableWidget(input);
        }
        int buttonsY = Math.min(height - 34, 62 + values.size() * 34);
        addRenderableWidget(Button.builder(Component.literal("Insert"), button -> submit())
            .bounds(width / 2 - 104, buttonsY, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width / 2 + 4, buttonsY, 100, 20).build());
        if (!values.isEmpty()) setInitialFocus(values.values().iterator().next());
    }

    private void submit() {
        for (Map.Entry<String, EditBox> entry : values.entrySet()) {
            if (entry.getValue().getValue().isBlank()) return;
        }
        Map<String, String> resolved = new LinkedHashMap<>();
        for (Map.Entry<String, EditBox> entry : values.entrySet()) resolved.put(entry.getKey(), entry.getValue().getValue().trim());
        JsonArray steps = QuickActionStore.resolveTemplates(action.getAsJsonArray("steps"), resolved);
        insert.accept(steps);
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Insert " + action.get("name").getAsString(), width / 2, 28, 0xFFFFFFFF);
        int index = 0;
        for (String key : values.keySet()) {
            graphics.text(font, key, width / 2 - 130, 42 + index++ * 34, 0xFFCCCCCC);
        }
        if (values.isEmpty()) graphics.centeredText(font, "This action inserts " +
            action.getAsJsonArray("steps").size() + " editable steps.", width / 2, 54, 0xFFCCCCCC);
    }
}
