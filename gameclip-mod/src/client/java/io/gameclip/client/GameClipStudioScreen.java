package io.gameclip.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public final class GameClipStudioScreen extends Screen {
    private final List<String> clips = new ArrayList<>();
    private String message = "Loading your clips...";
    private int scroll = 0;

    public GameClipStudioScreen() {
        super(Text.literal("GameClip Studio"));
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(150, (this.width - 36) / 2);
        int left = (this.width - buttonWidth * 2 - 8) / 2;
        int top = this.height - 52;
        addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), button -> refresh())
                .dimensions(left, top, buttonWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Close"), button -> close())
                .dimensions(left + buttonWidth + 8, top, buttonWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Replay 60s"), button ->
                GameClipIpcClient.sendAsync(client, "SAVE_LAST_60"))
                .dimensions(left, top - 26, buttonWidth, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Record"), button ->
                GameClipIpcClient.sendAsync(client, "TOGGLE"))
                .dimensions(left + buttonWidth + 8, top - 26, buttonWidth, 20).build());
        refresh();
    }

    private void refresh() {
        message = "Refreshing clip library...";
        GameClipIpcClient.listClips(client, result -> {
            clips.clear();
            clips.addAll(result);
            message = clips.isEmpty() ? "No clips yet. Save a Replay with F6." : clips.size() + " clips";
            scroll = 0;
        }, error -> message = error);
    }

    private void close() {
        if (client != null) client.setScreen(null);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        scroll = Math.max(0, Math.min(Math.max(0, clips.size() - 1), scroll - (int) Math.signum(verticalAmount) * 2));
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context, mouseX, mouseY, delta);
        int panelWidth = Math.min(360, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = 18;
        context.fill(left, top, left + panelWidth, this.height - 62, 0xE6101726);
        context.fill(left, top, left + panelWidth, top + 2, 0xFF23C9F4);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("GAMECLIP STUDIO"), this.width / 2, top + 12, 0xFF70DFFF);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("Simple video workspace"), this.width / 2, top + 27, 0xFFB8C7D9);
        context.drawTextWithShadow(textRenderer, Text.literal(message), left + 12, top + 48, 0xFFFFFFFF);
        int y = top + 66;
        int visibleRows = Math.max(1, (this.height - y - 78) / 31);
        for (int i = scroll; i < Math.min(clips.size(), scroll + visibleRows); i++) {
            String name = clips.get(i);
            context.fill(left + 8, y - 4, left + panelWidth - 8, y + 23, 0xA927354A);
            context.drawTextWithShadow(textRenderer, Text.literal(name), left + 16, y + 3, 0xFFFFFFFF);
            y += 31;
        }
        super.render(context, mouseX, mouseY, delta);
    }
}
