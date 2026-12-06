package dev.dov.hack.champ.client.cloud;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dov.hack.champ.client.ChampClient;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import oshi.SystemInfo;

public final class ChampCloud {
    private static final URI ENDPOINT = URI.create("https://htraffuxxyoqsexxypwh.supabase.co/rest/v1/rpc/champ_client_request");
    private static final String PUBLIC_KEY = "sb_publishable_HoyZcqGGPcjM8nd5P1J74g_9AatBXP6";
    private static final String PAIR = "Open https://champ-client-dusky.vercel.app/account.html and pair this client. Save champ-device.txt in config/champ/.";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private final String token;
    private final String device;

    private ChampCloud(String token, String device) {
        this.token = token;
        this.device = device;
    }

    public static ChampCloud connect() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("champ/champ-device.txt");
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 256) throw new IllegalStateException(PAIR);
            String token = Files.readString(file).strip();
            if (!token.matches("[0-9a-f]{64}")) throw new IllegalStateException(PAIR);
            String uuid = new SystemInfo().getHardware().getComputerSystem().getHardwareUUID().strip().toLowerCase(Locale.ROOT);
            if (!uuid.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}") || uuid.replace("-", "").matches("0+|f+"))
                throw new IllegalStateException("Champ could not read a valid system hardware UUID.");
            byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(("champ/v1/" + token + "/" + uuid).getBytes(StandardCharsets.UTF_8));
            var cloud = new ChampCloud(token, HexFormat.of().formatHex(fingerprint));
            if (!cloud.request("check", null).getAsBoolean()) throw new IllegalStateException(PAIR);
            return cloud;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Champ license check interrupted.", interrupted);
        } catch (IOException | java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException("Champ license check failed. " + failure.getMessage(), failure);
        }
    }

    private JsonElement request(String action, JsonObject snapshot) throws IOException, InterruptedException {
        var body = new JsonObject();
        body.addProperty("p_action", action);
        body.addProperty("p_token", token);
        body.addProperty("p_device", device);
        if (snapshot != null) body.add("p_snapshot", snapshot);
        var req = HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(8))
                .header("apikey", PUBLIC_KEY).header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        var response = HTTP.send(req,HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 401 || response.statusCode() == 403)
            throw new IOException("License or device rejected. " + PAIR);
        if (response.statusCode() / 100 != 2) throw new IOException("Cloud request failed (HTTP " + response.statusCode() + ").");
        return JsonParser.parseString(response.body());
    }

    public void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> dispatcher.register(
                ClientCommandManager.literal("champcloud")
                        .then(ClientCommandManager.literal("save").executes(context -> sync(true)))
                        .then(ClientCommandManager.literal("load").executes(context -> sync(false)))));
    }

    private int sync(boolean save) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (ChampClient.ModuleConfig == null || !BUSY.compareAndSet(false,true)) return 0;
        var snapshot = new JsonObject();
        try {
            if (save) snapshot.add("settings", ChampClient.ModuleConfig.capture().get("settings"));
            CompletableFuture.supplyAsync(() -> {
                try { return request(save ? "save" : "load", save ? snapshot : null); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Interrupted"); }
                catch (IOException e) { throw new IllegalStateException(e.getMessage()); }
            }).whenComplete((result, error) -> client.execute(() -> {
                try {
                    if (client.player == null || ChampClient.ModuleConfig == null) return;
                    String message;
                    if (error != null) message = "Cloud request failed. Check your connection and account pairing.";
                    else if (save) message = "Cloud config saved.";
                    else if (result == null || result.isJsonNull()) message = "No cloud config saved yet.";
                    else {
                        var local = ChampClient.ModuleConfig.capture();
                        local.add("settings", result.getAsJsonObject().getAsJsonArray("settings"));
                        message = ChampClient.ModuleConfig.loadSnapshot(local.toString()) ? "Cloud config loaded." : "Invalid cloud config.";
                    }
                    client.player.sendMessage(Text.literal("[Champ] " + message), false);
                } finally { BUSY.set(false); }
            }));
        } catch (RuntimeException error) { BUSY.set(false); throw error; }
        return 1;
    }
}
