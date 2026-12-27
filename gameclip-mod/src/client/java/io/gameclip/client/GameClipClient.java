package io.gameclip.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public final class GameClipClient implements ClientModInitializer {
    private static KeyBinding toggleOverlayKey;
    private static KeyBinding toggleRecordingKey;
    private static KeyBinding saveReplayKey;
    private static KeyBinding diagnosticsKey;
    private static KeyBinding openStudioKey;

    @Override
    public void onInitializeClient() {
        toggleOverlayKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.gameclip.toggle_overlay", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F7, KeyBinding.Category.MISC));
        saveReplayKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.gameclip.save_replay", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F6, KeyBinding.Category.MISC));
        toggleRecordingKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.gameclip.toggle_recording", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F8, KeyBinding.Category.MISC));
        diagnosticsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.gameclip.diagnostics", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F9, KeyBinding.Category.MISC));
        openStudioKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.gameclip.open_studio", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F10, KeyBinding.Category.MISC));

        GameClipHud.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player != null && ++statusPollTicks >= 100) {
                statusPollTicks = 0;
                GameClipIpcClient.sendAsync(client, "STATUS", false);
            }
            while (toggleOverlayKey.wasPressed()) GameClipHud.toggle();
            while (toggleRecordingKey.wasPressed()) GameClipIpcClient.sendAsync(client, "TOGGLE");
            while (saveReplayKey.wasPressed()) GameClipIpcClient.sendAsync(client, "SAVE_LAST_CONFIGURED");
            while (diagnosticsKey.wasPressed()) GameClipIpcClient.sendAsync(client, "DIAGNOSTICS");
            while (openStudioKey.wasPressed()) {
                if (client.player != null) client.setScreen(new GameClipStudioScreen());
            }
        });
    }

    private int statusPollTicks;
}
