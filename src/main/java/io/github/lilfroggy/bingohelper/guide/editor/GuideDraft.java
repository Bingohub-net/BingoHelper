package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class GuideDraft {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final JsonObject root;

    private GuideDraft(JsonObject root) {
        this.root = root;
    }

    public static GuideDraft create(String name) {
        JsonObject root = new JsonObject();
        root.addProperty("name", name);
        root.addProperty("version", 1);
        JsonObject data = new JsonObject();
        data.addProperty("stepIndex", 0);
        data.add("steps", new JsonArray());
        root.add("data", data);
        return new GuideDraft(root);
    }

    public static GuideDraft parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        if (!root.has("data") || !root.get("data").isJsonObject()) {
            throw new IllegalArgumentException("Guide data is missing.");
        }
        JsonObject data = root.getAsJsonObject("data");
        if (!data.has("steps") || !data.get("steps").isJsonArray()) {
            throw new IllegalArgumentException("Guide steps are missing.");
        }
        for (var step : data.getAsJsonArray("steps")) {
            if (!step.isJsonObject()) throw new IllegalArgumentException("A guide step must be an object.");
        }
        return new GuideDraft(root);
    }

    public JsonObject root() {
        return root;
    }

    public JsonArray steps() {
        return root.getAsJsonObject("data").getAsJsonArray("steps");
    }

    public String name() {
        return root.has("name") ? root.get("name").getAsString() : "";
    }

    public void setName(String name) {
        root.addProperty("name", name);
    }

    public JsonObject step(int index) {
        return steps().get(index).getAsJsonObject();
    }

    public void addStep(JsonObject step, int index) {
        JsonArray old = steps();
        JsonArray updated = new JsonArray();
        for (int i = 0; i <= old.size(); i++) {
            if (i == index) updated.add(step);
            if (i < old.size()) updated.add(old.get(i));
        }
        root.getAsJsonObject("data").add("steps", updated);
    }

    public void removeStep(int index) {
        steps().remove(index);
    }

    public void moveStep(int from, int to) {
        if (from < 0 || from >= steps().size() || to < 0 || to >= steps().size() || from == to) return;
        JsonArray values = new JsonArray();
        JsonObject moving = step(from);
        for (int i = 0; i < steps().size(); i++) {
            if (i == from) continue;
            if (values.size() == to) values.add(moving);
            values.add(steps().get(i));
        }
        if (to >= values.size()) values.add(moving);
        root.getAsJsonObject("data").add("steps", values);
    }

    public String toJson() {
        return GSON.toJson(root);
    }
}
