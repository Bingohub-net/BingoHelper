package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.lilfroggy.bingohelper.http.HttpUtils;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/** Imports source data without coupling catalog entries to BingoHelper runtime detection. */
public final class PlaceDataUpdater {
    private static final String NEU_CONTACTS =
        "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/abiphone.json";
    private static final String SKYHANNI_GRAPHS =
        "https://api.github.com/repos/SkyHanniStudios/SkyHanni-REPO/contents/constants/island_graphs?per_page=100";
    private static final String SKYHANNI_HOPPITY =
        "https://raw.githubusercontent.com/SkyHanniStudios/SkyHanni-REPO/main/constants/HoppityEggLocations.json";

    private PlaceDataUpdater() {}

    public static void update(Consumer<String> onStatus) {
        UpdateRun run = new UpdateRun(onStatus, 3);
        HttpUtils.sendAsync(NEU_CONTACTS, response -> {
            try {
                requireSuccess(response, "NEU contacts");
                run.importAll(parseNeu(JsonParser.parseString(response.body()).getAsJsonObject()));
                run.sourceSucceeded();
                run.report("Imported NEU contact coordinates.");
            } catch (RuntimeException exception) {
                run.fail("NEU contacts: " + safeMessage(exception));
            } finally {
                run.sourceFinished();
            }
        }, error -> {
            run.fail("NEU contacts: " + safeMessage(error));
            run.sourceFinished();
        });

        HttpUtils.sendAsync(SKYHANNI_HOPPITY, response -> {
            try {
                requireSuccess(response, "SkyHanni Hoppity locations");
                run.importAll(parseHoppity(JsonParser.parseString(response.body()).getAsJsonObject()));
                run.sourceSucceeded();
                run.report("Imported SkyHanni Hoppity locations.");
            } catch (RuntimeException exception) {
                run.fail("SkyHanni Hoppity locations: " + safeMessage(exception));
            } finally {
                run.sourceFinished();
            }
        }, error -> {
            run.fail("SkyHanni Hoppity locations: " + safeMessage(error));
            run.sourceFinished();
        });

        HttpUtils.sendAsync(SKYHANNI_GRAPHS, response -> {
            try {
                requireSuccess(response, "SkyHanni graph index");
                JsonArray index = JsonParser.parseString(response.body()).getAsJsonArray();
                List<JsonObject> graphs = new ArrayList<>();
                for (JsonElement element : index) {
                    if (!element.isJsonObject()) continue;
                    JsonObject graph = element.getAsJsonObject();
                    if (!graph.has("name") || !graph.has("download_url")) continue;
                    if (!graph.get("name").getAsString().endsWith(".json")) continue;
                    graphs.add(graph);
                }
                run.sourceSucceeded();
                run.graphTotal = graphs.size();
                run.report("Downloading " + graphs.size() + " SkyHanni island graphs…");
                downloadGraph(graphs, 0, run);
            } catch (RuntimeException exception) {
                run.fail("SkyHanni graph index: " + safeMessage(exception));
                run.sourceFinished();
            }
        }, error -> {
            run.fail("SkyHanni graph index: " + safeMessage(error));
            run.sourceFinished();
        });
    }

    private static void downloadGraph(List<JsonObject> graphs, int index, UpdateRun run) {
        if (index >= graphs.size()) {
            run.sourceFinished();
            return;
        }
        JsonObject graph = graphs.get(index);
        String name = graph.get("name").getAsString();
        String url = graph.get("download_url").getAsString();
        HttpUtils.sendAsync(url, response -> {
            try {
                requireSuccess(response, "SkyHanni " + name);
                String island = name.substring(0, name.length() - ".json".length());
                CompletableFuture.supplyAsync(() -> parseSkyHanni(JsonParser.parseString(response.body()).getAsJsonObject(), island))
                    .whenComplete((entries, error) -> Minecraft.getInstance().schedule(() -> {
                        if (error != null) run.fail("SkyHanni " + name + ": " + safeMessage(error));
                        else run.importAll(entries);
                        run.graphDownloaded++;
                        run.report("SkyHanni graphs: " + run.graphDownloaded + "/" + run.graphTotal);
                        downloadGraph(graphs, index + 1, run);
                    }));
            } catch (RuntimeException exception) {
                run.fail("SkyHanni " + name + ": " + safeMessage(exception));
                run.graphDownloaded++;
                run.report("SkyHanni graphs: " + run.graphDownloaded + "/" + run.graphTotal);
                downloadGraph(graphs, index + 1, run);
            }
        }, error -> {
            run.fail("SkyHanni " + name + ": " + safeMessage(error));
            run.graphDownloaded++;
            run.report("SkyHanni graphs: " + run.graphDownloaded + "/" + run.graphTotal);
            downloadGraph(graphs, index + 1, run);
        });
    }

    static JsonArray parseNeu(JsonObject contacts) {
        JsonArray places = new JsonArray();
        long updatedAt = System.currentTimeMillis();
        for (var entry : contacts.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject contact = entry.getValue().getAsJsonObject();
            JsonObject place = new JsonObject();
            String sourceId = contact.has("id") ? contact.get("id").getAsString() : entry.getKey();
            place.addProperty("id", "neu:" + sourceId.toLowerCase(Locale.ROOT));
            place.addProperty("name", entry.getKey());
            place.addProperty("source", "NEU-REPO");
            place.addProperty("sourceId", sourceId);
            place.addProperty("navTarget", entry.getKey());
            place.addProperty("npcId", sourceId);
            if (contact.has("island") && contact.get("island").isJsonPrimitive()) {
                place.addProperty("island", contact.get("island").getAsString());
            }
            copyFiniteCoordinate(contact, place, "x");
            copyFiniteCoordinate(contact, place, "y");
            copyFiniteCoordinate(contact, place, "z");
            if (contact.has("requirement")) place.add("requirements", contact.get("requirement").deepCopy());
            place.addProperty("updatedAt", updatedAt);
            JsonArray tags = new JsonArray();
            tags.add("npc");
            place.add("tags", tags);
            places.add(place);
        }
        return places;
    }

    static JsonArray parseSkyHanni(JsonObject graph, String island) {
        JsonArray places = new JsonArray();
        long updatedAt = System.currentTimeMillis();
        for (var entry : graph.entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            JsonObject node = entry.getValue().getAsJsonObject();
            if (!node.has("Name") || !node.has("Position")) continue;
            String name = node.get("Name").getAsString().trim();
            if (name.isEmpty()) continue;
            String[] coordinates = node.get("Position").getAsString().split(":", -1);
            if (coordinates.length != 3) continue;
            double x, y, z;
            try {
                x = Double.parseDouble(coordinates[0]);
                y = Double.parseDouble(coordinates[1]);
                z = Double.parseDouble(coordinates[2]);
            } catch (NumberFormatException exception) {
                continue;
            }
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) continue;
            JsonObject place = new JsonObject();
            place.addProperty("id", "skyhanni:" + island.toLowerCase(Locale.ROOT) + ":" + entry.getKey());
            place.addProperty("name", name);
            place.addProperty("island", island);
            place.addProperty("x", x);
            place.addProperty("y", y);
            place.addProperty("z", z);
            place.addProperty("navTarget", name);
            place.addProperty("source", "SkyHanni-REPO");
            place.addProperty("sourceId", island + ":" + entry.getKey());
            place.addProperty("updatedAt", updatedAt);
            if (node.has("Tags") && node.get("Tags").isJsonArray()) place.add("tags", node.get("Tags").deepCopy());
            places.add(place);
        }
        return places;
    }

    static JsonArray parseHoppity(JsonObject data) {
        JsonArray places = new JsonArray();
        long updatedAt = System.currentTimeMillis();
        JsonObject islands = data.has("apiEggLocations") && data.get("apiEggLocations").isJsonObject()
            ? data.getAsJsonObject("apiEggLocations") : new JsonObject();
        for (var islandEntry : islands.entrySet()) {
            if (!islandEntry.getValue().isJsonObject()) continue;
            for (var location : islandEntry.getValue().getAsJsonObject().entrySet()) {
                String[] coordinates = location.getValue().getAsString().split(":", -1);
                if (coordinates.length != 3) continue;
                double x, y, z;
                try {
                    x = Double.parseDouble(coordinates[0]);
                    y = Double.parseDouble(coordinates[1]);
                    z = Double.parseDouble(coordinates[2]);
                } catch (NumberFormatException exception) {
                    continue;
                }
                if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) continue;
                String island = islandEntry.getKey();
                String locationId = location.getKey();
                JsonObject place = new JsonObject();
                place.addProperty("id", "skyhanni-hoppity:" + island.toLowerCase(Locale.ROOT) + ":" + locationId);
                place.addProperty("name", readableName(locationId));
                place.addProperty("island", island);
                place.addProperty("x", x);
                place.addProperty("y", y);
                place.addProperty("z", z);
                place.addProperty("source", "SkyHanni-REPO");
                place.addProperty("sourceId", "HoppityEggLocations:" + island + ":" + locationId);
                place.addProperty("updatedAt", updatedAt);
                JsonArray tags = new JsonArray();
                tags.add("hoppity");
                tags.add("egg");
                place.add("tags", tags);
                places.add(place);
            }
        }
        JsonObject residents = data.has("residentLocations") && data.get("residentLocations").isJsonObject()
            ? data.getAsJsonObject("residentLocations") : new JsonObject();
        for (var islandEntry : residents.entrySet()) {
            if (!islandEntry.getValue().isJsonArray()) continue;
            for (JsonElement resident : islandEntry.getValue().getAsJsonArray()) {
                if (!resident.isJsonPrimitive() || !resident.getAsJsonPrimitive().isString()) continue;
                String name = resident.getAsString();
                JsonObject place = new JsonObject();
                place.addProperty("id", "skyhanni-resident:" + islandEntry.getKey().toLowerCase(Locale.ROOT) + ":" +
                    name.toLowerCase(Locale.ROOT).replace(' ', '-'));
                place.addProperty("name", name);
                place.addProperty("island", islandEntry.getKey());
                place.addProperty("npc", name);
                place.addProperty("source", "SkyHanni-REPO");
                place.addProperty("sourceId", "HoppityResident:" + islandEntry.getKey() + ":" + name);
                place.addProperty("updatedAt", updatedAt);
                JsonArray tags = new JsonArray();
                tags.add("npc");
                tags.add("hoppity-resident");
                place.add("tags", tags);
                places.add(place);
            }
        }
        return places;
    }

    private static String readableName(String value) {
        String[] words = value.replace('_', ' ').split(" ");
        StringBuilder name = new StringBuilder();
        for (String word : words) {
            if (word.isBlank()) continue;
            if (!name.isEmpty()) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    private static void copyFiniteCoordinate(JsonObject source, JsonObject target, String key) {
        if (!source.has(key) || !source.get(key).isJsonPrimitive() || !source.getAsJsonPrimitive(key).isNumber()) return;
        double value = source.get(key).getAsDouble();
        if (Double.isFinite(value)) target.addProperty(key, value);
    }

    private static void requireSuccess(HttpResponse<String> response, String source) {
        if (response.statusCode() != 200) throw new IllegalStateException(source + " returned HTTP " + response.statusCode() + ".");
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private static final class UpdateRun {
        private final Consumer<String> status;
        private final JsonArray imported = new JsonArray();
        private final List<String> failures = new ArrayList<>();
        private int pendingSources;
        private int successfulSources;
        private int graphTotal;
        private int graphDownloaded;

        private UpdateRun(Consumer<String> status, int pendingSources) {
            this.status = status;
            this.pendingSources = pendingSources;
        }

        private synchronized void importAll(JsonArray entries) {
            imported.addAll(entries);
        }

        private synchronized void fail(String message) {
            failures.add(message);
        }

        private synchronized void sourceSucceeded() {
            successfulSources++;
        }

        private void report(String message) {
            Minecraft.getInstance().schedule(() -> status.accept(message));
        }

        private void sourceFinished() {
            synchronized (this) {
                if (--pendingSources != 0) return;
            }
            Minecraft.getInstance().schedule(this::finish);
        }

        private void finish() {
            try {
                JsonArray cached = PlaceCatalogStore.load();
                int changed = PlaceCatalogStore.mergeImported(cached, imported);
                PlaceCatalogStore.save(cached);
                String sourceStatus = successfulSources == 0 ? "Place catalog update failed: "
                    : failures.isEmpty() ? "Place catalog updated: " : "Place catalog partially updated: ";
                String details = changed + " records added or refreshed.";
                if (!failures.isEmpty()) details += " Some sources failed: " + String.join("; ", failures);
                status.accept(sourceStatus + details);
            } catch (Exception exception) {
                status.accept("Place catalog update failed: " + safeMessage(exception));
            }
        }
    }
}
