package io.github.lilfroggy.bingohelper.guide.editor;

import java.util.List;

record GuideGuiCapture(
    String title,
    Integer slotIndex,
    String skyblockId,
    String itemName,
    List<String> lore,
    boolean playerInventory
) {}
