package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Caches NEU item names for editor search without using names as runtime identifiers. */
public final class ItemCatalogStore {
    public static final Path CACHE_FILE = Path.of("config", "bingohelper", "guides", "items.json");
    public static final Path LOCAL_NEU_ITEMS = Path.of("config", "notenoughupdates", "repo", "items");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern FORMATTING = Pattern.compile("§[0-9A-FK-ORX]", Pattern.CASE_INSENSITIVE);

    private ItemCatalogStore() {}

    public static List<Item> search(String query) throws IOException {
        JsonArray items = load();
        String needle = query.trim().toLowerCase(Locale.ROOT);
        List<Item> results = new ArrayList<>();
        for (var element : items) {
            JsonObject item = element.getAsJsonObject();
            String id = item.get("id").getAsString();
            String name = item.get("name").getAsString();
            if (needle.isEmpty() || id.toLowerCase(Locale.ROOT).contains(needle) ||
                cleanName(name).toLowerCase(Locale.ROOT).contains(needle)) {
                results.add(new Item(id, cleanName(name), lore(item)));
            }
        }
        return results;
    }

    public static List<String> loreFor(String id) throws IOException {
        for (Item item : search(id)) if (item.id().equals(id)) return item.lore();
        return List.of();
    }

    public static ImportResult importLocalNeuRepository() throws IOException {
        if (!Files.isDirectory(LOCAL_NEU_ITEMS)) {
            throw new IOException("NEU items were not found at " + LOCAL_NEU_ITEMS + ".");
        }
        Map<String, Item> imported = new LinkedHashMap<>();
        int skipped = 0;
        try (var files = Files.list(LOCAL_NEU_ITEMS)) {
            for (Path file : files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(".json"))
                .sorted(Comparator.comparing(path -> path.getFileName().toString())).toList()) {
                try {
                    Item item = parseNeuItem(Files.readString(file));
                    imported.put(item.id(), item);
                } catch (RuntimeException exception) {
                    skipped++;
                }
            }
        }
        if (imported.isEmpty()) throw new IOException("No valid NEU item records were found.");

        JsonArray cache = new JsonArray();
        for (Item item : imported.values()) {
            JsonObject json = new JsonObject();
            json.addProperty("id", item.id());
            json.addProperty("name", item.name());
            json.addProperty("source", "NEU-REPO");
            JsonArray lore = new JsonArray();
            item.lore().forEach(lore::add);
            json.add("lore", lore);
            cache.add(json);
        }
        save(cache);
        return new ImportResult(imported.size(), skipped);
    }

    static Item parseNeuItem(String json) {
        JsonObject item = JsonParser.parseString(json).getAsJsonObject();
        if (!isString(item, "internalname") || !isString(item, "displayname") ||
            item.get("internalname").getAsString().isBlank()) {
            throw new IllegalArgumentException("NEU item requires internalname and displayname strings.");
        }
        List<String> lore = new ArrayList<>();
        if (item.has("lore") && item.get("lore").isJsonArray()) {
            for (var line : item.getAsJsonArray("lore")) {
                if (line.isJsonPrimitive() && line.getAsJsonPrimitive().isString()) {
                    lore.add(cleanName(line.getAsString()));
                }
            }
        }
        return new Item(item.get("internalname").getAsString(), cleanName(item.get("displayname").getAsString()),
            List.copyOf(lore));
    }

    private static JsonArray load() throws IOException {
        if (!Files.exists(CACHE_FILE)) return new JsonArray();
        try {
            JsonObject root = JsonParser.parseString(Files.readString(CACHE_FILE)).getAsJsonObject();
            if (!root.has("formatVersion") || root.get("formatVersion").getAsInt() != 1 ||
                !root.has("items") || !root.get("items").isJsonArray()) {
                throw new IllegalArgumentException("Unsupported cached item catalog format.");
            }
            for (var element : root.getAsJsonArray("items")) {
                if (!element.isJsonObject() || !isString(element.getAsJsonObject(), "id") ||
                    !isString(element.getAsJsonObject(), "name") ||
                    (element.getAsJsonObject().has("lore") && !element.getAsJsonObject().get("lore").isJsonArray())) {
                    throw new IllegalArgumentException("A cached item entry is malformed.");
                }
                if (element.getAsJsonObject().has("lore")) {
                    for (var line : element.getAsJsonObject().getAsJsonArray("lore")) {
                        if (!line.isJsonPrimitive() || !line.getAsJsonPrimitive().isString()) {
                            throw new IllegalArgumentException("Cached item lore must contain strings.");
                        }
                    }
                }
            }
            return root.getAsJsonArray("items");
        } catch (RuntimeException exception) {
            throw new IOException("Cached NEU item data is invalid: " + exception.getMessage(), exception);
        }
    }

    private static void save(JsonArray items) throws IOException {
        JsonObject root = new JsonObject();
        root.addProperty("formatVersion", 1);
        root.addProperty("source", "NEU-REPO");
        root.addProperty("updatedAt", System.currentTimeMillis());
        root.add("items", items);
        Path file = CACHE_FILE.toAbsolutePath().normalize();
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), ".items-", ".tmp");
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

    private static boolean isString(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() &&
            object.getAsJsonPrimitive(key).isString();
    }

    private static String cleanName(String name) {
        return FORMATTING.matcher(name).replaceAll("").trim();
    }

    private static List<String> lore(JsonObject item) {
        List<String> result = new ArrayList<>();
        if (item.has("lore") && item.get("lore").isJsonArray()) {
            for (var line : item.getAsJsonArray("lore")) result.add(line.getAsString());
        }
        return List.copyOf(result);
    }

    public record Item(String id, String name, List<String> lore) {}
    public record ImportResult(int imported, int skipped) {}
}
