package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.guide.GuideData;
import io.github.lilfroggy.bingohelper.guide.GuideParser;
import io.github.lilfroggy.bingohelper.guide.step.Step;
import io.github.lilfroggy.bingohelper.util.ChatLib;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A read-only preview that deserializes steps through the runtime guide parser. */
final class GuidePreviewScreen extends Screen {
    private final Screen parent;
    private final GuideDraft draft;
    private final int startIndex;
    private final Step[] runtimeSteps;
    private final List<String> validationErrors;
    private int testIndex;
    private int fullGuideOffset;
    private boolean fullGuide;

    GuidePreviewScreen(Screen parent, GuideDraft draft, int startIndex) {
        super(Component.literal("Guide Preview"));
        this.parent = parent;
        this.draft = draft;
        this.startIndex = startIndex >= 0 && startIndex < draft.steps().size() ? startIndex : 0;
        this.testIndex = this.startIndex;
        this.validationErrors = GuideDraftStore.validationErrors(draft.toJson());
        Step[] parsed = null;
        if (validationErrors.isEmpty()) {
            GuideData data = GuideParser.toGuideData(draft.toJson());
            if (data != null) parsed = data.steps();
        }
        this.runtimeSteps = parsed;
    }

    @Override
    protected void init() {
        boolean compact = width < 460;
        int bottom = height - (compact ? 58 : 31);
        int previousWidth = compact ? 56 : 76;
        int nextWidth = compact ? 48 : 60;
        int testWidth = compact ? 100 : 126;
        int fullWidth = compact ? 76 : 92;
        addRenderableWidget(Button.builder(Component.literal(compact ? "Prev" : "Previous"), button -> move(-1))
            .bounds(compact ? 12 : 12, bottom, previousWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Next"), button -> move(1))
            .bounds(compact ? 72 : 92, bottom, nextWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(compact ? "Test selected" : "Test from selected"), button -> {
            fullGuide = false;
            testIndex = startIndex;
        }).bounds(compact ? 124 : 156, bottom, testWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(fullGuide ? "Selected" : "Full Guide"), button -> {
            fullGuide = !fullGuide;
            fullGuideOffset = 0;
            rebuild();
        }).bounds(compact ? 228 : 286, bottom, fullWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width - 80, height - 31, 72, 20).build());
    }

    private void move(int direction) {
        if (runtimeSteps == null || runtimeSteps.length == 0) return;
        testIndex = Math.max(0, Math.min(runtimeSteps.length - 1, testIndex + direction));
    }

    private void rebuild() {
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!fullGuide || runtimeSteps == null) return super.mouseScrolled(x, y, scrollX, scrollY);
        int visibleRows = Math.max(1, (height - 100) / 58);
        fullGuideOffset = Math.max(0, Math.min(Math.max(0, runtimeSteps.length - visibleRows),
            fullGuideOffset - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Read-only preview — steps use BingoHelper's runtime deserializer and formatting",
            width / 2, 22, 0xFFFFFFFF);
        boolean compact = width < 460;
        graphics.fill(12, 42, width - 12, height - (compact ? 67 : 40), 0x80303030);
        if (!validationErrors.isEmpty()) {
            graphics.text(font, "This guide is not valid for export yet:", 22, 54, 0xFFFF7777);
            for (int i = 0; i < Math.min(6, validationErrors.size()); i++) {
                graphics.text(font, validationErrors.get(i), 22, 74 + i * 18, 0xFFFFAAAA);
            }
            return;
        }
        if (runtimeSteps == null) {
            graphics.text(font, "The runtime parser could not load this guide.", 22, 54, 0xFFFF7777);
            return;
        }
        if (fullGuide) {
            graphics.text(font, "Complete guide · " + runtimeSteps.length + " steps", 22, 50, 0xFFFFCC55);
            int visibleRows = Math.max(1, (height - 100) / 58);
            for (int row = 0; row < visibleRows && row + fullGuideOffset < runtimeSteps.length; row++) {
                int index = row + fullGuideOffset;
                Step step = runtimeSteps[index];
                int y = 72 + row * 58;
                graphics.text(font, (index + 1) + ". " + step.type, 22, y, 0xFFE0E0E0);
                drawFormattedLines(graphics, stepInstruction(step), 32, y + 18, width - 64, 2);
            }
            return;
        }
        if (runtimeSteps.length == 0) {
            graphics.text(font, "This guide has no steps.", 22, 54, 0xFFE0E0E0);
            return;
        }
        testIndex = Math.min(testIndex, runtimeSteps.length - 1);
        Step step = runtimeSteps[testIndex];
        JsonObject source = draft.step(testIndex);
        graphics.text(font, "Test preview · step " + (testIndex + 1) + " / " + runtimeSteps.length +
            " · original guide unchanged", 22, 52, 0xFFFFCC55);
        drawFormattedLines(graphics, stepInstruction(step), 22, 78, width - 44, 6);
        int y = 184;
        if (step.command() != null && !step.command().isBlank()) {
            graphics.text(font, "Command: " + step.command(), 22, y, 0xFFAAAAFF);
            y += 18;
        }
        if (step.navTo != null) {
            graphics.text(font, "Navigation: " + step.navTo, 22, y, 0xFFAAAAFF);
            y += 18;
        } else if (source.has("navTo")) {
            graphics.text(font, "Navigation: " + source.get("navTo").getAsString(), 22, y, 0xFFAAAAFF);
            y += 18;
        }
        for (String property : List.of("waypoint", "outlineEntities", "highlightSlots")) {
            if (!source.has(property)) continue;
            graphics.text(font, property + ": " + shorten(source.get(property).toString(), Math.max(24, (width - 54) / 6)),
                22, y, 0xFFCCCCCC);
            y += 18;
        }
        graphics.text(font, "Use Previous/Next to test the sequence. Reset returns to the selected step.",
            22, height - (compact ? 76 : 58), 0xFF888888);
    }

    private String stepInstruction(Step step) {
        try {
            return step.instruction();
        } catch (RuntimeException exception) {
            return step.globallyFormatted();
        }
    }

    private void drawFormattedLines(GuiGraphicsExtractor graphics, String text, int x, int y, int width, int maxLines) {
        List<String> lines = new ArrayList<>(List.of(text.split("\\n", -1)));
        if (lines.isEmpty()) lines.add("");
        int limit = Math.max(8, width / 6);
        for (int i = 0; i < Math.min(lines.size(), maxLines); i++) {
            String line = shorten(lines.get(i), limit);
            graphics.text(font, Component.literal(ChatLib.replaceAmpersands(line)), x, y + i * 15, 0xFFFFFFFF);
        }
        if (lines.size() > maxLines) graphics.text(font, "…", x, y + maxLines * 15, 0xFFAAAAAA);
    }

    private static String shorten(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, Math.max(0, limit - 1)) + "…";
    }
}
