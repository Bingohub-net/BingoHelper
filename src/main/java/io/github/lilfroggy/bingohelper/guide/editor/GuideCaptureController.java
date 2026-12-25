package io.github.lilfroggy.bingohelper.guide.editor;

import net.minecraft.client.KeyMapping;

public final class GuideCaptureController {
    private static Runnable captureAction;

    private GuideCaptureController() {}

    public static void arm(Runnable action) {
        captureAction = action;
    }

    public static void cancel() {
        captureAction = null;
    }

    public static boolean isArmed() {
        return captureAction != null;
    }

    public static void onTick(KeyMapping captureKey) {
        if (captureAction == null || !captureKey.consumeClick()) return;
        Runnable action = captureAction;
        captureAction = null;
        action.run();
    }
}
