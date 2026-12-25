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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Persists editor-only project structure separately from BingoHelper guide JSON. */
public final class GuideProjectStore {
    public static final Path DIRECTORY = Path.of("config", "bingohelper", "guides", "projects");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern SAFE_NAME = Pattern.compile("[a-z0-9][a-z0-9._-]{0,79}");

    private GuideProjectStore() {}

    public static JsonObject create(GuideDraft draft) {
        JsonObject project = new JsonObject();
        project.addProperty("formatVersion", 1);
        JsonArray stepIds = new JsonArray();
        draft.stepIds().forEach(stepIds::add);
        project.add("stepIds", stepIds);
        JsonObject root = folder("root", "Guide");
        for (String id : draft.stepIds()) root.getAsJsonArray("children").add(stepNode(id));
        project.add("root", root);
        project.add("placeRefs", new JsonObject());
        return project;
    }

    public static JsonObject load(String fileName, GuideDraft draft) throws IOException {
        if (fileName == null) return create(draft);
        Path file = resolve(fileName);
        if (!Files.exists(file)) return create(draft);
        return parseProject(Files.readString(file), draft);
    }

    static JsonObject parseProject(String content, GuideDraft draft) throws IOException {
        try {
            JsonObject project = JsonParser.parseString(content).getAsJsonObject();
            if (!project.has("formatVersion") || project.get("formatVersion").getAsInt() != 1 ||
                !project.has("stepIds") || !project.get("stepIds").isJsonArray() ||
                !project.has("root") || !project.get("root").isJsonObject()) {
                throw new IllegalArgumentException("Unsupported guide project format.");
            }
            List<String> savedIds = stringList(project.getAsJsonArray("stepIds"));
            validateTree(project.getAsJsonObject("root"), savedIds);
            validatePlaceReferences(project.get("placeRefs"), savedIds);
            if (savedIds.size() == draft.steps().size()) draft.replaceStepIds(savedIds);
            reconcile(project, draft);
            return project;
        } catch (RuntimeException exception) {
            throw new IOException("The editor project sidecar is invalid: " + exception.getMessage(), exception);
        }
    }

    public static void save(String fileName, JsonObject project, GuideDraft draft) throws IOException {
        if (fileName == null) return;
        reconcile(project, draft);
        Path target = resolve(fileName);
        Files.createDirectories(DIRECTORY);
        Path temporary = Files.createTempFile(DIRECTORY, ".project-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(project));
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static void delete(String fileName) throws IOException {
        Files.deleteIfExists(resolve(fileName));
    }

    public static JsonObject copyForDraft(JsonObject source, GuideDraft sourceDraft, GuideDraft copyDraft) {
        JsonObject copy = source.deepCopy();
        List<String> oldIds = sourceDraft.stepIds();
        List<String> newIds = copyDraft.stepIds();
        if (oldIds.size() != newIds.size()) return create(copyDraft);
        JsonObject mapping = new JsonObject();
        for (int i = 0; i < oldIds.size(); i++) mapping.addProperty(oldIds.get(i), newIds.get(i));
        replaceStepReferences(copy.getAsJsonObject("root"), mapping);
        replaceFolderIds(copy.getAsJsonObject("root"), true);
        copyPlaceReferences(copy, mapping);
        copy.add("stepIds", stringArray(newIds));
        reconcile(copy, copyDraft);
        return copy;
    }

    public static void reconcile(JsonObject project, GuideDraft draft) {
        Set<String> valid = new HashSet<>(draft.stepIds());
        Set<String> seen = new HashSet<>();
        reconcileFolder(project.getAsJsonObject("root"), valid, seen);
        JsonArray children = project.getAsJsonObject("root").getAsJsonArray("children");
        for (String id : draft.stepIds()) if (seen.add(id)) children.add(stepNode(id));
        project.add("stepIds", stringArray(draft.stepIds()));
        project.addProperty("formatVersion", 1);
        JsonObject references = project.has("placeRefs") && project.get("placeRefs").isJsonObject()
            ? project.getAsJsonObject("placeRefs") : new JsonObject();
        for (String id : new ArrayList<>(references.keySet())) {
            if (!valid.contains(id)) references.remove(id);
        }
        project.add("placeRefs", references);
    }

    public static void createFolder(JsonObject project, String parentId, String name) {
        JsonObject parent = findFolder(project.getAsJsonObject("root"), parentId);
        if (parent == null) throw new IllegalArgumentException("Select a folder where the new folder should be created.");
        JsonObject created = folder(UUID.randomUUID().toString(), name);
        parent.getAsJsonArray("children").add(created);
        parent.addProperty("expanded", true);
    }

    public static void renameFolder(JsonObject project, String folderId, String name) {
        JsonObject folder = findFolder(project.getAsJsonObject("root"), folderId);
        if (folder == null || folderId.equals("root")) throw new IllegalArgumentException("The root folder cannot be renamed.");
        folder.addProperty("name", name);
    }

    public static void toggleFolder(JsonObject project, String folderId) {
        JsonObject folder = findFolder(project.getAsJsonObject("root"), folderId);
        if (folder == null) return;
        folder.addProperty("expanded", !folder.has("expanded") || !folder.get("expanded").getAsBoolean());
    }

    public static void deleteFolder(JsonObject project, String folderId) {
        if (folderId.equals("root")) throw new IllegalArgumentException("The root folder cannot be deleted.");
        ParentNode parentNode = findParent(project.getAsJsonObject("root"), folderId);
        if (parentNode == null) return;
        JsonObject folder = parentNode.children.get(parentNode.index).getAsJsonObject();
        JsonArray contents = folder.getAsJsonArray("children");
        JsonArray updated = new JsonArray();
        for (int i = 0; i < parentNode.children.size(); i++) {
            if (i == parentNode.index) updated.addAll(contents);
            else updated.add(parentNode.children.get(i));
        }
        parentNode.parent.add("children", updated);
    }

    public static void moveSteps(JsonObject project, List<String> stepIds, String targetFolderId) {
        JsonObject target = findFolder(project.getAsJsonObject("root"), targetFolderId);
        if (target == null) throw new IllegalArgumentException("Select a destination folder.");
        Set<String> moving = new HashSet<>(stepIds);
        if (moving.isEmpty()) throw new IllegalArgumentException("Select one or more steps in the guide first.");
        removeSteps(project.getAsJsonObject("root"), moving);
        for (String id : stepIds) target.getAsJsonArray("children").add(stepNode(id));
        target.addProperty("expanded", true);
    }

    public static void moveFolder(JsonObject project, String folderId, String targetFolderId) {
        if (folderId.equals("root")) throw new IllegalArgumentException("The root folder cannot be moved.");
        JsonObject target = findFolder(project.getAsJsonObject("root"), targetFolderId);
        if (target == null) throw new IllegalArgumentException("Select a destination folder.");
        JsonObject source = findFolder(project.getAsJsonObject("root"), folderId);
        if (source == null) return;
        if (containsFolder(source, targetFolderId)) {
            throw new IllegalArgumentException("A folder cannot be moved inside itself or one of its descendants.");
        }
        ParentNode parentNode = findParent(project.getAsJsonObject("root"), folderId);
        if (parentNode == null) return;
        JsonObject moving = parentNode.children.remove(parentNode.index).getAsJsonObject();
        parentNode.parent.add("children", parentNode.children);
        target.getAsJsonArray("children").add(moving);
        target.addProperty("expanded", true);
    }

    public static void reorderNode(JsonObject project, String nodeId, int direction) {
        if (direction != -1 && direction != 1) throw new IllegalArgumentException("Direction must be -1 or 1.");
        ParentNode parent = findParent(project.getAsJsonObject("root"), nodeId);
        if (parent == null) return;
        int other = parent.index + direction;
        if (other < 0 || other >= parent.children.size()) return;
        JsonElement current = parent.children.get(parent.index);
        parent.children.set(parent.index, parent.children.get(other));
        parent.children.set(other, current);
    }

    public static void moveNodeRelative(JsonObject project, String nodeId, String targetId, boolean before) {
        if (nodeId.equals("root")) throw new IllegalArgumentException("The root folder cannot be moved.");
        if (nodeId.equals(targetId)) return;
        JsonObject root = project.getAsJsonObject("root");
        ParentNode source = findParent(root, nodeId);
        if (source == null) throw new IllegalArgumentException("The dragged item no longer exists.");
        JsonElement moving = source.children.remove(source.index);
        source.parent.add("children", source.children);
        ParentNode target = findParent(root, targetId);
        if (target == null) {
            source.children.add(Math.min(source.index, source.children.size()), moving);
            source.parent.add("children", source.children);
            throw new IllegalArgumentException("The drop target no longer exists.");
        }
        insertChild(target.parent, target.index + (before ? 0 : 1), moving);
    }

    public static void duplicateFolder(JsonObject project, String folderId, GuideDraft draft) {
        if (folderId.equals("root")) throw new IllegalArgumentException("Select a nested folder to duplicate.");
        JsonObject source = findFolder(project.getAsJsonObject("root"), folderId);
        if (source == null) throw new IllegalArgumentException("Select a folder to duplicate.");
        List<String> oldIds = new ArrayList<>();
        collectStepIds(source, oldIds);
        List<String> copiedSourceIds = new ArrayList<>();
        if (oldIds.isEmpty()) {
            ParentNode parent = findParent(project.getAsJsonObject("root"), folderId);
            if (parent == null) return;
            JsonObject clone = cloneFolder(source, new JsonObject(), false);
            insertChild(parent.parent, parent.index + 1, clone);
            return;
        }
        List<String> currentIds = draft.stepIds();
        JsonArray copies = new JsonArray();
        for (String id : oldIds) {
            int index = currentIds.indexOf(id);
            if (index >= 0) {
                copies.add(draft.step(index).deepCopy());
                copiedSourceIds.add(id);
            }
        }
        int copyCount = copies.size();
        draft.addSteps(copies, draft.steps().size());
        List<String> insertedIds = draft.stepIds().subList(draft.stepIds().size() - copyCount, draft.stepIds().size());
        JsonObject mapping = new JsonObject();
        for (int i = 0; i < copyCount; i++) mapping.addProperty(copiedSourceIds.get(i), insertedIds.get(i));
        duplicatePlaceReferences(project, mapping);
        ParentNode parent = findParent(project.getAsJsonObject("root"), folderId);
        if (parent == null) return;
        JsonObject clone = cloneFolder(source, mapping, false);
        clone.addProperty("name", source.get("name").getAsString() + " copy");
        insertChild(parent.parent, parent.index + 1, clone);
    }

    public static void addPlaceReference(JsonObject project, String stepId, String placeId,
                                         boolean navigation, int waypointIndex) {
        addPlaceReference(project, stepId, placeId, navigation, waypointIndex, -1);
    }

    public static void addPlaceReference(JsonObject project, String stepId, String placeId,
                                         boolean navigation, int waypointIndex, int entityIndex) {
        if (placeId == null || placeId.isBlank()) return;
        JsonObject references = project.has("placeRefs") && project.get("placeRefs").isJsonObject()
            ? project.getAsJsonObject("placeRefs") : new JsonObject();
        JsonArray stepReferences = references.has(stepId) && references.get(stepId).isJsonArray()
            ? references.getAsJsonArray(stepId) : new JsonArray();
        JsonObject reference = new JsonObject();
        reference.addProperty("placeId", placeId);
        reference.addProperty("navigation", navigation);
        reference.addProperty("waypointIndex", waypointIndex);
        reference.addProperty("entityIndex", entityIndex);
        for (JsonElement existing : stepReferences) {
            JsonObject saved = existing.getAsJsonObject();
            if (saved.get("placeId").getAsString().equals(placeId) &&
                saved.get("navigation").getAsBoolean() == navigation &&
                saved.get("waypointIndex").getAsInt() == waypointIndex &&
                (saved.has("entityIndex") ? saved.get("entityIndex").getAsInt() : -1) == entityIndex) return;
        }
        stepReferences.add(reference);
        references.add(stepId, stepReferences);
        project.add("placeRefs", references);
    }

    public static void removeWaypointReferences(JsonObject project, String stepId, int removedIndex) {
        if (removedIndex < 0 || !project.has("placeRefs") || !project.get("placeRefs").isJsonObject()) return;
        JsonObject references = project.getAsJsonObject("placeRefs");
        if (!references.has(stepId) || !references.get(stepId).isJsonArray()) return;
        JsonArray stepReferences = references.getAsJsonArray(stepId);
        for (int i = stepReferences.size() - 1; i >= 0; i--) {
            JsonObject reference = stepReferences.get(i).getAsJsonObject();
            int index = reference.get("waypointIndex").getAsInt();
            if (index == removedIndex) {
                reference.addProperty("waypointIndex", -1);
                if (!reference.get("navigation").getAsBoolean() &&
                    (!reference.has("entityIndex") || reference.get("entityIndex").getAsInt() < 0)) {
                    stepReferences.remove(i);
                }
            } else if (index > removedIndex) {
                reference.addProperty("waypointIndex", index - 1);
            }
        }
        if (stepReferences.isEmpty()) references.remove(stepId);
    }

    public static JsonObject placeReferences(JsonObject project) {
        if (!project.has("placeRefs") || !project.get("placeRefs").isJsonObject()) {
            project.add("placeRefs", new JsonObject());
        }
        return project.getAsJsonObject("placeRefs");
    }

    public static JsonObject templateForFolder(JsonObject project, String folderId, GuideDraft draft) {
        JsonObject folder = findFolder(project.getAsJsonObject("root"), folderId);
        if (folder == null) throw new IllegalArgumentException("Select a folder to save to the library.");
        JsonObject references = placeReferences(project);
        return exportFolder(folder, draft, draft.stepIds(), references);
    }

    public static JsonObject templateForSteps(List<String> stepIds, GuideDraft draft, String name,
                                              JsonObject project) {
        JsonObject template = templateFolder(name);
        List<String> draftIds = draft.stepIds();
        for (String id : stepIds) {
            int index = draftIds.indexOf(id);
            if (index >= 0) {
                JsonObject node = templateStep(draft.step(index));
                JsonElement references = project == null ? null : placeReferences(project).get(id);
                if (references != null) node.add("placeRefs", references.deepCopy());
                template.getAsJsonArray("children").add(node);
            }
        }
        return template;
    }

    public static void insertTemplate(JsonObject project, JsonObject template, GuideDraft draft,
                                      String targetFolderId, int insertionIndex) {
        JsonObject target = findFolder(project.getAsJsonObject("root"), targetFolderId);
        if (target == null) throw new IllegalArgumentException("Select a destination folder.");
        validateTemplate(template);
        List<JsonObject> steps = new ArrayList<>();
        collectTemplateSteps(template, steps);
        JsonArray copies = new JsonArray();
        steps.forEach(step -> copies.add(step.deepCopy()));
        int start = Math.max(0, Math.min(insertionIndex, draft.steps().size()));
        draft.addSteps(copies, start);
        List<String> insertedIds = draft.stepIds().subList(start, start + copies.size());
        int[] cursor = {0};
        JsonObject references = placeReferences(project);
        target.getAsJsonArray("children").add(materializeTemplate(template, insertedIds, cursor, references));
        target.addProperty("expanded", true);
        reconcile(project, draft);
    }

    public static List<Row> rows(JsonObject project) {
        List<Row> rows = new ArrayList<>();
        flatten(project.getAsJsonObject("root"), null, 0, true, rows);
        return rows;
    }

    private static void flatten(JsonObject folder, String parentId, int depth, boolean root, List<Row> rows) {
        String id = folder.get("id").getAsString();
        boolean expanded = !folder.has("expanded") || folder.get("expanded").getAsBoolean();
        rows.add(new Row(id, "folder", folder.get("name").getAsString(), depth, parentId, expanded, root));
        if (!expanded) return;
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) {
                flatten(child, id, depth + 1, false, rows);
            } else {
                String stepId = child.get("stepId").getAsString();
                rows.add(new Row(stepId, "step", stepId, depth + 1, id, true, false));
            }
        }
    }

    private static void validateTree(JsonObject root, List<String> stepIds) {
        Set<String> validSteps = new HashSet<>(stepIds);
        Set<String> seenSteps = new HashSet<>();
        Set<String> seenFolders = new HashSet<>();
        if (!root.has("type") || !root.get("type").getAsString().equals("folder") ||
            !root.has("id") || !root.get("id").getAsString().equals("root")) {
            throw new IllegalArgumentException("Project root folder is invalid.");
        }
        validateFolder(root, validSteps, seenSteps, seenFolders);
    }

    private static void validateFolder(JsonObject folder, Set<String> validSteps, Set<String> seenSteps,
                                       Set<String> seenFolders) {
        if (!folder.has("id") || !folder.get("id").isJsonPrimitive() ||
            !seenFolders.add(folder.get("id").getAsString()) ||
            !folder.has("name") || !folder.get("name").isJsonPrimitive() ||
            !folder.has("children") || !folder.get("children").isJsonArray()) {
            throw new IllegalArgumentException("A project folder is malformed or duplicated.");
        }
        for (JsonElement element : folder.getAsJsonArray("children")) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("A folder child must be an object.");
            JsonObject child = element.getAsJsonObject();
            if (!child.has("type") || !child.get("type").isJsonPrimitive()) {
                throw new IllegalArgumentException("A folder child has no type.");
            }
            if (child.get("type").getAsString().equals("folder")) {
                validateFolder(child, validSteps, seenSteps, seenFolders);
            } else if (child.get("type").getAsString().equals("step")) {
                if (!child.has("stepId") || !validSteps.contains(child.get("stepId").getAsString()) ||
                    !seenSteps.add(child.get("stepId").getAsString())) {
                    throw new IllegalArgumentException("A project step reference is invalid or duplicated.");
                }
            } else {
                throw new IllegalArgumentException("Unknown project folder child type.");
            }
        }
    }

    private static void validatePlaceReferences(JsonElement element, List<String> stepIds) {
        if (element == null) return;
        if (!element.isJsonObject()) throw new IllegalArgumentException("Project place references must be an object.");
        Set<String> valid = new HashSet<>(stepIds);
        for (var entry : element.getAsJsonObject().entrySet()) {
            if (!valid.contains(entry.getKey()) || !entry.getValue().isJsonArray()) {
                throw new IllegalArgumentException("A project place reference has an invalid step identity.");
            }
            for (JsonElement ref : entry.getValue().getAsJsonArray()) {
                if (!ref.isJsonObject()) throw new IllegalArgumentException("A saved place reference is malformed.");
                JsonObject reference = ref.getAsJsonObject();
                if (!reference.has("placeId") || !reference.get("placeId").isJsonPrimitive() ||
                    !reference.getAsJsonPrimitive("placeId").isString() ||
                    !reference.has("navigation") || !reference.get("navigation").isJsonPrimitive() ||
                    !reference.getAsJsonPrimitive("navigation").isBoolean() ||
                    !reference.has("waypointIndex") || !reference.get("waypointIndex").isJsonPrimitive() ||
                    !reference.getAsJsonPrimitive("waypointIndex").isNumber() ||
                    reference.get("waypointIndex").getAsInt() < -1 ||
                    (reference.has("entityIndex") && (!reference.get("entityIndex").isJsonPrimitive() ||
                        !reference.getAsJsonPrimitive("entityIndex").isNumber() ||
                        reference.get("entityIndex").getAsInt() < -1))) {
                    throw new IllegalArgumentException("A saved place reference is malformed.");
                }
            }
        }
    }

    private static void copyPlaceReferences(JsonObject project, JsonObject mapping) {
        if (!project.has("placeRefs") || !project.get("placeRefs").isJsonObject()) return;
        JsonObject oldReferences = project.getAsJsonObject("placeRefs");
        JsonObject copiedReferences = new JsonObject();
        for (var entry : oldReferences.entrySet()) {
            if (mapping.has(entry.getKey())) {
                copiedReferences.add(mapping.get(entry.getKey()).getAsString(), entry.getValue().deepCopy());
            }
        }
        project.add("placeRefs", copiedReferences);
    }

    private static void duplicatePlaceReferences(JsonObject project, JsonObject mapping) {
        JsonObject references = placeReferences(project);
        for (var entry : mapping.entrySet()) {
            JsonElement source = references.get(entry.getKey());
            if (source != null && source.isJsonArray()) {
                references.add(entry.getValue().getAsString(), source.deepCopy());
            }
        }
    }

    private static void reconcileFolder(JsonObject folder, Set<String> validSteps, Set<String> seen) {
        JsonArray children = folder.getAsJsonArray("children");
        for (int i = children.size() - 1; i >= 0; i--) {
            JsonObject child = children.get(i).getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) {
                reconcileFolder(child, validSteps, seen);
            } else {
                String id = child.get("stepId").getAsString();
                if (!validSteps.contains(id) || !seen.add(id)) children.remove(i);
            }
        }
    }

    private static JsonObject findFolder(JsonObject folder, String id) {
        if (folder.get("id").getAsString().equals(id)) return folder;
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) {
                JsonObject found = findFolder(child, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ParentNode findParent(JsonObject folder, String nodeId) {
        JsonArray children = folder.getAsJsonArray("children");
        for (int i = 0; i < children.size(); i++) {
            JsonObject child = children.get(i).getAsJsonObject();
            String id = child.get("type").getAsString().equals("folder")
                ? child.get("id").getAsString() : child.get("stepId").getAsString();
            if (id.equals(nodeId)) return new ParentNode(folder, children, i);
            if (child.get("type").getAsString().equals("folder")) {
                ParentNode found = findParent(child, nodeId);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsFolder(JsonObject folder, String id) {
        if (folder.get("id").getAsString().equals(id)) return true;
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder") && containsFolder(child, id)) return true;
        }
        return false;
    }

    private static void removeSteps(JsonObject folder, Set<String> ids) {
        JsonArray children = folder.getAsJsonArray("children");
        for (int i = children.size() - 1; i >= 0; i--) {
            JsonObject child = children.get(i).getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) removeSteps(child, ids);
            else if (ids.contains(child.get("stepId").getAsString())) children.remove(i);
        }
    }

    private static void collectStepIds(JsonObject folder, List<String> result) {
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) collectStepIds(child, result);
            else result.add(child.get("stepId").getAsString());
        }
    }

    private static JsonObject exportFolder(JsonObject source, GuideDraft draft, List<String> draftIds,
                                           JsonObject placeRefs) {
    JsonObject result = templateFolder(source.get("name").getAsString());
    JsonArray sourceChildren = source.getAsJsonArray("children");
    for (JsonElement element : sourceChildren) {
        JsonObject child = element.getAsJsonObject();
        if (child.get("type").getAsString().equals("folder")) {
            result.getAsJsonArray("children").add(exportFolder(child, draft, draftIds, placeRefs));
        } else {
            String stepId = child.get("stepId").getAsString();
            int index = draftIds.indexOf(stepId);
            if (index >= 0) {
                JsonObject node = templateStep(draft.step(index));
                if (placeRefs.has(stepId)) node.add("placeRefs", placeRefs.get(stepId).deepCopy());
                result.getAsJsonArray("children").add(node);
                }
            }
        }
    return result;
    }

    private static JsonObject templateFolder(String name) {
    JsonObject folder = new JsonObject();
    folder.addProperty("type", "folder");
    folder.addProperty("name", name);
    folder.add("children", new JsonArray());
    return folder;
    }

    private static JsonObject templateStep(JsonObject step) {
    JsonObject node = new JsonObject();
    node.addProperty("type", "step");
    node.add("step", step.deepCopy());
    return node;
    }

    public static void validateTemplate(JsonObject folder) {
    if (!folder.has("type") || !folder.get("type").isJsonPrimitive() ||
        !folder.get("type").getAsString().equals("folder") ||
        !folder.has("name") || !folder.get("name").isJsonPrimitive() ||
        !folder.getAsJsonPrimitive("name").isString() ||
        !folder.has("children") || !folder.get("children").isJsonArray()) {
        throw new IllegalArgumentException("Library folder template is malformed.");
    }
    for (JsonElement element : folder.getAsJsonArray("children")) {
        if (!element.isJsonObject()) throw new IllegalArgumentException("Library folder entries must be objects.");
        JsonObject child = element.getAsJsonObject();
        if (child.has("type") && child.get("type").isJsonPrimitive() &&
            child.get("type").getAsString().equals("folder")) {
            validateTemplate(child);
        } else if (!child.has("type") || !child.get("type").isJsonPrimitive() ||
            !child.get("type").getAsString().equals("step") || !child.has("step") ||
            !child.get("step").isJsonObject()) {
            throw new IllegalArgumentException("Library entries must be folders or guide steps.");
        } else if (child.has("placeRefs")) {
            validateLibraryPlaceReferences(child.get("placeRefs"));
            }
        }
    }

    private static void validateLibraryPlaceReferences(JsonElement element) {
    if (!element.isJsonArray()) throw new IllegalArgumentException("Library place references must be an array.");
    for (JsonElement ref : element.getAsJsonArray()) {
        if (!ref.isJsonObject()) throw new IllegalArgumentException("A library place reference is malformed.");
        JsonObject reference = ref.getAsJsonObject();
        if (!reference.has("placeId") || !reference.get("placeId").isJsonPrimitive() ||
            !reference.getAsJsonPrimitive("placeId").isString() ||
            !reference.has("navigation") || !reference.get("navigation").isJsonPrimitive() ||
            !reference.getAsJsonPrimitive("navigation").isBoolean() ||
            !reference.has("waypointIndex") || !reference.get("waypointIndex").isJsonPrimitive() ||
            !reference.getAsJsonPrimitive("waypointIndex").isNumber() ||
            reference.get("waypointIndex").getAsInt() < -1 ||
            (reference.has("entityIndex") && (!reference.get("entityIndex").isJsonPrimitive() ||
                !reference.getAsJsonPrimitive("entityIndex").isNumber() ||
                reference.get("entityIndex").getAsInt() < -1))) {
            throw new IllegalArgumentException("A library place reference is malformed.");
            }
        }
    }

    private static void collectTemplateSteps(JsonObject folder, List<JsonObject> steps) {
    for (JsonElement element : folder.getAsJsonArray("children")) {
        JsonObject child = element.getAsJsonObject();
        if (child.get("type").getAsString().equals("folder")) collectTemplateSteps(child, steps);
        else steps.add(child.getAsJsonObject("step"));
        }
    }

    private static JsonObject materializeTemplate(JsonObject source, List<String> stepIds, int[] cursor,
                                              JsonObject placeRefs) {
    JsonObject folder = folder(UUID.randomUUID().toString(), source.get("name").getAsString());
    for (JsonElement element : source.getAsJsonArray("children")) {
        JsonObject child = element.getAsJsonObject();
        if (child.get("type").getAsString().equals("folder")) {
            folder.getAsJsonArray("children").add(materializeTemplate(child, stepIds, cursor, placeRefs));
        } else {
            String id = stepIds.get(cursor[0]++);
            folder.getAsJsonArray("children").add(stepNode(id));
            if (child.has("placeRefs")) placeRefs.add(id, child.get("placeRefs").deepCopy());
            }
        }
    return folder;
    }

    private static JsonObject cloneFolder(JsonObject source, JsonObject stepMapping, boolean root) {
        JsonObject clone = folder(root ? "root" : UUID.randomUUID().toString(), source.get("name").getAsString());
        if (source.has("expanded")) clone.add("expanded", source.get("expanded").deepCopy());
        for (JsonElement element : source.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) {
                clone.getAsJsonArray("children").add(cloneFolder(child, stepMapping, false));
            } else {
                String replacement = stepMapping.has(child.get("stepId").getAsString())
                    ? stepMapping.get(child.get("stepId").getAsString()).getAsString()
                    : child.get("stepId").getAsString();
                clone.getAsJsonArray("children").add(stepNode(replacement));
            }
        }
        return clone;
    }

    private static void replaceStepReferences(JsonObject folder, JsonObject mapping) {
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) replaceStepReferences(child, mapping);
            else if (mapping.has(child.get("stepId").getAsString())) {
                child.addProperty("stepId", mapping.get(child.get("stepId").getAsString()).getAsString());
            }
        }
    }

    private static void replaceFolderIds(JsonObject folder, boolean root) {
        if (!root) folder.addProperty("id", UUID.randomUUID().toString());
        for (JsonElement element : folder.getAsJsonArray("children")) {
            JsonObject child = element.getAsJsonObject();
            if (child.get("type").getAsString().equals("folder")) replaceFolderIds(child, false);
        }
    }

    private static JsonObject folder(String id, String name) {
        JsonObject folder = new JsonObject();
        folder.addProperty("type", "folder");
        folder.addProperty("id", id);
        folder.addProperty("name", name);
        folder.addProperty("expanded", true);
        folder.add("children", new JsonArray());
        return folder;
    }

    private static JsonObject stepNode(String id) {
        JsonObject step = new JsonObject();
        step.addProperty("type", "step");
        step.addProperty("stepId", id);
        return step;
    }

    private static void insertChild(JsonObject parent, int index, JsonElement inserted) {
        JsonArray old = parent.getAsJsonArray("children");
        int insertionIndex = Math.max(0, Math.min(index, old.size()));
        JsonArray updated = new JsonArray();
        for (int i = 0; i <= old.size(); i++) {
            if (i == insertionIndex) updated.add(inserted);
            if (i < old.size()) updated.add(old.get(i));
        }
        parent.add("children", updated);
    }

    private static List<String> stringList(JsonArray array) {
        List<String> result = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Project step identities must be strings.");
            }
            result.add(element.getAsString());
        }
        if (result.stream().anyMatch(String::isBlank) || result.stream().distinct().count() != result.size()) {
            throw new IllegalArgumentException("Project step identities must be unique non-empty strings.");
        }
        return result;
    }

    private static JsonArray stringArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }

    private static Path resolve(String fileName) {
        String base = fileName.endsWith(".json") ? fileName.substring(0, fileName.length() - 5) : fileName;
        if (!SAFE_NAME.matcher(base.toLowerCase(java.util.Locale.ROOT)).matches()) {
            throw new IllegalArgumentException("Invalid guide project filename.");
        }
        Path directory = DIRECTORY.toAbsolutePath().normalize();
        Path result = directory.resolve(base.toLowerCase(java.util.Locale.ROOT) + ".project.json").normalize();
        if (!result.getParent().equals(directory)) throw new IllegalArgumentException("Project path is outside the project folder.");
        return result;
    }

    public record Row(String id, String type, String name, int depth, String parentId, boolean expanded, boolean root) {}
    private record ParentNode(JsonObject parent, JsonArray children, int index) {}
}
