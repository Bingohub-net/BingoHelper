package io.github.lilfroggy.bingohelper.guide.editor;

import java.util.ArrayList;
import java.util.List;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

public enum GuideStepType {
    MESSAGE("message", "Message", "Wait for a chat message.", fields("criteria")),
    CAKE("cake", "Cake", "Collect the bingo cake.", List.of()),
    SELL("sell", "Sell", "Sell listed items.", fields("items")),
    BUY("buy", "Buy", "Buy item quantities.", fields("items")),
    HAS("has", "Has", "Have the listed items.", fields("items")),
    AREA("area", "Area", "Enter an area.", fields("area")),
    SUB_AREA("subArea", "Sub-area", "Enter a sub-area.", fields("subArea")),
    ENCHANT("enchant", "Enchant", "Apply an enchantment.", fields("items")),
    REFORGE("reforge", "Reforge", "Apply a reforge.", fields("items")),
    GUI_ITEM("guiItem", "GUI Item", "Wait for an item in a menu.", fields("guiName", "slotIndex", "skyblockId", "has", "doesntHave", "playerInv")),
    CLICK_SLOT("clickSlot", "GUI Click", "Wait for a menu slot click.", fields("guiName", "slotIndex", "skyblockId", "has", "doesntHave", "playerInv")),
    SKILL("skill", "Skill", "Reach a skill level.", fields("skill", "level")),
    COLLECTION("collection", "Collection", "Reach a collection level.", fields("collection", "level")),
    STORE("store", "Store", "Store listed items.", fields("items")),
    RETRIEVE("retrieve", "Retrieve", "Retrieve listed items.", fields("items")),
    EXPERIENCE("experience", "Experience", "Reach a SkyBlock level.", fields("level")),
    UPGRADE_MINION("upgradeMinion", "Upgrade Minion", "Upgrade a minion.", fields("minionId", "fromLevel", "toLevel")),
    MOB_TYPES("mobTypes", "Mob Types", "Unlock listed mob types.", fields("mobTypes")),
    SUPERCRAFT("supercraft", "Supercraft", "Craft item quantities.", fields("items"));

    public final String id;
    public final String label;
    public final String description;
    public final List<String> properties;

    GuideStepType(String id, String label, String description, List<String> properties) {
        this.id = id;
        this.label = label;
        this.description = description;
        this.properties = properties;
    }

    public JsonObject createStep() {
        JsonObject step = new JsonObject();
        step.addProperty("type", id);
        step.addProperty("instruction", "");
        for (String property : properties) {
            if (property.equals("items") || property.equals("mobTypes")) {
                if (id.equals("sell") || id.equals("store") || id.equals("retrieve") || id.equals("mobTypes")) {
                    step.add(property, new JsonArray());
                } else {
                    step.add(property, new JsonObject());
                }
            } else if (property.equals("playerInv")) {
                step.addProperty(property, false);
            } else if (property.equals("slotIndex") || property.equals("fromLevel") || property.equals("toLevel") || property.equals("level")) {
                step.addProperty(property, 1);
            } else {
                step.addProperty(property, "");
            }
        }
        return step;
    }

    public static GuideStepType fromId(String id) {
        for (GuideStepType type : values()) if (type.id.equals(id)) return type;
        return null;
    }

    private static List<String> fields(String... names) {
        List<String> fields = new ArrayList<>();
        for (String name : names) fields.add(name);
        return List.copyOf(fields);
    }
}
