package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/** Local editor catalog; imported place data is never used by runtime guide detection. */
public final class PlaceCatalogStore {
    public static final Path FILE = Path.of("config", "bingohelper", "guides", "places.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private PlaceCatalogStore() {}

    public static JsonArray load() throws IOException {
        if (!Files.exists(FILE)) return new JsonArray();
        JsonObject root = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
        if (!root.has("formatVersion") || root.get("formatVersion").getAsInt() != 1
            || !root.has("places") || !root.get("places").isJsonArray()) {
            throw new IOException("Saved place catalog has an unsupported format.");
        }
        JsonArray result = new JsonArray();
        for (JsonElement place : root.getAsJsonArray("places")) {
            if (!place.isJsonObject()) throw new IOException("A saved place entry is not an object.");
            result.add(place.deepCopy());
        }
        return result;
    }

    public static void save(JsonArray places) throws IOException {
        JsonObject root = new JsonObject();
        root.addProperty("formatVersion", 1);
        root.add("places", places.deepCopy());
        Path file = FILE.toAbsolutePath().normalize();
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), ".places-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(root));
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static JsonObject createManual(String name, String island, double x, double y, double z,
                                          String navTarget, String npc, String notes) {
        return createManual(name, island, x, y, z, navTarget, npc, notes, "", "");
    }

    public static JsonObject createManual(String name, String island, double x, double y, double z,
                                          String navTarget, String npc, String notes,
                                          String entityType, String skinId) {
        JsonObject place = new JsonObject();
        place.addProperty("id", UUID.randomUUID().toString());
        place.addProperty("name", name);
        place.addProperty("island", island);
        place.addProperty("x", x);
        place.addProperty("y", y);
        place.addProperty("z", z);
        place.addProperty("navTarget", navTarget);
        place.addProperty("npc", npc);
        place.addProperty("notes", notes);
        if (!entityType.isBlank()) place.addProperty("entityType", entityType);
        if (!skinId.isBlank()) place.addProperty("skinId", skinId);
        place.addProperty("source", "manual");
        place.addProperty("updatedAt", System.currentTimeMillis());
        return place;
    }

    public static void upsert(JsonArray places, JsonObject place) {
        String id = place.get("id").getAsString();
        for (int i = 0; i < places.size(); i++) {
            JsonObject current = places.get(i).getAsJsonObject();
            if (id.equals(current.get("id").getAsString())) {
                places.set(i, place.deepCopy());
                return;
            }
        }
        places.add(place.deepCopy());
    }

    public static int mergeImported(JsonArray places, JsonArray imported) {
        int changed = 0;
        for (JsonElement element : imported) {
            JsonObject update = element.getAsJsonObject();
            String id = update.get("id").getAsString();
            int existingIndex = -1;
            boolean isManual = false;
            for (int i = 0; i < places.size(); i++) {
                JsonObject current = places.get(i).getAsJsonObject();
                if (!id.equals(current.get("id").getAsString())) continue;
                existingIndex = i;
                isManual = current.has("source") && current.get("source").getAsString().equals("manual");
                break;
            }
            if (isManual) continue;
            if (existingIndex < 0) places.add(update.deepCopy());
            else places.set(existingIndex, update.deepCopy());
            changed++;
        }
        return changed;
    }

    public static boolean hasCoordinates(JsonObject place) {
        return isFiniteNumber(place.get("x")) && isFiniteNumber(place.get("y")) && isFiniteNumber(place.get("z"));
    }

    private static boolean isFiniteNumber(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) return false;
        double number = element.getAsDouble();
        return Double.isFinite(number);
    }
}
