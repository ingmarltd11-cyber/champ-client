package dev.dov.hack.champ.client.modules.impl.internals;

import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.init.CatalogSettings;
import dev.dov.hack.champ.client.init.CatalogText;
import dev.dov.hack.champ.client.config.ModuleConfig;
import dev.dov.hack.champ.client.config.NameRegistry;
import dev.dov.hack.champ.client.event.EventBus;
import dev.dov.hack.champ.client.modules.impl.internals.ClientCleanupAction;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.hud.HudRenderer;
import dev.dov.hack.champ.client.gfx.FullscreenEffects;
import dev.dov.hack.champ.client.gui.ScreenManager;
import dev.dov.hack.champ.client.gui.dashboard.DashboardController;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.TextSetting;
import dev.dov.hack.champ.client.utils.audio.AudioUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

public class SelfDestruct extends Module {
    private boolean destructionStarted;
    private static BooleanSetting replaceMods;
    private static TextSetting url;

    public SelfDestruct() {
        super(new ModuleInfo(CatalogText.literal("Self Destruct"), CatalogText.literal("Self destructs the client to hide any traces of itself"), ModuleCategory.INTERNALS));
    }

    @Override
    public void postInitialize() {
        url.setVisibilityPredicate(ignored -> replaceMods.getValue());
    }

    @Override
    public boolean isPersistent() { return false; }

    @Override
    public void onEnable() {
        if (destructionStarted || ChampClient.eventsDisabled) return;
        initializeClass(ModuleConfig.class);
        if (ChampClient.ModuleConfig != null) {
            try {
                initializeClass(ModuleConfig.class);
                ChampClient.ModuleConfig.save("_autosave");
            } catch (RuntimeException saveFailure) {
            }
        }
        destructionStarted = true;
        ChampClient.eventsDisabled = true;
        initializeClass(ScreenManager.class);
        if (ChampClient.screenManager != null) {
            initializeClass(ScreenManager.class);
            ChampClient.screenManager.close();
        }
        initializeClass(MinecraftClient.class);
        client.send(this::finishSelfDestruct);
    }

    private void finishSelfDestruct() {
        List<ClientCleanupAction> actions = new ClientStringCleanup(ChampClient.class).collectActions(
                NameRegistry.class, () -> DashboardController.INSTANCE, () -> HudRenderer.INSTANCE);
        if (replaceMods.getValue()) replaceModFiles();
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
        Set<String> strings = Collections.newSetFromMap(new IdentityHashMap<>());
        NameRegistry.collectAssignedNames(strings);
        HudRenderer.INSTANCE.collectKeybindIds(strings);
        HudRenderer.INSTANCE.resetTransientState();
        NameRegistry.clearAssignments();
        actions.forEach(ClientCleanupAction::clear);
        actions.clear();
        ClientStringCleanup.clearStrings(strings);
        strings.clear();
        System.gc();
    }

    
    private void replaceModFiles() {
        return;
    }

    
    private Path resolveModPath(String expectedProtocol, String modId) {
        try {
            CodeSource source = ChampClient.class.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null
                    && expectedProtocol.equalsIgnoreCase(source.getLocation().getProtocol())) {
                Path path = Path.of(source.getLocation().toURI());
                if (Files.isRegularFile(path)) return path;
            }
        } catch (Exception unavailableCodeSource) {
        }
        return FabricLoader.getInstance().getModContainer(modId)
                .map(container -> container.getOrigin().getPaths())
                .filter(paths -> !paths.isEmpty())
                .map(paths -> paths.get(0))
                .filter(Files::isRegularFile)
                .orElse(null);
    }

    private static void initializeClass(Class<?> type) {
        try {
            Class.forName(type.getName(), true, type.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Resolved class initialization failed", failure);
        }
    }

    
    public static void appendBootstrapSettings(SelfDestruct Module) {
        CatalogSettings.append(Module, replaceMods);
        CatalogSettings.append(Module, url);
    }

    
    public static void assignBootstrapSettings(SelfDestruct Module, BooleanSetting preparedReplaceMods, TextSetting preparedUrl) {
        replaceMods = preparedReplaceMods;
        url = preparedUrl;
    }
}
