package dev.dov.hack.champ.client.modules.impl.internals;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.config.ModuleConfig;
import dev.dov.hack.champ.client.event.EventBus;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.hud.HudRenderer;
import dev.dov.hack.champ.client.gfx.FullscreenEffects;
import dev.dov.hack.champ.client.utils.audio.AudioUtils;

public class SelfDestruct extends Module {
    private boolean destructionStarted;

    public SelfDestruct() {
        super(new ModuleInfo("Self Destruct", "Shut down Champ for this game session.", ModuleCategory.INTERNALS));
    }

    @Override public boolean isVisible() { return false; }
    @Override public boolean isKeybindable() { return false; }
    @Override public boolean isPersistent() { return false; }

    @Override public void onEnable() {
        if (destructionStarted || ChampClient.eventsDisabled) return;
        if (ChampClient.ModuleConfig != null) ChampClient.ModuleConfig.save("_autosave");
        destructionStarted = true;
        ChampClient.eventsDisabled = true;
        if (ChampClient.screenManager != null) ChampClient.screenManager.close();
        client.send(this::finishSelfDestruct);
    }

    private void finishSelfDestruct() {
        if (ChampClient.screenManager != null) {
            ChampClient.screenManager.close();
            ChampClient.screenManager.destroy();
        }
        if (ChampClient.handlerManager != null) ChampClient.handlerManager.shutdown();
        if (ChampClient.ModuleManager != null) ChampClient.ModuleManager.shutdownExcept(this);
        AudioUtils.shutdown();
        FullscreenEffects.releaseResources();
        EventBus.clear();
        ChampClient.externalRendererActive = false;
        if (ChampClient.externalRenderer != null) {
            try {
                ChampClient.externalRenderer.close();
            } catch (RuntimeException rendererFailure) {
            }
            ChampClient.externalRenderer = null;
        }
        ChampClient.screenManager = null;
        ChampClient.handlerManager = null;
        ChampClient.ModuleManager = null;
        setEnabled(false);
        if (ChampClient.ModuleConfig != null) ChampClient.ModuleConfig.close();
        ChampClient.ModuleConfig = null;
        HudRenderer.INSTANCE.resetTransientState();
    }
}
