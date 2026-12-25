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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Stores reusable editor-only folders and sequences containing ordinary guide steps. */
public final class GuideLibraryStore {
    public static final Path DIRECTORY = Path.of("config", "bingohelper", "guides", "library");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");

    private GuideLibraryStore() {}

    public static List<Path> list() throws IOException {
        Files.createDirectories(DIRECTORY);
        try (var files = Files.list(DIRECTORY)) {
            return files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(".json"))
                .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                .toList();
        }
    }

    public static JsonObject load(Path path) throws IOException {
        return parse(Files.readString(resolve(path.getFileName().toString())));
    }

    public static void save(String fileName, JsonObject item) throws IOException {
        parse(GSON.toJson(item));
        Path target = resolve(fileName);
        Files.createDirectories(DIRECTORY);
        Path temporary = Files.createTempFile(DIRECTORY, ".library-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(item));
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static JsonObject create(String name, String description, String category,
                                    List<String> tags, JsonObject root) {
        JsonObject item = new JsonObject();
        item.addProperty("formatVersion", 1);
        item.addProperty("name", name);
        item.addProperty("description", description);
        item.addProperty("category", category);
        item.addProperty("createdAt", System.currentTimeMillis());
        JsonArray tagArray = new JsonArray();
        tags.stream().map(String::trim).filter(tag -> !tag.isEmpty()).distinct().forEach(tagArray::add);
        item.add("tags", tagArray);
        item.add("root", root.deepCopy());
        return item;
    }

    public static JsonObject parse(String json) {
        JsonObject item = JsonParser.parseString(json).getAsJsonObject();
        if (!item.has("formatVersion") || item.get("formatVersion").getAsInt() != 1 ||
            !stringProperty(item, "name") || !stringProperty(item, "description") ||
            !stringProperty(item, "category") || !item.has("tags") || !item.get("tags").isJsonArray() ||
            !item.has("root") || !item.get("root").isJsonObject()) {
            throw new IllegalArgumentException("Unsupported guide library item format.");
        }
        for (JsonElement tag : item.getAsJsonArray("tags")) {
            if (!tag.isJsonPrimitive() || !tag.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Library tags must be strings.");
            }
        }
        GuideProjectStore.validateTemplate(item.getAsJsonObject("root"));
        return item;
    }

    private static boolean stringProperty(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() &&
            object.getAsJsonPrimitive(key).isString();
    }

    public static String fileName(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-")
            .replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        if (base.isBlank()) throw new IllegalArgumentException("Library name must contain a letter or number.");
        if (base.length() > 80) base = base.substring(0, 80);
        return base + ".json";
    }

    public static void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolve(fileName));
    }

    private static Path resolve(String fileName) {
        String base = fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
        String safe = base.toLowerCase(Locale.ROOT);
        if (!SAFE_NAME.matcher(safe).matches()) throw new IllegalArgumentException("Invalid library filename.");
        Path directory = DIRECTORY.toAbsolutePath().normalize();
        Path target = directory.resolve(safe + ".json").normalize();
        if (!target.getParent().equals(directory)) throw new IllegalArgumentException("Library path is outside the library folder.");
        return target;
    }
}
