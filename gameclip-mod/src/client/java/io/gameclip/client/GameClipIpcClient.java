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
import java.util.Properties;

final class GameClipIpcClient {
    private GameClipIpcClient() {}
    static void sendAsync(MinecraftClient client, String command) { sendAsync(client, command, true); }

    static void sendAsync(MinecraftClient client, String command, boolean notify) {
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
                    socket.setSoTimeout(5000);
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
            client.execute(() -> {
                boolean success = result.startsWith("OK ");
                GameClipHud.setStatus(success ? result.substring(3) : result);
                if (!notify || client.player == null) return;
                client.player.sendMessage(Text.literal(success ? "GameClip: " + result.substring(3)
                        : "GameClip: " + result.substring(4)), true);
            });
        }, "GameClip-IPC-Command");
        worker.setDaemon(true);
        worker.start();
    }
}
