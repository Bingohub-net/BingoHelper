package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import java.util.List;
import java.util.Map;

public final class GuideDraftModelTest {
    public static void main(String[] args) throws Exception {
        createsAnEmptyGuideAtStepZero();
        editingOperationsPreserveOrderAndUnknownData();
        roundTripsAdvancedGuidePropertiesWithoutFlattening();
        allRuntimeTypesHaveFactories();
        rejectsUnsafeDraftFileNames();
        neuItemRecordsKeepExactIDsAndCleanDisplayNames();
        quickActionsExpandOrderedStepsAsIndependentCopies();
        requirementSetsPreserveCompatibleItemMaps();
        guideEditsCanBeUndoneAndRedone();
        multiStepMovesPreserveSelectionOrder();
        nestedProjectFoldersKeepRuntimeGuideMetadataSeparate();
        duplicatingFoldersKeepsStaleStepReferencesAligned();
        libraryFolderTemplatesInsertAsIndependentEditableCopies();
        savedPlaceReferencesSurviveProjectReloadAndGuideDuplication();
        deletingWaypointsKeepsSavedPlaceReferencesAligned();
        projectNodesMoveRelativeToDropTargets();
        undoAndRedoRestoreEditorProjectMetadata();
        noOpEditCheckpointsCanBeDiscardedSafely();
        asyncGroupingUsesRuntimeEffectiveAtSemantics();
        externalPlaceFormatsMergeWithoutOverwritingManualEntries();
    }

    private static void createsAnEmptyGuideAtStepZero() {
        GuideDraft draft = GuideDraft.create("Draft");
        assert draft.name().equals("Draft");
        assert draft.root().get("version").getAsInt() == 1;
        assert draft.root().getAsJsonObject("data").get("stepIndex").getAsInt() == 0;
        assert draft.steps().isEmpty();
    }

    private static void editingOperationsPreserveOrderAndUnknownData() {
        GuideDraft draft = GuideDraft.create("Preserve me");
        JsonObject first = GuideStepType.MESSAGE.createStep();
        first.addProperty("instruction", "First");
        first.addProperty("futureRuntimeField", "do not discard");
        JsonObject second = GuideStepType.CAKE.createStep();
        second.addProperty("instruction", "Second");
        draft.addStep(first, 0);
        draft.addStep(second, 1);
        draft.addStep(draft.step(0).deepCopy(), 1);
        draft.moveStep(2, 0);
        assert draft.steps().get(0).getAsJsonObject().get("instruction").getAsString().equals("Second");
        assert draft.steps().get(1).getAsJsonObject().get("futureRuntimeField").getAsString().equals("do not discard");
        draft.removeStep(2);

        GuideDraft reopened = GuideDraft.parse(draft.toJson());
        assert reopened.steps().size() == 2;
        assert reopened.steps().get(1).getAsJsonObject().get("futureRuntimeField").getAsString().equals("do not discard");
        assert reopened.root().getAsJsonObject("data").get("stepIndex").getAsInt() == 0;
    }

    private static void allRuntimeTypesHaveFactories() {
        String[] runtimeTypes = {
            "message", "cake", "sell", "buy", "has", "area", "subArea", "enchant", "reforge",
            "guiItem", "clickSlot", "skill", "collection", "store", "retrieve", "experience",
            "upgradeMinion", "mobTypes", "supercraft"
        };
        assert GuideStepType.values().length == runtimeTypes.length;
        for (String id : runtimeTypes) {
            GuideStepType type = GuideStepType.fromId(id);
            assert type != null : id;
            assert type.createStep().get("type").getAsString().equals(id);
            assert type.createStep().has("instruction");
        }
        assert GuideStepType.EXPERIENCE.createStep().has("level");
        assert GuideStepType.ENCHANT.createStep().get("items").isJsonObject();
        assert GuideStepType.SELL.createStep().get("items").isJsonArray();
    }

    private static void roundTripsAdvancedGuidePropertiesWithoutFlattening() {
        GuideDraft draft = GuideDraft.create("Advanced");
        JsonObject step = GuideStepType.MESSAGE.createStep();
        step.addProperty("instruction", "Wait for all requirements");
        step.add("waypoint", com.google.gson.JsonParser.parseString(
            "{\"type\":\"list\",\"beam\":true,\"list\":[{\"text\":\"Mine\",\"position\":[12.5,70,-3],\"radius\":4}],\"index\":0,\"futureField\":\"keep\"}"));
        step.add("async", com.google.gson.JsonParser.parseString(
            "{\"effectiveIn\":2,\"requirements\":{\"entity\":{\"line\":\"NEAREST\",\"type\":\"Goblin\"},\"dwarvenEvent\":\"RAFFLE\",\"skyblockLevel\":10,\"waitSeconds\":5} }"));
        step.add("prerequisites", com.google.gson.JsonParser.parseString(
            "[{\"type\":\"message\",\"instruction\":\"Enter the cave\",\"criteria\":\"Welcome\"}]"));
        step.add("highlightSlots", com.google.gson.JsonParser.parseString(
            "[{\"skyblockId\":\"BOOSTER_COOKIE\",\"playerInv\":true,\"highlightColor\":\"#FFAA00\"}]"));
        draft.addStep(step, 0);

        GuideDraft reopened = GuideDraft.parse(draft.toJson());
        JsonObject restored = reopened.step(0);
        assert restored.get("waypoint").equals(step.get("waypoint"));
        assert restored.get("async").equals(step.get("async"));
        assert restored.get("prerequisites").equals(step.get("prerequisites"));
        assert restored.get("highlightSlots").equals(step.get("highlightSlots"));
    }

    private static void rejectsUnsafeDraftFileNames() {
        boolean rejected = false;
        try {
            GuideDraftStore.resolve("../outside");
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }

        assert rejected;
        assert GuideDraftStore.resolve("safe-draft").getFileName().toString().equals("safe-draft.json");
    }

    private static void neuItemRecordsKeepExactIDsAndCleanDisplayNames() {
        ItemCatalogStore.Item item = ItemCatalogStore.parseNeuItem(
            "{\"internalname\":\"ASPECT_OF_THE_END\",\"displayname\":\"§9Aspect of the End\"," +
                "\"lore\":[\"§9Sharpness V\", \"§7Damage: +100\"]}");
        assert item.id().equals("ASPECT_OF_THE_END");
        assert item.name().equals("Aspect of the End");
        assert item.lore().equals(List.of("Sharpness V", "Damage: +100"));
    }

    private static void quickActionsExpandOrderedStepsAsIndependentCopies() {
        JsonObject action = QuickActionStore.create("ench");
        JsonObject warp = GuideStepType.MESSAGE.createStep();
        warp.addProperty("instruction", "Warp to ${destination}");
        warp.addProperty("command", "/warp ${destination}");
        JsonObject enchant = GuideStepType.ENCHANT.createStep();
        enchant.addProperty("instruction", "Enchant ${item} with ${enchantment}");
        JsonObject enchantItems = new JsonObject();
        JsonArray required = new JsonArray();
        required.add("${enchantment}");
        enchantItems.add("${item}", required);
        enchant.add("items", enchantItems);
        action.getAsJsonArray("steps").add(warp);
        action.getAsJsonArray("steps").add(enchant);
        JsonObject importedAction = QuickActionStore.parse(action.toString());
        assert importedAction.get("name").getAsString().equals("ench");
        assert importedAction.getAsJsonArray("steps").size() == 2;

        assert QuickActionStore.placeholders(action.getAsJsonArray("steps"))
            .equals(java.util.Set.of("destination", "item", "enchantment"));
        JsonArray resolved = QuickActionStore.resolveTemplates(action.getAsJsonArray("steps"),
            Map.of("destination", "hub", "item", "ASPECT_OF_THE_END", "enchantment", "Aspect of the End Sharpness V"));
        GuideDraft guide = GuideDraft.create("Existing");
        JsonObject existing = GuideStepType.CAKE.createStep();
        existing.addProperty("instruction", "Keep me");
        guide.addStep(existing, 0);
        guide.addSteps(resolved, 1);

        assert guide.steps().size() == 3;
        assert guide.step(0).get("instruction").getAsString().equals("Keep me");
        assert guide.step(1).get("command").getAsString().equals("/warp hub");
        assert guide.step(2).get("type").getAsString().equals("enchant");
        assert guide.step(2).get("instruction").getAsString()
            .equals("Enchant ASPECT_OF_THE_END with Aspect of the End Sharpness V");
        assert guide.step(2).getAsJsonObject("items").getAsJsonArray("ASPECT_OF_THE_END")
            .get(0).getAsString().equals("Aspect of the End Sharpness V");

        for (int i = 0; i < 4; i++) {
            JsonObject tail = GuideStepType.MESSAGE.createStep();
            tail.addProperty("instruction", "Tail " + i);
            guide.addStep(tail, guide.steps().size());
        }
        guide.addSteps(resolved, 5);
        assert guide.step(5).get("instruction").getAsString().equals("Warp to hub");
        assert guide.step(6).get("type").getAsString().equals("enchant");
        guide.step(1).addProperty("instruction", "Edited only in the guide");
        assert action.getAsJsonArray("steps").get(0).getAsJsonObject().get("instruction").getAsString()
            .equals("Warp to ${destination}");
        assert GuideDraftStore.validationErrors(guide.toJson()).isEmpty();
    }

    private static void guideEditsCanBeUndoneAndRedone() {
        GuideDraft draft = GuideDraft.create("History");
        JsonObject step = GuideStepType.MESSAGE.createStep();
        step.addProperty("instruction", "Original");
        draft.addStep(step, 0);

        draft.checkpoint();
        draft.step(0).addProperty("instruction", "Edited");
        assert draft.undo();
        assert draft.step(0).get("instruction").getAsString().equals("Original");
        assert draft.redo();
        assert draft.step(0).get("instruction").getAsString().equals("Edited");

        draft.addStep(GuideStepType.CAKE.createStep(), 1);
        assert draft.undo();
        assert draft.steps().size() == 1;
        assert draft.redo();
        assert draft.steps().size() == 2;
    }

    private static void requirementSetsPreserveCompatibleItemMaps() {
        JsonObject items = new JsonObject();
        JsonArray lore = new JsonArray();
        lore.add("Sharpness V");
        items.add("ASPECT_OF_THE_END", lore);
        JsonObject set = GuideRequirementSetStore.create("Sword Enchants", "enchant", items);
        JsonObject reopened = GuideRequirementSetStore.parse(set.toString());
        assert reopened.get("name").getAsString().equals("Sword Enchants");
        assert reopened.get("type").getAsString().equals("enchant");
        assert reopened.getAsJsonObject("items").getAsJsonArray("ASPECT_OF_THE_END")
            .get(0).getAsString().equals("Sharpness V");
        reopened.getAsJsonObject("items").getAsJsonArray("ASPECT_OF_THE_END").add("Smite V");
        assert items.getAsJsonArray("ASPECT_OF_THE_END").size() == 1;
        assert GuideRequirementSetStore.fileName("Sword Enchants").equals("sword-enchants.json");

        boolean rejected = false;
        try {
            GuideRequirementSetStore.parse("{\"formatVersion\":1,\"name\":3,\"type\":\"enchant\",\"items\":{}}");
        } catch (IllegalArgumentException exception) {
            rejected = true;
        }
        assert rejected;
    }

    private static void multiStepMovesPreserveSelectionOrder() {
        GuideDraft draft = GuideDraft.create("Move group");
        for (int i = 0; i < 5; i++) {
            JsonObject step = GuideStepType.MESSAGE.createStep();
            step.addProperty("instruction", "Step " + i);
            draft.addStep(step, i);
        }
        List<String> originalIds = draft.stepIds();
        assert draft.moveSteps(List.of(1, 3), 1).equals(List.of(2, 4));
        assert draft.step(0).get("instruction").getAsString().equals("Step 0");
        assert draft.step(1).get("instruction").getAsString().equals("Step 2");
        assert draft.stepId(1).equals(originalIds.get(2));
        assert draft.step(2).get("instruction").getAsString().equals("Step 1");
        assert draft.step(3).get("instruction").getAsString().equals("Step 4");
        assert draft.step(4).get("instruction").getAsString().equals("Step 3");
        assert draft.undo();
        assert draft.step(1).get("instruction").getAsString().equals("Step 1");
        assert draft.stepIds().equals(originalIds);
    }

    private static void nestedProjectFoldersKeepRuntimeGuideMetadataSeparate() throws Exception {
        GuideDraft draft = GuideDraft.create("Project");
        for (int i = 0; i < 2; i++) {
            JsonObject step = GuideStepType.MESSAGE.createStep();
            step.addProperty("instruction", "Step " + i);
            draft.addStep(step, i);
        }
        JsonObject project = GuideProjectStore.create(draft);
        String firstStepId = draft.stepId(0);
        GuideProjectStore.createFolder(project, "root", "Planning");
        JsonObject planning = project.getAsJsonObject("root").getAsJsonArray("children")
            .get(2).getAsJsonObject();
        String planningId = planning.get("id").getAsString();
        GuideProjectStore.createFolder(project, planningId, "Nested");
        String nestedId = planning.getAsJsonArray("children").get(0).getAsJsonObject()
            .get("id").getAsString();
        GuideProjectStore.moveSteps(project, List.of(firstStepId), nestedId);
        assert GuideProjectStore.rows(project).stream().anyMatch(row -> row.id().equals(firstStepId) && row.depth() == 3);

        GuideProjectStore.duplicateFolder(project, planningId, draft);
        assert draft.steps().size() == 3;
        assert !draft.stepId(2).equals(firstStepId);
        assert draft.step(2).get("instruction").getAsString().equals(draft.step(0).get("instruction").getAsString());
        GuideProjectStore.reconcile(project, draft);
        assert project.getAsJsonArray("stepIds").size() == 3;
        JsonObject reopened = GuideProjectStore.parseProject(project.toString(), draft);
        assert GuideProjectStore.rows(reopened).stream().anyMatch(row -> row.id().equals(firstStepId) && row.depth() == 3);
        boolean rejectedCycle = false;
        try {
            GuideProjectStore.moveFolder(project, planningId, nestedId);
        } catch (IllegalArgumentException exception) {
            rejectedCycle = true;
        }
        assert rejectedCycle;
        GuideProjectStore.deleteFolder(project, planningId);
        assert GuideProjectStore.rows(project).stream().anyMatch(row -> row.id().equals(firstStepId));
        assert !draft.root().has("root");
        assert !draft.toJson().contains("stepIds");
        assert GuideDraftStore.validationErrors(draft.toJson()).isEmpty();
    }

    private static void duplicatingFoldersKeepsStaleStepReferencesAligned() {
        GuideDraft draft = GuideDraft.create("Stale folder reference");
        draft.addStep(GuideStepType.MESSAGE.createStep(), 0);
        JsonObject project = GuideProjectStore.create(draft);
        GuideProjectStore.createFolder(project, "root", "Source");
        JsonObject source = project.getAsJsonObject("root").getAsJsonArray("children")
            .get(1).getAsJsonObject();
        String sourceId = source.get("id").getAsString();
        GuideProjectStore.moveSteps(project, List.of(draft.stepId(0)), sourceId);

        JsonObject stale = new JsonObject();
        stale.addProperty("type", "step");
        stale.addProperty("stepId", "missing-step-id");
        JsonArray children = new JsonArray();
        children.add(stale);
        children.addAll(source.getAsJsonArray("children"));
        source.add("children", children);

        GuideProjectStore.duplicateFolder(project, sourceId, draft);
        String copiedStepId = draft.stepId(1);
        GuideProjectStore.reconcile(project, draft);
        assert draft.steps().size() == 2;
        assert GuideProjectStore.rows(project).stream()
            .anyMatch(row -> row.type().equals("step") && row.id().equals(copiedStepId));
    }

    private static void libraryFolderTemplatesInsertAsIndependentEditableCopies() {
        GuideDraft source = GuideDraft.create("Source");
        for (int i = 0; i < 2; i++) {
            JsonObject step = GuideStepType.MESSAGE.createStep();
            step.addProperty("instruction", "Saved " + i);
            step.addProperty("futureRuntimeField", "preserve");
            source.addStep(step, i);
        }
        JsonObject sourceProject = GuideProjectStore.create(source);
        GuideProjectStore.createFolder(sourceProject, "root", "Sequence");
        JsonObject sequence = sourceProject.getAsJsonObject("root").getAsJsonArray("children")
            .get(2).getAsJsonObject();
        GuideProjectStore.createFolder(sourceProject, sequence.get("id").getAsString(), "Nested");
        String nestedId = sequence.getAsJsonArray("children").get(0).getAsJsonObject().get("id").getAsString();
        GuideProjectStore.moveSteps(sourceProject, source.stepIds(), nestedId);
        GuideProjectStore.addPlaceReference(sourceProject, source.stepId(0), "workshop", true, 1);
        JsonObject template = GuideProjectStore.templateForFolder(sourceProject,
            sequence.get("id").getAsString(), source);
        JsonObject libraryItem = GuideLibraryStore.create("Reusable Sequence", "Description", "Mining",
            List.of("mining", "tool"), template);
        JsonObject importedItem = GuideLibraryStore.parse(libraryItem.toString());
        assert importedItem.get("category").getAsString().equals("Mining");
        assert importedItem.getAsJsonArray("tags").size() == 2;

        GuideDraft destination = GuideDraft.create("Destination");
        JsonObject keep = GuideStepType.CAKE.createStep();
        keep.addProperty("instruction", "Do not overwrite");
        destination.addStep(keep, 0);
        JsonObject destinationProject = GuideProjectStore.create(destination);
        GuideProjectStore.insertTemplate(destinationProject, importedItem.getAsJsonObject("root"),
            destination, "root", 1);
        assert destination.steps().size() == 3;
        assert destination.step(0).get("instruction").getAsString().equals("Do not overwrite");
        assert destination.step(1).get("instruction").getAsString().equals("Saved 0");
        assert destination.step(1).get("futureRuntimeField").getAsString().equals("preserve");
        assert GuideProjectStore.placeReferences(destinationProject).getAsJsonArray(destination.stepId(1))
            .get(0).getAsJsonObject().get("placeId").getAsString().equals("workshop");
        assert GuideProjectStore.rows(destinationProject).stream().anyMatch(row ->
            row.type().equals("folder") && row.name().equals("Nested") && row.depth() == 2);
        destination.step(1).addProperty("instruction", "Edited copy");
        assert importedItem.getAsJsonObject("root").getAsJsonArray("children").get(0)
            .getAsJsonObject().getAsJsonArray("children").get(0).getAsJsonObject()
            .getAsJsonObject("step").get("instruction").getAsString().equals("Saved 0");
        assert GuideDraftStore.validationErrors(destination.toJson()).isEmpty();
    }

    private static void savedPlaceReferencesSurviveProjectReloadAndGuideDuplication() throws Exception {
        GuideDraft draft = GuideDraft.create("Place references");
        draft.addStep(GuideStepType.MESSAGE.createStep(), 0);
        JsonObject project = GuideProjectStore.create(draft);
        GuideProjectStore.addPlaceReference(project, draft.stepId(0), "custom-place-id", true, 2, 1);
        GuideProjectStore.addPlaceReference(project, draft.stepId(0), "custom-place-id", true, 2, 1);
        assert GuideProjectStore.placeReferences(project).getAsJsonArray(draft.stepId(0)).size() == 1;

        JsonObject reopened = GuideProjectStore.parseProject(project.toString(),
            GuideDraft.parse(draft.toJson()));
        assert GuideProjectStore.placeReferences(reopened).has(draft.stepId(0));
        GuideDraft duplicate = GuideDraft.parse(draft.toJson());
        JsonObject duplicateProject = GuideProjectStore.copyForDraft(project, draft, duplicate);
        JsonObject refs = GuideProjectStore.placeReferences(duplicateProject);
        assert refs.has(duplicate.stepId(0));
        assert refs.getAsJsonArray(duplicate.stepId(0)).get(0).getAsJsonObject()
            .get("placeId").getAsString().equals("custom-place-id");
        assert refs.getAsJsonArray(duplicate.stepId(0)).get(0).getAsJsonObject()
            .get("entityIndex").getAsInt() == 1;
        assert !refs.has(draft.stepId(0));
    }

    private static void projectNodesMoveRelativeToDropTargets() {
        GuideDraft draft = GuideDraft.create("Drag ordering");
        for (int i = 0; i < 3; i++) draft.addStep(GuideStepType.MESSAGE.createStep(), i);
        JsonObject project = GuideProjectStore.create(draft);
        List<String> ids = draft.stepIds();
        GuideProjectStore.moveNodeRelative(project, ids.get(2), ids.get(0), true);
        List<String> reordered = GuideProjectStore.rows(project).stream()
            .filter(row -> row.type().equals("step")).map(GuideProjectStore.Row::id).toList();
        assert reordered.equals(List.of(ids.get(2), ids.get(0), ids.get(1)));
        GuideProjectStore.moveNodeRelative(project, ids.get(2), ids.get(1), false);
        reordered = GuideProjectStore.rows(project).stream()
            .filter(row -> row.type().equals("step")).map(GuideProjectStore.Row::id).toList();
        assert reordered.equals(ids);
    }

    private static void undoAndRedoRestoreEditorProjectMetadata() {
        GuideDraft draft = GuideDraft.create("Project history");
        draft.addStep(GuideStepType.MESSAGE.createStep(), 0);
        JsonObject project = GuideProjectStore.create(draft);
        draft.attachProject(project);

        draft.checkpoint();
        GuideProjectStore.createFolder(project, "root", "Draft");
        assert GuideProjectStore.rows(project).size() == 3;
        assert draft.undo();
        assert GuideProjectStore.rows(project).size() == 2;
        assert GuideProjectStore.rows(project).get(1).type().equals("step");
        assert draft.redo();
        assert GuideProjectStore.rows(project).size() == 3;
        assert GuideProjectStore.rows(project).stream().anyMatch(row -> row.name().equals("Draft"));
        assert !draft.toJson().contains("placeRefs");
    }

    private static void noOpEditCheckpointsCanBeDiscardedSafely() {
        GuideDraft draft = GuideDraft.create("No-op edit");
        draft.addStep(GuideStepType.MESSAGE.createStep(), 0);
        draft.attachProject(GuideProjectStore.create(draft));
        draft.checkpoint();
        draft.discardLastCheckpointIfUnchanged();
        assert !draft.canUndo();

        draft.checkpoint();
        draft.setName("Changed");
        draft.discardLastCheckpointIfUnchanged();
        assert draft.canUndo();
        assert draft.undo();
        assert draft.name().equals("No-op edit");
    }

    private static void deletingWaypointsKeepsSavedPlaceReferencesAligned() {
        GuideDraft draft = GuideDraft.create("Waypoint references");
        JsonObject step = GuideStepType.MESSAGE.createStep();
        JsonArray points = new JsonArray();
        for (int i = 0; i < 3; i++) {
            JsonObject point = new JsonObject();
            point.addProperty("text", "Point " + i);
            points.add(point);
        }
        JsonObject waypoint = new JsonObject();
        waypoint.add("list", points);
        step.add("waypoint", waypoint);
        draft.addStep(step, 0);
        JsonObject project = GuideProjectStore.create(draft);
        String id = draft.stepId(0);
        GuideProjectStore.addPlaceReference(project, id, "removed", false, 1);
        GuideProjectStore.addPlaceReference(project, id, "shifted", false, 2);
        GuideProjectStore.addPlaceReference(project, id, "navigation", true, 1);

        GuideProjectStore.removeWaypointReferences(project, id, 1);

        JsonArray references = GuideProjectStore.placeReferences(project).getAsJsonArray(id);
        assert references.size() == 2;
        JsonObject shifted = references.get(0).getAsJsonObject();
        assert shifted.get("placeId").getAsString().equals("shifted");
        assert shifted.get("waypointIndex").getAsInt() == 1;
        JsonObject navigation = references.get(1).getAsJsonObject();
        assert navigation.get("placeId").getAsString().equals("navigation");
        assert navigation.get("waypointIndex").getAsInt() == -1;
    }

    private static void asyncGroupingUsesRuntimeEffectiveAtSemantics() {
        GuideDraft draft = GuideDraft.create("Together");
        for (int i = 0; i < 4; i++) {
            JsonObject step = GuideStepType.MESSAGE.createStep();
            step.addProperty("instruction", "Step " + i);
            draft.addStep(step, i);
        }
        assert draft.groupSteps(List.of(1, 2)) == 3;
        assert draft.step(1).getAsJsonObject("async").get("effectiveAt").getAsInt() == 3;
        assert draft.step(2).getAsJsonObject("async").get("effectiveAt").getAsInt() == 3;
        assert GuideDraftStore.validationErrors(draft.toJson()).isEmpty();
        draft.ungroupSteps(List.of(1, 2));
        assert !draft.step(1).has("async");
        assert !draft.step(2).has("async");
        assert draft.groupSteps(List.of(2, 3)) == 3;
        assert draft.step(3).getAsJsonObject("async").get("effectiveAt").getAsInt() == 3;
        assert GuideDraftStore.validationErrors(draft.toJson()).isEmpty();
    }

    private static void externalPlaceFormatsMergeWithoutOverwritingManualEntries() {
        JsonObject graph = com.google.gson.JsonParser.parseString("""
            {"1":{"Position":"-23.0:76.0:-11.0","Name":"Captain Baha","Tags":["npc"],"Neighbours":{"2":2.8}},
             "2":{"Position":"0:70:0"}}
            """).getAsJsonObject();
        JsonArray skyHanni = PlaceDataUpdater.parseSkyHanni(graph, "BACKWATER_BAYOU");
        assert skyHanni.size() == 1;
        JsonObject npc = skyHanni.get(0).getAsJsonObject();
        assert npc.get("name").getAsString().equals("Captain Baha");
        assert npc.get("x").getAsDouble() == -23.0;
        assert npc.get("source").getAsString().equals("SkyHanni-REPO");

        JsonObject neu = com.google.gson.JsonParser.parseString("""
            {"Contact":{"id":"CONTACT_NPC","island":"hub","x":2,"y":72,"z":-92},
             "No Coordinates":{"id":"UNKNOWN_NPC"}}
            """).getAsJsonObject();
        JsonArray neuPlaces = PlaceDataUpdater.parseNeu(neu);
        assert neuPlaces.size() == 2;
        assert PlaceCatalogStore.hasCoordinates(neuPlaces.get(0).getAsJsonObject());
        assert !PlaceCatalogStore.hasCoordinates(neuPlaces.get(1).getAsJsonObject());

        JsonObject hoppity = com.google.gson.JsonParser.parseString("""
            {"apiEggLocations":{"HUB":{"hub_bazaar":"-40:73:-22"}},
             "residentLocations":{"HUB":["Castle"]}}
            """).getAsJsonObject();
        JsonArray hoppityPlaces = PlaceDataUpdater.parseHoppity(hoppity);
        assert hoppityPlaces.size() == 2;
        assert hoppityPlaces.get(0).getAsJsonObject().get("name").getAsString().equals("Hub Bazaar");
        assert hoppityPlaces.get(0).getAsJsonObject().get("sourceId").getAsString()
            .startsWith("HoppityEggLocations:");
        assert !PlaceCatalogStore.hasCoordinates(hoppityPlaces.get(1).getAsJsonObject());

        JsonObject imported = neuPlaces.get(0).getAsJsonObject();
        JsonObject manual = PlaceCatalogStore.createManual("My Contact", "Private Island", 1, 2, 3, "", "", "");
        manual.addProperty("id", imported.get("id").getAsString());
        JsonArray catalog = new JsonArray();
        catalog.add(manual);
        assert PlaceCatalogStore.mergeImported(catalog, neuPlaces) == 1;
        assert catalog.get(0).getAsJsonObject().get("name").getAsString().equals("My Contact");
    }
}
