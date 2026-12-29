package io.gameclip.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;

public final class GameClipHud {
    private static boolean visible;
    private static String status = "WAITING FOR LAUNCHER";
    private GameClipHud() {}
    public static void toggle() { visible = !visible; }
    public static void setStatus(String value) { status = value == null ? "UNKNOWN" : value; }

    public static void register() {
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            if (!visible) return;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.options.hudHidden) return;
            int left = 12, top = 12, width = 218, height = 58;
            drawContext.fill(left, top, left + width, top + height, 0xD916131F);
            drawContext.fill(left, top, left + 3, top + height, 0xFFD0BCFF);
            drawContext.drawText(client.textRenderer, "GAMECLIP", left + 12, top + 8, 0xFFD0BCFF, false);
            int color = status.contains("RECORDING") ? 0xFFB4F0C8
                    : status.startsWith("ERR") ? 0xFFFFB4AB : 0xFFCAC4D0;
            drawContext.drawText(client.textRenderer, status, left + 12, top + 25, color, false);
            drawContext.drawText(client.textRenderer, "F8 record  |  F6 replay", left + 12, top + 40, 0xFFCAC4D0, false);
        });
    }
}
