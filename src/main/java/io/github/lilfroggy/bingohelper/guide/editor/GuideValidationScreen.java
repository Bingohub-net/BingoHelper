package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.util.ClipboardUtils;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Presents export-blocking schema errors separately from advisory checks. */
final class GuideValidationScreen extends Screen {
    private final Screen parent;
    private final GuideDraft draft;
    private final List<String> errors;
    private final List<String> warnings;
    private final List<String> information;
    private int offset;
    private String status = "";

    GuideValidationScreen(Screen parent, GuideDraft draft) {
        super(Component.literal("Validate Guide"));
        this.parent = parent;
        this.draft = draft;
        this.errors = GuideDraftStore.validationErrors(draft.toJson());
        this.warnings = warnings(draft);
        this.information = information(parent);
    }

    private static List<String> information(Screen parent) {
        List<String> information = new ArrayList<>();
        if (!(parent instanceof GuideEditorScreen editor) || editor.project() == null) return information;
        try {
            Set<String> referenced = new HashSet<>();
            JsonObject references = editor.project().has("placeRefs") &&
                editor.project().get("placeRefs").isJsonObject()
                ? editor.project().getAsJsonObject("placeRefs") : new JsonObject();
            for (var referenceEntry : references.entrySet()) {
                JsonElement stepReferences = referenceEntry.getValue();
                if (!stepReferences.isJsonArray()) continue;
                for (JsonElement element : stepReferences.getAsJsonArray()) {
                    if (element.isJsonObject() && element.getAsJsonObject().has("placeId")) {
                        referenced.add(element.getAsJsonObject().get("placeId").getAsString());
                    }
                }
            }
            int unusedManualPlaces = 0;
            long newestImport = 0;
            for (JsonElement element : PlaceCatalogStore.load()) {
                if (!element.isJsonObject()) continue;
                JsonObject place = element.getAsJsonObject();
                if (place.has("source") && place.get("source").getAsString().equals("manual")) {
                    if (place.has("id") && !referenced.contains(place.get("id").getAsString())) unusedManualPlaces++;
                } else if (place.has("updatedAt") && place.get("updatedAt").isJsonPrimitive() &&
                    place.getAsJsonPrimitive("updatedAt").isNumber()) {
                    newestImport = Math.max(newestImport, place.get("updatedAt").getAsLong());
                }
            }
            if (unusedManualPlaces > 0) {
                information.add(unusedManualPlaces + " saved custom place(s) are not referenced by this guide.");
            }
            if (newestImport > 0) {
                long ageDays = Math.max(0, (System.currentTimeMillis() - newestImport) / 86_400_000L);
                information.add("Cached external place data was last updated " + ageDays + " day(s) ago.");
            }
        } catch (IOException | RuntimeException exception) {
            information.add("Saved place usage and import freshness could not be checked.");
        }
        return information;
    }

    private static List<String> warnings(GuideDraft draft) {
        List<String> warnings = new ArrayList<>();
        JsonArray steps = draft.steps();
        Set<String> seenSteps = new HashSet<>();
        Set<String> cachedTargets = new HashSet<>();
        boolean placeCacheAvailable = true;
        boolean hasNavigation = false;
        for (JsonElement element : steps) {
            if (element.isJsonObject() && element.getAsJsonObject().has("navTo")) {
                hasNavigation = true;
                break;
            }
        }
        if (hasNavigation) {
            try {
                JsonArray places = PlaceCatalogStore.load();
                for (JsonElement place : places) {
                    if (!place.isJsonObject()) continue;
                    JsonObject record = place.getAsJsonObject();
                    if (record.has("name")) cachedTargets.add(record.get("name").getAsString().toLowerCase(Locale.ROOT));
                    if (record.has("navTarget")) cachedTargets.add(record.get("navTarget").getAsString().toLowerCase(Locale.ROOT));
                }
            } catch (IOException | RuntimeException exception) {
                placeCacheAvailable = false;
            }
        }
        for (int i = 0; i < steps.size(); i++) {
            JsonObject step = steps.get(i).getAsJsonObject();
            String number = "Step " + (i + 1) + ": ";
            String snapshot = step.toString();
            if (!seenSteps.add(snapshot)) warnings.add(number + "duplicates an earlier step.");
            if (step.has("navTo") && step.get("navTo").isJsonPrimitive()) {
                String target = step.get("navTo").getAsString().trim();
                if (target.isEmpty()) warnings.add(number + "navigation target is blank.");
                else if (placeCacheAvailable && !cachedTargets.contains(target.toLowerCase(Locale.ROOT))) {
                    warnings.add(number + "navigation target is not in the cached place catalog; verify the SkyHanni target.");
                }
            }
            if (step.has("skyblockId") && step.get("skyblockId").isJsonPrimitive()) {
                String id = step.get("skyblockId").getAsString();
                if (!looksLikeItemId(id)) warnings.add(number + "SkyBlock item ID format is unusual; verify it against a real item.");
                else warnings.add(number + "SkyBlock item ID is not verified against a local item catalog.");
            }
            if (step.has("items") && step.get("items").isJsonObject()) {
                boolean hasUnverifiedItemId = false;
                for (var entry : step.getAsJsonObject("items").entrySet()) {
                    if (!looksLikeItemId(entry.getKey())) {
                        warnings.add(number + "item ID '" + entry.getKey() + "' has an unusual format; verify it against a real item.");
                    } else if (!entry.getKey().startsWith("${")) hasUnverifiedItemId = true;
                }
                if (hasUnverifiedItemId) warnings.add(number + "item IDs are not verified against a local item catalog.");
            }
            if (step.has("type") && step.get("type").isJsonPrimitive()) {
                String type = step.get("type").getAsString();
                if (type.equals("enchant")) warnings.add(number + "enchant requirements are lore-matching text, not verified enchantment names.");
                else if (type.equals("reforge")) warnings.add(number + "reforge names are matched against the item's exact modifier; values are not catalog-verified.");
            }
            warnCoordinates(step, number, warnings);
        }
        if (hasNavigation && !placeCacheAvailable) {
            warnings.add("Saved place catalog could not be read; navigation targets were not checked.");
        }
        return warnings;
    }

    private static boolean looksLikeItemId(String value) {
        return value.matches("[A-Z0-9_]+") || value.matches("\\$\\{[a-zA-Z0-9_.-]+}");
    }

    private static void warnCoordinates(JsonObject step, String prefix, List<String> warnings) {
        if (step.has("waypoint") && step.get("waypoint").isJsonObject()) {
            JsonObject waypoint = step.getAsJsonObject("waypoint");
            if (waypoint.has("list") && waypoint.get("list").isJsonArray()) {
                for (JsonElement element : waypoint.getAsJsonArray("list")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject entry = element.getAsJsonObject();
                    if (entry.has("position") && entry.get("position").isJsonArray() &&
                        suspicious(entry.getAsJsonArray("position"))) {
                        warnings.add(prefix + "waypoint coordinates are outside common SkyBlock bounds.");
                        return;
                    }
                }
            }
        }
        for (String property : List.of("outlineEntities")) {
            if (!step.has(property) || !step.get(property).isJsonArray()) continue;
            for (JsonElement element : step.getAsJsonArray(property)) {
                if (element.isJsonObject() && element.getAsJsonObject().has("position") &&
                    element.getAsJsonObject().get("position").isJsonArray() &&
                    suspicious(element.getAsJsonObject().getAsJsonArray("position"))) {
                    warnings.add(prefix + "entity position is outside common SkyBlock bounds.");
                    return;
                }
            }
        }
    }

    private static boolean suspicious(JsonArray position) {
        if (position.size() != 3) return true;
        try {
            double x = position.get(0).getAsDouble();
            double y = position.get(1).getAsDouble();
            double z = position.get(2).getAsDouble();
            return !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) ||
                Math.abs(x) > 30000 || Math.abs(z) > 30000 || y < -64 || y > 512;
        } catch (RuntimeException exception) {
            return true;
        }
    }

    @Override
    protected void init() {
        int bottom = height - 31;
        addRenderableWidget(Button.builder(Component.literal("Export valid guide"), button -> export())
            .bounds(12, bottom, 132, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> Client.MINECRAFT.setScreenAndShow(parent))
            .bounds(width - 80, bottom, 72, 20).build());
    }

    private void export() {
        if (!errors.isEmpty()) {
            status = "Fix blocking errors before export.";
            return;
        }
        ClipboardUtils.setClipboard(draft.toJson());
        status = "Valid guide copied to clipboard. Advisory warnings do not block export.";
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int visible = Math.max(1, (height - 125) / 20);
        offset = Math.max(0, Math.min(Math.max(0, errors.size() + warnings.size() + information.size() - visible),
            offset - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public void onClose() {
        Client.MINECRAFT.setScreenAndShow(parent);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.centeredText(font, "Blocking errors prevent export; advisory warnings are informational.",
            width / 2, 22, 0xFFFFFFFF);
        graphics.fill(12, 40, width - 12, height - 42, 0x80303030);
        int visible = Math.max(1, (height - 125) / 20);
        int total = errors.size() + warnings.size() + information.size();
        for (int row = 0; row < visible && row + offset < total; row++) {
            int index = row + offset;
            String label;
            String message;
            int color;
            if (index < errors.size()) {
                label = "ERROR: ";
                message = errors.get(index);
                color = 0xFFFF7777;
            } else if ((index -= errors.size()) < warnings.size()) {
                label = "WARNING: ";
                message = warnings.get(index);
                color = 0xFFFFCC55;
            } else {
                label = "INFO: ";
                message = information.get(index - warnings.size());
                color = 0xFFAAAAFF;
            }
            graphics.text(font, label + message, 20, 50 + row * 20, color);
        }
        if (total == 0) graphics.text(font, "No blocking errors, advisory warnings, or additional information.",
            20, 52, 0xFF88FF88);
        if (!status.isBlank()) graphics.centeredText(font, status, width / 2, height - 58, 0xFF88FF88);
    }
}
