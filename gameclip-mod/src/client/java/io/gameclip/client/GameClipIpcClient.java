package io.gameclip.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

final class GameClipIpcClient {
    static final class ClipInfo {
        final String fileName;
        final String sizeMb;
        ClipInfo(String fileName, String sizeMb) {
            this.fileName = fileName;
            this.sizeMb = sizeMb;
        }
        String displayName() { return fileName.replaceFirst("\\.[^.]+$", ""); }
    }

    static final class VideoFrame {
        final long durationMs;
        final byte[] jpeg;
        VideoFrame(long durationMs, byte[] jpeg) {
            this.durationMs = durationMs;
            this.jpeg = jpeg;
        }
    }

    static void loadFrame(MinecraftClient client, String fileName, long timestampMs,
                          Consumer<VideoFrame> onSuccess, Consumer<String> onError) {
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(fileName.getBytes(StandardCharsets.UTF_8));
        requestAsync(client, "FRAME " + encoded + ":" + Math.max(0L, timestampMs), response -> {
            if (!response.startsWith("OK FRAME ")) {
                onError.accept(response.startsWith("ERR ") ? response.substring(4) : response);
                return;
            }
            try {
                String payload = response.substring("OK FRAME ".length());
                int separator = payload.indexOf(' ');
                if (separator <= 0) throw new IllegalArgumentException("Invalid frame response");
                long duration = Long.parseLong(payload.substring(0, separator));
                byte[] jpeg = Base64.getDecoder().decode(payload.substring(separator + 1));
                onSuccess.accept(new VideoFrame(duration, jpeg));
            } catch (IllegalArgumentException failure) {
                onError.accept("Invalid video frame data");
            }
        });
    }

    private GameClipIpcClient() {}
    static void sendAsync(MinecraftClient client, String command) { sendAsync(client, command, true); }

    static void sendAsync(MinecraftClient client, String command, boolean notify) {
        requestAsync(client, command, response -> {
            boolean success = response.startsWith("OK ");
            GameClipHud.setStatus(success ? response.substring(3) : response);
            if (!notify || client.player == null) return;
            client.player.sendMessage(Text.literal(success ? "GameClip: " + response.substring(3)
                    : "GameClip: " + response.substring(4)), true);
        });
    }

    static void listClips(MinecraftClient client, Consumer<List<ClipInfo>> onSuccess, Consumer<String> onError) {
        requestAsync(client, "LIST", response -> {
            if (!response.startsWith("OK CLIPS ")) {
                onError.accept(response.startsWith("ERR ") ? response.substring(4) : response);
                return;
            }
            String payload = response.substring("OK CLIPS ".length());
            List<ClipInfo> clips = new ArrayList<>();
            if (!payload.isBlank()) {
                for (String item : payload.split(",")) {
                    String[] fields = item.split(":", 2);
                    if (fields.length == 2) {
                        try {
                            clips.add(new ClipInfo(new String(Base64.getUrlDecoder().decode(fields[0]), StandardCharsets.UTF_8), fields[1]));
                        } catch (IllegalArgumentException ignored) { }
                    }
                }
            }
            onSuccess.accept(clips);
        });
    }

    static void loadThumbnail(MinecraftClient client, String fileName, Consumer<byte[]> onSuccess, Consumer<String> onError) {
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(fileName.getBytes(StandardCharsets.UTF_8));
        requestAsync(client, "THUMB " + encoded, response -> {
            if (!response.startsWith("OK THUMB ")) {
                onError.accept(response.startsWith("ERR ") ? response.substring(4) : response);
                return;
            }
            try {
                onSuccess.accept(Base64.getDecoder().decode(response.substring("OK THUMB ".length())));
            } catch (IllegalArgumentException failure) {
                onError.accept("Invalid thumbnail data");
            }
        });
    }

    static void trimClip(MinecraftClient client, String fileName, long startMs, long endMs, boolean keepAudio,
                          Consumer<String> callback) {
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(fileName.getBytes(StandardCharsets.UTF_8));
        requestAsync(client, "TRIM " + encoded + ":" + Math.max(0L, startMs) + ":" + Math.max(0L, endMs) + ":" + (keepAudio ? "1" : "0"), callback);
    }

    static void deleteClip(MinecraftClient client, String fileName, Consumer<String> callback) {
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(fileName.getBytes(StandardCharsets.UTF_8));
        requestAsync(client, "DELETE " + encoded, callback);
    }

    private static void requestAsync(MinecraftClient client, String command, Consumer<String> callback) {
        Thread worker = new Thread(() -> {
            String response;
            try {
                Path tokenPath = client.runDirectory.toPath().resolve("config").resolve("gameclip").resolve("bridge.properties");
                Properties properties = new Properties();
                try (InputStream input = Files.newInputStream(tokenPath)) { properties.load(input); }
                String token = properties.getProperty("token");
                int port = Integer.parseInt(properties.getProperty("port"));
                if (token == null || token.isBlank() || port < 1 || port > 65535)
                    throw new IllegalStateException("Invalid launcher IPC token");
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
                    socket.setSoTimeout(120000);
                    BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
                    writer.println("AUTH " + token);
                    if (!"OK AUTH".equals(reader.readLine())) throw new SecurityException("Launcher rejected GameClip authentication");
                    writer.println(command);
                    response = reader.readLine();
                    if (response == null) throw new IllegalStateException("Launcher closed GameClip IPC");
                }
            } catch (Throwable failure) {
                response = "ERR " + (failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
            }
            final String result = response;
            client.execute(() -> callback.accept(result));
        }, "GameClip-IPC-Command");
        worker.setDaemon(true);
        worker.start();
    }
}
