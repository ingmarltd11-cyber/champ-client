package dev.dov.hack.champ.client.init;

import net.fabricmc.api.ModInitializer;

public final class Initializer implements ModInitializer {
    
    @Override
    public void onInitialize() {
        var cloud = dev.dov.hack.champ.client.cloud.ChampCloud.connect();
        ClientBootstrap.initializeCatalog();
        cloud.registerCommands();
    }
}
