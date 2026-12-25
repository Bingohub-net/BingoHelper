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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Stores reusable enchantment and reforge requirement maps outside runtime guide JSON. */
public final class GuideRequirementSetStore {
    public static final Path DIRECTORY = Path.of("config", "bingohelper", "guides", "item-sets");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");

    private GuideRequirementSetStore() {}

    public static List<Path> list(String type) throws IOException {
        Files.createDirectories(DIRECTORY);
        try (var files = Files.list(DIRECTORY)) {
            List<Path> paths = files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().endsWith(".json"))
                .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                .toList();
            List<Path> matches = new ArrayList<>();
            for (Path path : paths) {
                try {
                    if (parse(Files.readString(path)).get("type").getAsString().equals(type)) matches.add(path);
                } catch (RuntimeException exception) {
                    throw new IOException("Invalid saved item requirement set: " + path.getFileName(), exception);
                }
            }
            return matches;
        }
    }

    public static JsonObject load(Path path) throws IOException {
        return parse(Files.readString(resolve(path.getFileName().toString())));
    }

    public static void save(String fileName, JsonObject set) throws IOException {
        parse(GSON.toJson(set));
        Path target = resolve(fileName);
        Files.createDirectories(DIRECTORY);
        Path temporary = Files.createTempFile(DIRECTORY, ".item-set-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(set));
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static JsonObject create(String name, String type, JsonObject items) {
        JsonObject set = new JsonObject();
        set.addProperty("formatVersion", 1);
        set.addProperty("name", name);
        set.addProperty("type", type);
        set.addProperty("createdAt", System.currentTimeMillis());
        set.add("items", items.deepCopy());
        return set;
    }

    public static JsonObject parse(String json) {
        JsonObject set = JsonParser.parseString(json).getAsJsonObject();
        if (!set.has("formatVersion") || set.get("formatVersion").getAsInt() != 1 ||
            !set.has("name") || !isString(set.get("name")) ||
            !set.has("type") || !isString(set.get("type")) ||
            !set.has("items") || !set.get("items").isJsonObject()) {
            throw new IllegalArgumentException("Unsupported item requirement set format.");
        }
        String type = set.get("type").getAsString();
        if (!type.equals("enchant") && !type.equals("reforge")) {
            throw new IllegalArgumentException("Item set type must be enchant or reforge.");
        }
        for (var entry : set.getAsJsonObject("items").entrySet()) {
            if (!entry.getValue().isJsonArray()) throw new IllegalArgumentException("Each item set value must be a string array.");
            for (JsonElement value : entry.getValue().getAsJsonArray()) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("Item set values must be strings.");
                }
            }
        }
        return set;
    }

    private static boolean isString(JsonElement value) {
        return value.isJsonPrimitive() && value.getAsJsonPrimitive().isString();
    }

    public static String fileName(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-")
            .replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        if (base.isBlank()) throw new IllegalArgumentException("Set name must contain a letter or number.");
        if (base.length() > 80) base = base.substring(0, 80);
        return base + ".json";
    }

    public static void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolve(fileName));
    }

    private static Path resolve(String fileName) {
        String base = fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
        String safe = base.toLowerCase(Locale.ROOT);
        if (!SAFE_NAME.matcher(safe).matches()) throw new IllegalArgumentException("Invalid item set filename.");
        Path directory = DIRECTORY.toAbsolutePath().normalize();
        Path target = directory.resolve(safe + ".json").normalize();
        if (!target.getParent().equals(directory)) throw new IllegalArgumentException("Item set path is outside the item set folder.");
        return target;
    }
}
