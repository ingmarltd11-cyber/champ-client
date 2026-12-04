package dev.dov.hack.champ.client.handlers;

import dev.dov.hack.champ.client.MinecraftAccess;
import net.minecraft.client.MinecraftClient;

public class ClientHandler implements MinecraftAccess {
    protected static final MinecraftClient CLIENT = MinecraftClient.getInstance();
}
