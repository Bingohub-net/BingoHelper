package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.guide.editor.GuideCaptureController;
import io.github.lilfroggy.bingohelper.util.ChatLib;
import io.github.lilfroggy.bingohelper.util.KeyBindings;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class GuideWaypointScreen extends Screen {
    private final Screen parent;
    private final int stepIndex;
    private final JsonObject step;
    private final JsonObject waypoint;
    private final boolean existingWaypoint;
    private int selected = -1;
    private CaptureMode captureMode = CaptureMode.BLOCK;
    private boolean captureTab;
    private EditBox name;
    private EditBox x;
    private EditBox y;
    private EditBox z;
    private EditBox radius;
    private String status = "";
    private int listOffset;

    GuideWaypointScreen(Screen parent, GuideDraft draft, int stepIndex) {
        this(parent, draft.step(stepIndex), stepIndex);
    }

    GuideWaypointScreen(Screen parent, JsonObject step, int stepIndex) {
        super(Component.literal("Edit waypoints"));
        this.parent = parent;
        this.stepIndex = stepIndex;
        this.step = step;
        this.existingWaypoint = step.has("waypoint");
        if (!step.has("waypoint") || !step.get("waypoint").isJsonObject()) {
            JsonObject created = new JsonObject();
            created.addProperty("type", "list");
            created.addProperty("beam", true);
            created.add("list", new JsonArray());
            created.addProperty("index", 0);
            waypoint = created;
        } else {
            waypoint = step.getAsJsonObject("waypoint");
        }
        if (waypoint.has("list") && waypoint.get("list").isJsonArray() && waypoint.getAsJsonArray("list").size() > 0) {
            selected = 0;
        }
    }

    private JsonArray waypoints() {
        if (!waypoint.has("list") || !waypoint.get("list").isJsonArray()) waypoint.add("list", new JsonArray());
        return waypoint.getAsJsonArray("list");
    }

    @Override
    protected void init() {
        int left = 14;
        name = null;
        x = null;
        y = null;
        z = null;
        radius = null;
        int listWidth = listWidth();
        int inputX = inputX();
        int inputWidth = Math.max(120, Math.min(300, width - inputX - 18));
        boolean compact = height < 420;
        if (compact) {
            int tabWidth = (inputWidth - 4) / 2;
            addRenderableWidget(Button.builder(Component.literal("Edit"), button -> switchTab(false))
                .bounds(inputX, 38, tabWidth, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Capture"), button -> switchTab(true))
                .bounds(inputX + tabWidth + 4, 38, tabWidth, 20).build());
            if (captureTab) {
                addRenderableWidget(Button.builder(Component.literal("Player location"), button -> capture(CaptureMode.PLAYER))
                    .bounds(inputX, 64, inputWidth, 20).build());
                addRenderableWidget(Button.builder(Component.literal(captureMode.label), button -> cycleCaptureMode())
                    .bounds(inputX, 88, inputWidth, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Capture Target"), button -> capture(captureMode))
                    .bounds(inputX, 112, inputWidth, 20).build());
                addRenderableWidget(Button.builder(Component.literal(beam() ? "Beam: On" : "Beam: Off"), button -> toggleBeam())
                    .bounds(inputX, 136, inputWidth, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Capture in world (" + captureKeyName() + ")"), button -> armWorldCapture())
                    .bounds(inputX, 160, inputWidth, 20).build());
            } else {
                name = createInput("Waypoint name", inputX, 64, inputWidth, currentText("text", ""));
                x = createInput("X", inputX, 90, inputWidth, coordinate(0));
                y = createInput("Y", inputX, 116, inputWidth, coordinate(1));
                z = createInput("Z", inputX, 142, inputWidth, coordinate(2));
                radius = createInput("Radius", inputX, 168, inputWidth, currentRadius());
            }
        } else {
            name = createInput("Waypoint name", inputX, 83, inputWidth, currentText("text", ""));
            x = createInput("X", inputX, 132, inputWidth, coordinate(0));
            y = createInput("Y", inputX, 181, inputWidth, coordinate(1));
            z = createInput("Z", inputX, 230, inputWidth, coordinate(2));
            radius = createInput("Radius", inputX, 279, inputWidth, currentRadius());

            if (inputWidth < 260) {
                int halfWidth = (inputWidth - 4) / 2;
                addRenderableWidget(Button.builder(Component.literal("Player"), button -> capture(CaptureMode.PLAYER))
                    .bounds(inputX, 326, halfWidth, 22).build());
                addRenderableWidget(Button.builder(Component.literal(captureMode.shortLabel()), button -> cycleCaptureMode())
                    .bounds(inputX + halfWidth + 4, 326, halfWidth, 22).build());
                addRenderableWidget(Button.builder(Component.literal("Target"), button -> capture(captureMode))
                    .bounds(inputX, 354, halfWidth, 22).build());
                addRenderableWidget(Button.builder(Component.literal(beam() ? "Beam: On" : "Beam: Off"), button -> toggleBeam())
                    .bounds(inputX + halfWidth + 4, 354, halfWidth, 22).build());
                addRenderableWidget(Button.builder(Component.literal("Capture in world (" + captureKeyName() + ")"), button -> armWorldCapture())
                    .bounds(inputX, 382, inputWidth, 22).build());
            } else {
                addRenderableWidget(Button.builder(Component.literal("Capture Current Location"), button -> capture(CaptureMode.PLAYER))
                    .bounds(inputX, 326, 190, 22).build());
                addRenderableWidget(Button.builder(Component.literal(captureMode.label), button -> cycleCaptureMode())
                    .bounds(inputX + 198, 326, inputWidth - 198, 22).build());

                addRenderableWidget(Button.builder(Component.literal("Capture Target"), button -> capture(captureMode))
                    .bounds(inputX, 354, 130, 22).build());
                addRenderableWidget(Button.builder(Component.literal(beam() ? "Beam: On" : "Beam: Off"), button -> toggleBeam())
                    .bounds(inputX + 138, 354, inputWidth - 138, 22).build());
                addRenderableWidget(Button.builder(Component.literal("Capture in world (" + captureKeyName() + ")"), button -> armWorldCapture())
                    .bounds(inputX, 382, 210, 22).build());
            }
        }

        int bottomY = height - 31;
        addRenderableWidget(Button.builder(Component.literal("Add Blank"), button -> addBlank())
            .bounds(left, bottomY, Math.min(94, listWidth), 20).build());
        addRenderableWidget(Button.builder(Component.literal("Remove"), button -> remove())
            .bounds(left + Math.min(100, listWidth), bottomY, Math.max(60, listWidth - 100), 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> finish())
            .bounds(width - 104, bottomY, 96, 20).build());
    }

    private EditBox createInput(String label, int x, int y, int width, String value) {
        EditBox input = new EditBox(font, x, y, width, 20, Component.literal(label));
        input.setMaxLength(256);
        input.setValue(value);
        addRenderableWidget(input);
        return input;
    }

    private void switchTab(boolean nextCaptureTab) {
        if (!saveCurrent()) return;
        captureTab = nextCaptureTab;
        rebuild();
    }

    private String currentText(String key, String fallback) {
        if (selected < 0 || selected >= waypoints().size()) return fallback;
        JsonObject entry = waypoints().get(selected).getAsJsonObject();
        return entry.has(key) ? entry.get(key).getAsString() : fallback;
    }

    private String coordinate(int component) {
        if (selected < 0 || selected >= waypoints().size()) return "0";
        JsonArray position = waypoints().get(selected).getAsJsonObject().getAsJsonArray("position");
        return position != null && position.size() > component ? position.get(component).getAsString() : "0";
    }

    private String currentRadius() {
        return currentText("radius", "4");
    }

    private boolean beam() {
        return !waypoint.has("beam") || waypoint.get("beam").getAsBoolean();
    }

    private boolean saveCurrent() {
        if (selected < 0 || selected >= waypoints().size()) return true;
        if (name == null || x == null || y == null || z == null || radius == null) return true;
        try {
            double px = Double.parseDouble(x.getValue().trim());
            double py = Double.parseDouble(y.getValue().trim());
            double pz = Double.parseDouble(z.getValue().trim());
            int r = Integer.parseInt(radius.getValue().trim());
            if (r < 0) throw new NumberFormatException();
            JsonObject entry = waypoints().get(selected).getAsJsonObject();
            entry.addProperty("text", name.getValue());
            JsonArray position = new JsonArray();
            position.add(px);
            position.add(py);
            position.add(pz);
            entry.add("position", position);
            entry.addProperty("radius", r);
            status = "";
            return true;
        } catch (NumberFormatException exception) {
            status = "Coordinates must be numbers and radius must be a non-negative whole number.";
            return false;
        }
    }

    private void addBlank() {
        if (!saveCurrent()) return;
        JsonObject entry = new JsonObject();
        entry.addProperty("text", "Waypoint " + (waypoints().size() + 1));
        JsonArray position = new JsonArray();
        position.add(0);
        position.add(0);
        position.add(0);
        entry.add("position", position);
        entry.addProperty("radius", 4);
        waypoints().add(entry);
        selected = waypoints().size() - 1;
        persist();
        rebuild();
    }

    private void remove() {
        if (selected < 0 || selected >= waypoints().size()) return;
        if (parent instanceof GuideEditorScreen editor && stepIndex >= 0) {
            editor.waypointRemoved(editor.draft().stepId(stepIndex), selected);
        } else if (parent instanceof GuideStepEditorScreen editor) {
            editor.waypointRemoved(selected);
        }
        waypoints().remove(selected);
        selected = waypoints().isEmpty() ? -1 : Math.min(selected, waypoints().size() - 1);
        waypoint.addProperty("index", Math.min(waypoint.has("index") ? waypoint.get("index").getAsInt() : 0,
            Math.max(0, waypoints().size() - 1)));
        persist();
        rebuild();
    }

    private void capture(CaptureMode mode) {
        if (!saveCurrent()) return;
        Minecraft client = Client.MINECRAFT;
        if (client.player == null || client.level == null) {
            status = "Join a world before capturing a location.";
            return;
        }
        Vec3 position;
        String label = "Waypoint " + (waypoints().size() + 1);
        HitResult hit = client.hitResult;
        switch (mode) {
            case PLAYER -> position = client.player.position();
            case BLOCK -> {
                if (!(hit instanceof BlockHitResult block)) {
                    status = "Look at a block first.";
                    return;
                }
                var blockPos = block.getBlockPos();
                position = new Vec3(blockPos.getX(), blockPos.getY(), blockPos.getZ());
            }
            case HIT -> {
                if (!(hit instanceof BlockHitResult block)) {
                    status = "Look at a block first.";
                    return;
                }
                position = block.getLocation();
            }
            case ENTITY -> {
                if (!(hit instanceof EntityHitResult entityHit)) {
                    status = "Look at an entity first.";
                    return;
                }
                position = entityHit.getEntity().position();
                label = entityHit.getEntity().getType().getDescription().getString();
            }
            default -> throw new IllegalStateException("Unexpected capture mode");
        }

        JsonObject entry = new JsonObject();
        entry.addProperty("text", label);
        JsonArray coordinates = new JsonArray();
        coordinates.add(position.x);
        coordinates.add(position.y);
        coordinates.add(position.z);
        entry.add("position", coordinates);
        entry.addProperty("radius", 4);
        waypoints().add(entry);
        selected = waypoints().size() - 1;
        status = String.format(Locale.ROOT, "Captured %s at %.2f, %.2f, %.2f (%s).",
            label, position.x, position.y, position.z, client.level.dimension().identifier());
        persist();
        rebuild();
    }

    private void cycleCaptureMode() {
        CaptureMode[] modes = CaptureMode.values();
        captureMode = modes[(captureMode.ordinal() + 1) % modes.length];
        rebuild();
    }

    private void armWorldCapture() {
        if (!saveCurrent()) return;
        GuideCaptureController.arm(() -> {
            capture(captureMode);
            Client.MINECRAFT.setScreenAndShow(this);
        });
        Client.MINECRAFT.setScreenAndShow(null);
        ChatLib.chat("§eGuide capture armed. Move/look at the target, then press " + captureKeyName() + " to capture.");
    }

    private static String captureKeyName() {
        return KeyBindings.EDITOR_CAPTURE == null ? "V" : KeyBindings.EDITOR_CAPTURE.getTranslatedKeyMessage().getString();
    }

    private enum CaptureMode {
        PLAYER("Player Position", "Player"),
        BLOCK("Block Coordinates", "Block"),
        HIT("Exact Block Hit", "Hit"),
        ENTITY("Targeted Entity", "Entity");

        final String label;
        final String compact;
        CaptureMode(String label, String compact) {
            this.label = label;
            this.compact = compact;
        }

        String shortLabel() {
            return "Mode: " + compact;
        }
    }

    private void toggleBeam() {
        if (!saveCurrent()) return;
        waypoint.addProperty("beam", !beam());
        persist();
        rebuild();
    }

    private void finish() {
        if (!saveCurrent()) return;
        persist();
        closeEditor();
    }

    private void closeEditor() {
        if (parent instanceof GuideEditorScreen editor) {
            editor.draft().discardLastCheckpointIfUnchanged();
            editor.rebuild();
        }
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    private void persist() {
        if (waypoints().isEmpty() && !existingWaypoint) step.remove("waypoint");
        else step.add("waypoint", waypoint);
    }

    @Override
    public void onClose() {
        GuideCaptureController.cancel();
        if (!saveCurrent()) {
            Client.MINECRAFT.setScreenAndShow(this);
            return;
        }
        persist();
        closeEditor();
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    private int listWidth() {
        return Math.max(100, Math.min(210, width / 4));
    }

    private int inputX() {
        return 14 + listWidth() + (width < 430 ? 16 : 26);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int listX = 14;
        int listY = 62;
        int listWidth = listWidth();
        int visible = Math.max(1, (height - 110) / 28);
        if (event.button() == 0 && event.x() >= listX && event.x() < listX + listWidth &&
            event.y() >= listY && event.y() < listY + visible * 28) {
            int index = (int) ((event.y() - listY) / 28) + listOffset;
            if (index >= 0 && index < waypoints().size() && saveCurrent()) {
                selected = index;
                rebuild();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 110) / 28);
        listOffset = Math.max(0, Math.min(listOffset - (int) Math.signum(scrollY),
            Math.max(0, waypoints().size() - visible)));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Waypoints for Step " + (stepIndex + 1), width / 2, 20, 0xFFFFFFFF);
        int listWidth = listWidth();
        int visible = Math.max(1, (height - 110) / 28);
        for (int i = 0; i < visible && i + listOffset < waypoints().size(); i++) {
            int index = i + listOffset;
            int y = 62 + i * 28;
            graphics.fill(14, y, 14 + listWidth, y + 24, index == selected ? 0xFF496C9D : 0xFF282828);
            JsonObject entry = waypoints().get(index).getAsJsonObject();
            String text = entry.has("text") ? entry.get("text").getAsString() : "Waypoint";
            graphics.text(font, (index + 1) + ". " + text, 19, y + 7, 0xFFFFFFFF);
        }
        int inputX = inputX();
        boolean compact = height < 420;
        if (compact && !captureTab) {
            graphics.text(font, "Name", inputX, 51, 0xFFE0E0E0);
            graphics.text(font, "X", inputX, 77, 0xFFE0E0E0);
            graphics.text(font, "Y", inputX, 103, 0xFFE0E0E0);
            graphics.text(font, "Z", inputX, 129, 0xFFE0E0E0);
            graphics.text(font, "Radius", inputX, 155, 0xFFE0E0E0);
        } else if (!compact) {
            graphics.text(font, "Name", inputX, 67, 0xFFE0E0E0);
            graphics.text(font, "X", inputX, 116, 0xFFE0E0E0);
            graphics.text(font, "Y", inputX, 165, 0xFFE0E0E0);
            graphics.text(font, "Z", inputX, 214, 0xFFE0E0E0);
            graphics.text(font, "Radius", inputX, 263, 0xFFE0E0E0);
        }
        String dimension = Client.MINECRAFT.level == null ? "No world" : Client.MINECRAFT.level.dimension().identifier().toString();
        if (compact && captureTab) graphics.text(font, "World: " + dimension, inputX, 54, 0xFFAAAAAA);
        else if (!compact) graphics.text(font, "Capture context: " + dimension, inputX, height - 73, 0xFFAAAAAA);
        int statusY = compact ? height - (captureTab ? 53 : 45) : height - 54;
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, statusY, 0xFF88FF88);
    }

}
