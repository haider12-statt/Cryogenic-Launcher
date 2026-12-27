package io.gameclip.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class GameClipStudioScreen extends Screen {
    private final List<GameClipIpcClient.ClipInfo> clips = new ArrayList<>();
    private String message = "Connecting to your clip library...";
    private int selected = -1;
    private int scroll;
    private boolean busy;
    private boolean confirmDelete;
    private Identifier previewTexture;
    private int previewWidth = 320;
    private int previewHeight = 180;
    private int previewRequestId;
    private boolean playing;
    private boolean frameLoading;
    private long playheadMs;
    private long durationMs;
    private long trimInMs;
    private long trimOutMs;
    private long nextFrameAt;
    private long lastPlaybackFrameAt;
    private ButtonWidget playbackButton;
    private ButtonWidget audioButton;
    private boolean keepAudio = true;

    public GameClipStudioScreen() { super(Text.literal("GameClip Studio")); }

    @Override
    protected void init() {
        int panelWidth = Math.min(440, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int bottom = this.height - 28;
        addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), button -> refresh())
                .dimensions(left, bottom, 82, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Save Replay"), button ->
                GameClipIpcClient.sendAsync(client, "SAVE_LAST_60"))
                .dimensions(left + 88, bottom, 104, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Record"), button ->
                GameClipIpcClient.sendAsync(client, "TOGGLE"))
                .dimensions(left + 198, bottom, 82, 20).build());
        playbackButton = addDrawableChild(ButtonWidget.builder(Text.literal("Play"), button -> togglePlayback())
                .dimensions(left + panelWidth - 158, bottom, 70, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Close"), button -> closeStudio())
                .dimensions(left + panelWidth - 78, bottom, 78, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Set In"), button -> setTrimIn())
                .dimensions(left + 12, bottom - 50, 62, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Set Out"), button -> setTrimOut())
                .dimensions(left + 80, bottom - 50, 68, 20).build());
        audioButton = addDrawableChild(ButtonWidget.builder(Text.literal("Audio ON"), button -> {
                    keepAudio = !keepAudio;
                    button.setMessage(Text.literal(keepAudio ? "Audio ON" : "Audio OFF"));
                }).dimensions(left + 154, bottom - 50, 80, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Export Trim"), button -> exportTrim())
                .dimensions(left + 242, bottom - 50, 90, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Delete clip"), button -> {
                    if (selected >= 0 && selected < clips.size()) {
                        if (confirmDelete) {
                            deleteSelected();
                            confirmDelete = false;
                            button.setMessage(Text.literal("Delete clip"));
                        } else {
                            confirmDelete = true;
                            message = "Tap Confirm delete to remove this clip";
                            button.setMessage(Text.literal("Confirm delete"));
                        }
                    }
                })
                .dimensions(left + panelWidth - 94, bottom - 25, 94, 20).build());
        refresh();
    }

    private void refresh() {
        if (busy) return;
        playing = false;
        frameLoading = false;
        previewRequestId++;
        if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
        busy = true;
        message = "Refreshing library...";
        GameClipIpcClient.listClips(client, result -> {
            clips.clear();
            clips.addAll(result);
            selected = clips.isEmpty() ? -1 : Math.min(Math.max(selected, 0), clips.size() - 1);
            scroll = Math.min(scroll, Math.max(0, clips.size() - 1));
            message = clips.isEmpty() ? "No clips yet — save a Replay to get started." : clips.size() + " videos in your library";
            busy = false;
            if (selected >= 0) loadPreview(selected);
        }, error -> { message = error; busy = false; });
    }

    private void loadPreview(int index) {
        if (index < 0 || index >= clips.size() || client == null) return;
        final int requestId = ++previewRequestId;
        final String requestedFile = clips.get(index).fileName;
        message = "Loading video preview...";
        GameClipIpcClient.loadFrame(client, requestedFile, 0L, frame -> {
            if (requestId != previewRequestId || selected < 0 || selected >= clips.size()
                    || !requestedFile.equals(clips.get(selected).fileName)) return;
            durationMs = frame.durationMs;
            trimInMs = 0L;
            trimOutMs = durationMs;
            playheadMs = 0L;
            applyPreviewFrame(frame.jpeg);
            message = "Ready · " + String.format(java.util.Locale.US, "%.1f", durationMs / 1000.0) + "s";
        }, error -> {
            if (requestId == previewRequestId) message = "Preview unavailable: " + error;
        });
    }

    private void setTrimIn() {
        if (durationMs <= 0 || selected < 0) {
            message = "Select a clip first";
            return;
        }
        trimInMs = Math.min(playheadMs, Math.max(0L, trimOutMs - 100L));
        message = "Trim start: " + (trimInMs / 1000.0) + "s";
    }

    private void setTrimOut() {
        if (durationMs <= 0 || selected < 0) {
            message = "Select a clip first";
            return;
        }
        trimOutMs = Math.max(playheadMs, Math.min(durationMs, trimInMs + 100L));
        message = "Trim end: " + (trimOutMs / 1000.0) + "s";
    }

    private void exportTrim() {
        if (busy || selected < 0 || durationMs <= 0 || trimOutMs <= trimInMs) {
            message = "Choose a valid trim range first";
            return;
        }
        playing = false;
        frameLoading = false;
        previewRequestId++;
        if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
        busy = true;
        message = keepAudio ? "Exporting MP4 · preserving audio..." : "Exporting MP4 · removing audio...";
        GameClipIpcClient.trimClip(client, clips.get(selected).fileName, trimInMs, trimOutMs, keepAudio, response -> {
            busy = false;
            if (response.startsWith("OK TRIMMED ")) {
                String encoded = response.substring("OK TRIMMED ".length());
                String outputName;
                try {
                    outputName = new String(java.util.Base64.getUrlDecoder().decode(encoded),
                            java.nio.charset.StandardCharsets.UTF_8);
                } catch (IllegalArgumentException invalid) {
                    outputName = "new MP4";
                }
                message = "Export complete · " + outputName;
                selected = 0;
                refresh();
            } else {
                message = response.startsWith("ERR ") ? response.substring(4) : response;
            }
        });
    }

    private void togglePlayback() {
        if (selected < 0 || selected >= clips.size()) {
            message = "Select a clip before playback";
            return;
        }
        playing = !playing;
        if (playbackButton != null) playbackButton.setMessage(Text.literal(playing ? "Pause" : "Play"));
        if (playing) {
            if (durationMs > 0 && playheadMs >= durationMs) playheadMs = 0;
            nextFrameAt = 0L;
            lastPlaybackFrameAt = System.currentTimeMillis();
            requestPlaybackFrame();
        }
    }

    private void requestPlaybackFrame() {
        if (!playing || frameLoading || selected < 0 || selected >= clips.size() || client == null) return;
        frameLoading = true;
        final int requestId = ++previewRequestId;
        final String fileName = clips.get(selected).fileName;
        GameClipIpcClient.loadFrame(client, fileName, playheadMs, frame -> {
            frameLoading = false;
            if (!playing || requestId != previewRequestId || selected < 0 || selected >= clips.size()
                    || !fileName.equals(clips.get(selected).fileName)) return;
            durationMs = frame.durationMs;
            applyPreviewFrame(frame.jpeg);
            long frameNow = System.currentTimeMillis();
            playheadMs += Math.max(80L, frameNow - lastPlaybackFrameAt);
            lastPlaybackFrameAt = frameNow;
            if (durationMs > 0 && playheadMs >= durationMs) playheadMs = 0L;
            nextFrameAt = frameNow + 15L;
        }, error -> {
            frameLoading = false;
            if (requestId == previewRequestId) {
                playing = false;
                if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
                message = "Playback stopped: " + error;
            }
        });
    }

    private void applyPreviewFrame(byte[] bytes) {
        NativeImage image = null;
        try {
            image = NativeImage.read(bytes);
            int imageWidth = image.getWidth();
            int imageHeight = image.getHeight();
            NativeImageBackedTexture texture = new NativeImageBackedTexture(() -> "gameclip-preview", image);
            image = null;
            if (previewTexture != null) client.getTextureManager().destroyTexture(previewTexture);
            previewTexture = Identifier.of("gameclip", "preview");
            client.getTextureManager().registerTexture(previewTexture, texture);
            previewWidth = imageWidth;
            previewHeight = imageHeight;
        } catch (IOException | RuntimeException failure) {
            if (image != null) image.close();
            playing = false;
            if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
            message = "Could not decode playback frame";
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (playing && !frameLoading && System.currentTimeMillis() >= nextFrameAt) requestPlaybackFrame();
    }

    private void deleteSelected() {
        if (selected < 0 || selected >= clips.size() || busy) return;
        playing = false;
        frameLoading = false;
        previewRequestId++;
        if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
        busy = true;
        GameClipIpcClient.deleteClip(client, clips.get(selected).fileName, response -> {
            busy = false;
            if (response.startsWith("OK ")) {
                message = "Clip deleted";
                selected = -1;
                refresh();
            } else message = response.startsWith("ERR ") ? response.substring(4) : response;
        });
    }

    private void closeStudio() { if (client != null) client.setScreen(null); }

    @Override
    public void removed() {
        playing = false;
        frameLoading = false;
        previewRequestId++;
        if (previewTexture != null && client != null) {
            client.getTextureManager().destroyTexture(previewTexture);
            previewTexture = null;
        }
        super.removed();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        if (click.button() == 0) {
            int panelWidth = Math.min(440, this.width - 24);
            int left = (this.width - panelWidth) / 2;
            int timelineY = 12 + 82 + 104 - 7;
            if (selected >= 0 && durationMs > 0 && mouseY >= timelineY - 3 && mouseY <= timelineY + 5
                    && mouseX >= left + 18 && mouseX <= left + 192) {
                double fraction = Math.max(0.0, Math.min(1.0, (mouseX - (left + 18)) / 174.0));
                playheadMs = (long) (durationMs * fraction);
                if (playing) {
                    previewRequestId++;
                    nextFrameAt = 0L;
                    lastPlaybackFrameAt = System.currentTimeMillis();
                    if (!frameLoading) requestPlaybackFrame();
                } else {
                    final int seekRequestId = ++previewRequestId;
                    final String seekFile = clips.get(selected).fileName;
                    GameClipIpcClient.loadFrame(client, seekFile, playheadMs, frame -> {
                        if (seekRequestId == previewRequestId && selected >= 0 && selected < clips.size()
                                && seekFile.equals(clips.get(selected).fileName)) {
                            durationMs = frame.durationMs;
                            applyPreviewFrame(frame.jpeg);
                        }
                    }, error -> {
                        if (seekRequestId == previewRequestId) message = "Seek failed: " + error;
                    });
                }
                return true;
            }
            int listTop = 220;
            int rowHeight = 34;
            int visible = Math.max(1, (this.height - 54 - (12 + 82 + 104 + 22) - 8) / rowHeight);
            if (mouseX >= left + 10 && mouseX <= left + panelWidth - 10
                    && mouseY >= listTop && mouseY < listTop + visible * rowHeight) {
                int index = scroll + (int) ((mouseY - listTop) / rowHeight);
                if (index < clips.size()) {
                    selected = index;
                    confirmDelete = false;
                    playing = false;
                    frameLoading = false;
                    playheadMs = 0L;
                    durationMs = 0L;
                    trimInMs = 0L;
                    trimOutMs = 0L;
                    previewRequestId++;
                    if (playbackButton != null) playbackButton.setMessage(Text.literal("Play"));
                    loadPreview(index);
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        int visible = Math.max(1, (this.height - 54 - (12 + 82 + 54 + 22) - 8) / 34);
        scroll = Math.max(0, Math.min(Math.max(0, clips.size() - visible), scroll - (int) Math.signum(verticalAmount) * 2));
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // The custom opaque panel below paints the entire screen; skip Screen's blur background.
        int panelWidth = Math.min(440, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = 12;
        int panelBottom = this.height - 54;

        context.fill(0, 0, width, height, 0x88060B14);
        context.fill(left, top, left + panelWidth, panelBottom, 0xEF101A29);
        context.fill(left + 1, top + 1, left + panelWidth - 1, top + 2, 0xFF42D7F5);
        context.fill(left + 12, top + 12, left + 42, top + 42, 0xFF18384B);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal("GC"), left + 27, top + 23, 0xFF65E4FF);
        context.drawTextWithShadow(textRenderer, Text.literal("GAMECLIP STUDIO"), left + 52, top + 12, 0xFFF2F8FF);
        context.drawTextWithShadow(textRenderer, Text.literal("YOUR GAME MOMENTS"), left + 52, top + 26, 0xFF7E9AAF);
        context.fill(left + panelWidth - 76, top + 16, left + panelWidth - 14, top + 34, 0xFF173C32);
        String studioState = playing ? "PLAYING" : (selected >= 0 ? "READY" : "IDLE");
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(studioState), left + panelWidth - 45, top + 21,
                playing ? 0xFF76E6B0 : 0xFF9BC2D8);

        context.fill(left + 10, top + 52, left + panelWidth - 10, top + 74, 0xFF172538);
        context.drawTextWithShadow(textRenderer, Text.literal(message), left + 18, top + 59, 0xFFC8D8E8);

        int previewTop = top + 82;
        int previewBottom = previewTop + 104;
        context.fill(left + 12, previewTop, left + panelWidth - 12, previewBottom, 0xFF0A111D);
        context.fill(left + 12, previewTop, left + 14, previewBottom, 0xFF36C8EB);
        if (previewTexture != null) {
            int drawWidth = 178;
            int drawHeight = 100;
            float imageAspect = (float) previewWidth / (float) previewHeight;
            if (imageAspect > 178.0F / 100.0F) {
                drawHeight = Math.max(1, Math.round(178.0F / imageAspect));
            } else {
                drawWidth = Math.max(1, Math.round(100.0F * imageAspect));
            }
            int drawX = left + 14 + (178 - drawWidth) / 2;
            int drawY = previewTop + 2 + (100 - drawHeight) / 2;
            context.drawTexture(RenderPipelines.GUI_TEXTURED, previewTexture, drawX, drawY,
                    0.0F, 0.0F, drawWidth, drawHeight, previewWidth, previewHeight);
            context.drawTextWithShadow(textRenderer, Text.literal("SELECTED CLIP"), left + 204, previewTop + 20, 0xFF8CEAFF);
            if (selected >= 0 && selected < clips.size()) {
                String previewName = clips.get(selected).displayName();
                if (previewName.length() > 25) previewName = previewName.substring(0, 24) + "…";
                context.drawTextWithShadow(textRenderer, Text.literal(previewName), left + 204, previewTop + 38, 0xFFF0F6FC);
                context.drawTextWithShadow(textRenderer, Text.literal(clips.get(selected).sizeMb + " MB · MP4"), left + 204, previewTop + 55, 0xFF91A8BC);
                String previewStatus = playing ? "PLAYING · " + (playheadMs / 1000L) + "s" : "VIDEO PREVIEW";
            context.drawTextWithShadow(textRenderer, Text.literal(previewStatus), left + 204, previewTop + 73,
                    playing ? 0xFF76E6B0 : 0xFF7D98AE);
            }
        } else if (selected >= 0 && selected < clips.size()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("LOADING PREVIEW FRAME…"), this.width / 2, previewTop + 44, 0xFF8CEAFF);
        } else {
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("SELECT A CLIP TO PREVIEW"), this.width / 2, previewTop + 44, 0xFF829AAF);
        }

        int timelineLeft = left + 18;
        int timelineRight = left + 192;
        int timelineY = previewBottom - 7;
        context.fill(timelineLeft, timelineY, timelineRight, timelineY + 2, 0xFF405368);
        if (durationMs > 0 && selected >= 0) {
            int trimStartX = timelineLeft + (int) (174.0 * Math.min(1.0, trimInMs / (double) durationMs));
            int trimEndX = timelineLeft + (int) (174.0 * Math.min(1.0, trimOutMs / (double) durationMs));
            context.fill(trimStartX, timelineY - 2, Math.max(trimStartX + 1, trimEndX), timelineY + 4, 0xFF24647A);
            int progressX = timelineLeft + (int) (174.0 * Math.min(1.0, playheadMs / (double) durationMs));
            context.fill(Math.max(timelineLeft, progressX - 1), timelineY - 3, Math.min(timelineRight, progressX + 1), timelineY + 5, 0xFFB9F4FF);
            context.drawTextWithShadow(textRenderer,
                    Text.literal("IN " + String.format(java.util.Locale.US, "%.1f", trimInMs / 1000.0)
                            + "s  OUT " + String.format(java.util.Locale.US, "%.1f", trimOutMs / 1000.0) + "s"),
                    left + 204, previewTop + 89, 0xFF7D98AE);
        } else {
            context.drawTextWithShadow(textRenderer, Text.literal("Tap timeline to seek"), left + 204, previewTop + 89, 0xFF7D98AE);
        }
        context.drawTextWithShadow(textRenderer, Text.literal("MY CLIPS"), left + 14, previewBottom + 8, 0xFFB8D0E3);
        int listTop = previewBottom + 22;
        int rowHeight = 34;
        int visibleRows = Math.max(1, (panelBottom - listTop - 8) / rowHeight);
        if (clips.isEmpty()) {
            context.fill(left + 12, listTop + 8, left + panelWidth - 12, listTop + 54, 0xAA172538);
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("No clips yet"), this.width / 2, listTop + 19, 0xFFE4F2FF);
            context.drawCenteredTextWithShadow(textRenderer, Text.literal("Press F6 in-game to save your last Replay"), this.width / 2, listTop + 34, 0xFF8FA8BC);
        } else {
            for (int i = scroll; i < Math.min(clips.size(), scroll + visibleRows); i++) {
                int y = listTop + (i - scroll) * rowHeight;
                boolean active = i == selected;
                context.fill(left + 12, y, left + panelWidth - 12, y + 29, active ? 0xFF21445A : 0xFF172538);
                context.fill(left + 17, y + 5, left + 51, y + 24, active ? 0xFF236783 : 0xFF26394C);
                context.drawCenteredTextWithShadow(textRenderer, Text.literal("▶"), left + 34, y + 11, 0xFF8BE8FF);
                String name = clips.get(i).displayName();
                if (name.length() > 30) name = name.substring(0, 29) + "…";
                context.drawTextWithShadow(textRenderer, Text.literal(name), left + 60, y + 5, 0xFFF0F6FC);
                context.drawTextWithShadow(textRenderer, Text.literal(clips.get(i).sizeMb + " MB  ·  MP4"), left + 60, y + 17, 0xFF8FA8BC);
                context.drawTextWithShadow(textRenderer, Text.literal(active ? "●" : "›"), left + panelWidth - 30, y + 9, active ? 0xFF66DFFF : 0xFF6D879C);
            }
        }
        super.render(context, mouseX, mouseY, delta);
    }
}
