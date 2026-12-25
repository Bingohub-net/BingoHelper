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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Stores editor-only action templates separately from runtime-compatible guide files. */
public final class QuickActionStore {
    public static final Path DIRECTORY = Path.of("config", "bingohelper", "guides", "quick-actions");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([a-zA-Z0-9_.-]+)}");

    private QuickActionStore() {}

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

    public static JsonObject parse(String json) {
        JsonObject action = JsonParser.parseString(json).getAsJsonObject();
        if (!action.has("formatVersion") || action.get("formatVersion").getAsInt() != 1
            || !action.has("name") || !action.get("name").isJsonPrimitive()
            || !action.getAsJsonPrimitive("name").isString()
            || !action.has("steps") || !action.get("steps").isJsonArray()) {
            throw new IllegalArgumentException("This is not a supported BingoHelper Quick Action.");
        }
        for (var step : action.getAsJsonArray("steps")) {
            if (!step.isJsonObject()) throw new IllegalArgumentException("Each action step must be an object.");
        }
        return action;
    }

    public static Path save(String fileName, JsonObject action) throws IOException {
        parse(GSON.toJson(action));
        Path target = resolve(fileName);
        Files.createDirectories(DIRECTORY);
        Path temporary = Files.createTempFile(DIRECTORY, ".action-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(action));
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
        return target;
    }

    public static JsonObject create(String name) {
        JsonObject action = new JsonObject();
        action.addProperty("formatVersion", 1);
        action.addProperty("name", name);
        action.addProperty("description", "");
        action.addProperty("category", "General");
        action.addProperty("createdAt", System.currentTimeMillis());
        action.add("tags", new JsonArray());
        action.add("steps", new JsonArray());
        return action;
    }

    public static Set<String> placeholders(JsonArray steps) {
        Set<String> result = new LinkedHashSet<>();
        var matcher = PLACEHOLDER.matcher(steps.toString());
        while (matcher.find()) result.add(matcher.group(1));
        return result;
    }

    public static JsonArray resolveTemplates(JsonArray templates, Map<String, String> values) {
        JsonArray result = new JsonArray();
        for (var template : templates) result.add(resolveTemplate(template, values));
        return result;
    }

    private static com.google.gson.JsonElement resolveTemplate(
        com.google.gson.JsonElement element, Map<String, String> values
    ) {
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (var entry : element.getAsJsonObject().entrySet()) {
                result.add(replaceText(entry.getKey(), values), resolveTemplate(entry.getValue(), values));
            }
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (var child : element.getAsJsonArray()) result.add(resolveTemplate(child, values));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return new com.google.gson.JsonPrimitive(replaceText(element.getAsString(), values));
        }
        return element.deepCopy();
    }

    private static String replaceText(String text, Map<String, String> values) {
        for (var entry : values.entrySet()) text = text.replace("${" + entry.getKey() + "}", entry.getValue());
        return text;
    }

    public static String fileName(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-")
            .replaceAll("^[^a-z0-9]+|[^a-z0-9]+$", "");
        if (base.isBlank()) throw new IllegalArgumentException("Action name must contain a letter or number.");
        if (base.length() > 80) base = base.substring(0, 80);
        return base + ".json";
    }

    public static void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolve(fileName));
    }

    private static Path resolve(String fileName) {
        String base = fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
        String safe = base.toLowerCase(Locale.ROOT);
        if (!SAFE_NAME.matcher(safe).matches()) throw new IllegalArgumentException("Invalid Quick Action filename.");
        Path directory = DIRECTORY.toAbsolutePath().normalize();
        Path target = directory.resolve(safe + ".json").normalize();
        if (!target.getParent().equals(directory)) throw new IllegalArgumentException("Action path is outside the action folder.");
        return target;
    }
}
