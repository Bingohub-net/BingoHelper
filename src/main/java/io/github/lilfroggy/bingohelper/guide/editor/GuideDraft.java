package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class GuideDraft {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int HISTORY_LIMIT = 100;

    private final JsonObject root;
    private final List<String> stepIds = new ArrayList<>();
    private final ArrayDeque<Snapshot> undo = new ArrayDeque<>();
    private final ArrayDeque<Snapshot> redo = new ArrayDeque<>();
    private JsonObject project;

    private GuideDraft(JsonObject root) {
        this.root = root;
        for (int i = 0; i < steps().size(); i++) stepIds.add(UUID.randomUUID().toString());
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

    public List<String> stepIds() {
        return List.copyOf(stepIds);
    }

    public String stepId(int index) {
        return stepIds.get(index);
    }

    void replaceStepIds(List<String> ids) {
        if (ids.size() != steps().size() || ids.stream().anyMatch(id -> id == null || id.isBlank()) ||
            ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("Project step identities do not match this guide.");
        }
        stepIds.clear();
        stepIds.addAll(ids);
    }

    void attachProject(JsonObject project) {
        this.project = project;
        undo.clear();
        redo.clear();
    }

    public String name() {
        return root.has("name") ? root.get("name").getAsString() : "";
    }

    public void setName(String name) {
        if (name.equals(name())) return;
        checkpoint();
        root.addProperty("name", name);
    }

    public JsonObject step(int index) {
        return steps().get(index).getAsJsonObject();
    }

    public void addStep(JsonObject step, int index) {
        checkpoint();
        insertStep(step, Math.max(0, Math.min(index, steps().size())));
    }

    private void insertStep(JsonObject step, int index) {
        int insertionIndex = Math.max(0, Math.min(index, steps().size()));
        JsonArray old = steps();
        JsonArray updated = new JsonArray();
        for (int i = 0; i <= old.size(); i++) {
            if (i == insertionIndex) updated.add(step);
            if (i < old.size()) updated.add(old.get(i));
        }
        root.getAsJsonObject("data").add("steps", updated);
        stepIds.add(insertionIndex, UUID.randomUUID().toString());
    }

    public void addSteps(JsonArray steps, int index) {
        if (steps.isEmpty()) return;
        for (var step : steps) {
            if (!step.isJsonObject()) throw new IllegalArgumentException("A guide step must be an object.");
        }
        int insertionIndex = Math.max(0, Math.min(index, this.steps().size()));
        checkpoint();
        for (int i = 0; i < steps.size(); i++) {
            insertStep(steps.get(i).getAsJsonObject().deepCopy(), insertionIndex + i);
        }
    }

    public void removeStep(int index) {
        if (index < 0 || index >= steps().size()) return;
        checkpoint();
        steps().remove(index);
        stepIds.remove(index);
    }

    public void removeSteps(List<Integer> indices) {
        List<Integer> ordered = indices.stream().distinct().sorted(java.util.Comparator.reverseOrder())
            .filter(index -> index >= 0 && index < steps().size()).toList();
        if (ordered.isEmpty()) return;
        checkpoint();
        for (int index : ordered) {
            steps().remove(index);
            stepIds.remove(index);
        }
    }

    public void moveStep(int from, int to) {
        if (from < 0 || from >= steps().size() || to < 0 || to >= steps().size() || from == to) return;
        checkpoint();
        JsonArray values = new JsonArray();
        JsonObject moving = step(from);
        for (int i = 0; i < steps().size(); i++) {
            if (i == from) continue;
            if (values.size() == to) values.add(moving);
            values.add(steps().get(i));
        }
        if (to >= values.size()) values.add(moving);
        root.getAsJsonObject("data").add("steps", values);
        stepIds.add(to, stepIds.remove(from));
    }

    public List<Integer> moveSteps(List<Integer> indices, int direction) {
        if (direction != -1 && direction != 1) throw new IllegalArgumentException("Direction must be -1 or 1.");
        List<com.google.gson.JsonElement> values = new ArrayList<>();
        List<String> reorderedIds = new ArrayList<>(stepIds);
        boolean[] moving = new boolean[steps().size()];
        for (var step : steps()) values.add(step);
        for (int index : indices) if (index >= 0 && index < moving.length) moving[index] = true;

        boolean changed = false;
        if (direction < 0) {
            for (int i = 1; i < moving.length; i++) {
                if (moving[i] && !moving[i - 1]) {
                    java.util.Collections.swap(values, i, i - 1);
                    java.util.Collections.swap(reorderedIds, i, i - 1);
                    moving[i] = false;
                    moving[i - 1] = true;
                    changed = true;
                }
            }
        } else {
            for (int i = moving.length - 2; i >= 0; i--) {
                if (moving[i] && !moving[i + 1]) {
                    java.util.Collections.swap(values, i, i + 1);
                    java.util.Collections.swap(reorderedIds, i, i + 1);
                    moving[i] = false;
                    moving[i + 1] = true;
                    changed = true;
                }
            }
        }
        if (changed) {
            checkpoint();
            JsonArray reordered = new JsonArray();
            values.forEach(reordered::add);
            root.getAsJsonObject("data").add("steps", reordered);
            stepIds.clear();
            stepIds.addAll(reorderedIds);
        }
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < moving.length; i++) if (moving[i]) result.add(i);
        return result;
    }

    public int groupSteps(List<Integer> indices) {
        List<Integer> ordered = indices.stream().distinct().sorted().toList();
        if (ordered.size() < 2) throw new IllegalArgumentException("Select at least two steps.");
        for (int i = 1; i < ordered.size(); i++) {
            if (ordered.get(i) != ordered.get(i - 1) + 1) {
                throw new IllegalArgumentException("Do Together requires consecutive steps.");
            }
        }
        if (ordered.get(0) < 0 || ordered.get(ordered.size() - 1) >= steps().size()) {
            throw new IllegalArgumentException("A selected step is no longer in the guide.");
        }
        for (int index : ordered) {
            if (step(index).has("async") && !step(index).get("async").isJsonObject()) {
                throw new IllegalArgumentException("A selected step has invalid async settings.");
            }
        }
        checkpoint();
        int dueAt = Math.min(ordered.get(ordered.size() - 1) + 1, steps().size() - 1);
        for (int index : ordered) {
            JsonObject step = step(index);
            JsonObject async = step.has("async") ? step.getAsJsonObject("async") : new JsonObject();
            async.remove("effectiveIn");
            async.addProperty("effectiveAt", dueAt);
            step.add("async", async);
        }
        return dueAt;
    }

    public void ungroupSteps(List<Integer> indices) {
        List<Integer> ordered = indices.stream().distinct().sorted().toList();
        if (ordered.isEmpty() || ordered.get(0) < 0 || ordered.get(ordered.size() - 1) >= steps().size()) {
            throw new IllegalArgumentException("Select valid guide steps to ungroup.");
        }
        for (int index : ordered) {
            if (step(index).has("async") && !step(index).get("async").isJsonObject()) {
                throw new IllegalArgumentException("A selected step has invalid async settings.");
            }
        }
        checkpoint();
        for (int index : ordered) {
            JsonObject step = step(index);
            if (!step.has("async")) continue;
            JsonObject async = step.getAsJsonObject("async");
            async.remove("effectiveAt");
            async.remove("effectiveIn");
            if (async.has("requirements")) async.addProperty("effectiveAt", index);
            else if (async.size() == 0) step.remove("async");
        }
    }

    public void checkpoint() {
        Snapshot current = snapshot();
        if (!undo.isEmpty() && undo.peekLast().equals(current)) return;
        undo.addLast(current);
        if (undo.size() > HISTORY_LIMIT) undo.removeFirst();
        redo.clear();
    }

    void discardLastCheckpointIfUnchanged() {
        if (!undo.isEmpty() && undo.peekLast().equals(snapshot())) undo.removeLast();
    }

    public boolean undo() {
        if (undo.isEmpty()) return false;
        redo.addLast(snapshot());
        restore(undo.removeLast());
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) return false;
        undo.addLast(snapshot());
        restore(redo.removeLast());
        return true;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    private Snapshot snapshot() {
        return new Snapshot(root.deepCopy(), List.copyOf(stepIds), project == null ? null : project.deepCopy());
    }

    private void restore(Snapshot snapshot) {
        root.entrySet().clear();
        for (Map.Entry<String, com.google.gson.JsonElement> entry : snapshot.root.entrySet()) {
            root.add(entry.getKey(), entry.getValue().deepCopy());
        }
        stepIds.clear();
        stepIds.addAll(snapshot.stepIds);
        if (snapshot.project != null) {
            if (project == null) project = snapshot.project.deepCopy();
            else {
                project.entrySet().clear();
                for (Map.Entry<String, com.google.gson.JsonElement> entry : snapshot.project.entrySet()) {
                    project.add(entry.getKey(), entry.getValue().deepCopy());
                }
            }
        } else if (project != null) {
            project.entrySet().clear();
        }
    }

    public String toJson() {
        return GSON.toJson(root);
    }

    private record Snapshot(JsonObject root, List<String> stepIds, JsonObject project) {}
}
