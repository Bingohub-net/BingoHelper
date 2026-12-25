package io.github.lilfroggy.bingohelper.guide.editor;

import com.google.gson.JsonObject;

public final class GuideDraftModelTest {
    public static void main(String[] args) {
        createsAnEmptyGuideAtStepZero();
        editingOperationsPreserveOrderAndUnknownData();
        roundTripsAdvancedGuidePropertiesWithoutFlattening();
        allRuntimeTypesHaveFactories();
        rejectsUnsafeDraftFileNames();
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
}
