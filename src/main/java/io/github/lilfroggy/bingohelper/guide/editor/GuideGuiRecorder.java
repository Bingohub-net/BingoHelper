package io.github.lilfroggy.bingohelper.guide.editor;

import io.github.lilfroggy.bingohelper.Client;
import io.github.lilfroggy.bingohelper.mixin.accessor.AbstractContainerScreenAccessor;
import io.github.lilfroggy.bingohelper.util.ItemUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class GuideGuiRecorder {
    private static GuideEditorScreen editor;

    private GuideGuiRecorder() {}

    public static void arm(GuideEditorScreen target) {
        editor = target;
        GuideCaptureController.arm(GuideGuiRecorder::capture);
    }

    private static void capture() {
        Screen current = Client.MINECRAFT.gui.screen();
        if (!(current instanceof AbstractContainerScreen<?> containerScreen)) {
            if (editor != null) editor.receiveGuiCapture(new GuideGuiCapture("", null, "", "", List.of(), false));
            return;
        }

        String title = containerScreen.getTitle().getString();

        Slot slot = ((AbstractContainerScreenAccessor) containerScreen).getHoveredSlot();
        if (slot == null) {
            editor.receiveGuiCapture(new GuideGuiCapture(title, null, "", "", List.of(), false));
            return;
        }

        ItemStack stack = slot.getItem();
        String itemName = stack.isEmpty() ? "" : stack.getHoverName().getString();
        List<String> lore = new ArrayList<>();
        if (!stack.isEmpty()) {
            var itemLore = stack.get(DataComponents.LORE);
            if (itemLore != null) {
                itemLore.lines().forEach(line -> {
                    String text = line.getString();
                    if (!text.isBlank()) lore.add(text);
                });
            }
        }
        editor.receiveGuiCapture(new GuideGuiCapture(
            title,
            slot.getContainerSlot(),
            ItemUtils.getId(stack),
            itemName,
            List.copyOf(lore),
            slot.container instanceof Inventory
        ));
    }
}
