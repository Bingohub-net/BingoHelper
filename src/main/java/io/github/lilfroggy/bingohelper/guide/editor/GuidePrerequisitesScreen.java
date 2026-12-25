package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class GuidePrerequisitesScreen extends Screen {
    private final Screen parent;
    private final JsonObject step;
    private int selected = -1;
    private int offset;

    GuidePrerequisitesScreen(Screen parent, JsonObject step) {
        super(Component.literal("Prerequisite steps"));
        this.parent = parent;
        this.step = step;
        if (prerequisites().size() > 0) selected = 0;
    }

    private JsonArray prerequisites() {
        if (!step.has("prerequisites") || !step.get("prerequisites").isJsonArray()) return new JsonArray();
        return step.getAsJsonArray("prerequisites");
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Add prerequisite"), button ->
            Client.MINECRAFT.setScreenAndShow(new GuideStepTypeScreen(this, this::addStep)))
            .bounds(12, height - 31, 120, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Edit"), button -> edit())
            .bounds(138, height - 31, 55, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Remove"), button -> remove())
            .bounds(199, height - 31, 68, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Up"), button -> move(-1))
            .bounds(273, height - 31, 46, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Down"), button -> move(1))
            .bounds(325, height - 31, 54, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - 104, height - 31, 96, 20).build());
    }

    private void addStep(GuideStepType type) {
        JsonArray list = prerequisites();
        int index = selected < 0 ? list.size() : selected + 1;
        JsonArray result = new JsonArray();
        for (int i = 0; i <= list.size(); i++) {
            if (i == index) result.add(type.createStep());
            if (i < list.size()) result.add(list.get(i));
        }
        step.add("prerequisites", result);
        selected = index;
        rebuild();
        Client.MINECRAFT.setScreenAndShow(this);
    }

    private void edit() {
        if (!validSelection()) return;
        JsonObject nested = prerequisites().get(selected).getAsJsonObject();
        Client.MINECRAFT.setScreenAndShow(new GuideStepEditorScreen(this, nested, this::rebuild));
    }

    private void remove() {
        if (!validSelection()) return;
        prerequisites().remove(selected);
        if (prerequisites().size() == 0) step.remove("prerequisites");
        selected = prerequisites().size() == 0 ? -1 : Math.min(selected, prerequisites().size() - 1);
        rebuild();
    }

    private void move(int delta) {
        if (!validSelection()) return;
        int target = selected + delta;
        if (target < 0 || target >= prerequisites().size()) return;
        JsonArray old = prerequisites();
        JsonObject moving = old.get(selected).getAsJsonObject();
        JsonArray reordered = new JsonArray();
        for (int i = 0; i < old.size(); i++) {
            if (i == selected) continue;
            if (reordered.size() == target) reordered.add(moving);
            reordered.add(old.get(i));
        }
        if (target >= reordered.size()) reordered.add(moving);
        step.add("prerequisites", reordered);
        selected = target;
        rebuild();
    }

    private void finish() {
        if (prerequisites().size() == 0) step.remove("prerequisites");
        Client.MINECRAFT.setScreenAndShow(parent);
        if (parent instanceof GuideAdvancedScreen advanced) advanced.rebuild();
    }

    @Override
    public void onClose() {
        finish();
    }

    private boolean validSelection() {
        return selected >= 0 && selected < prerequisites().size();
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int visible = Math.max(1, (height - 110) / 32);
        if (event.button() == 0 && event.x() >= width / 4 && event.x() <= width * 3 / 4 &&
            event.y() >= 62 && event.y() < 62 + visible * 32) {
            int index = (int) ((event.y() - 62) / 32) + offset;
            if (index >= 0 && index < prerequisites().size()) {
                selected = index;
                rebuild();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 110) / 32);
        offset = Math.max(0, Math.min(offset - (int) Math.signum(scrollY),
            Math.max(0, prerequisites().size() - visible)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.drawCenteredString(font, "Nested steps that must complete first", width / 2, 24, 0xFFFFFFFF);
        int visible = Math.max(1, (height - 110) / 32);
        for (int i = 0; i < visible && i + offset < prerequisites().size(); i++) {
            int index = i + offset;
            JsonObject item = prerequisites().get(index).getAsJsonObject();
            int x = width / 4;
            int y = 62 + i * 32;
            graphics.fill(x, y, width * 3 / 4, y + 28, index == selected ? 0xFF496C9D : 0xFF282828);
            String type = item.has("type") ? item.get("type").getAsString() : "unknown";
            GuideStepType definition = GuideStepType.fromId(type);
            String label = definition == null ? type : definition.label;
            String instruction = item.has("instruction") ? item.get("instruction").getAsString() : "";
            graphics.drawString(font, (index + 1) + ". " + label + " — " + instruction.replace('\n', ' '), x + 7, y + 9, 0xFFFFFFFF);
        }
    }
}
