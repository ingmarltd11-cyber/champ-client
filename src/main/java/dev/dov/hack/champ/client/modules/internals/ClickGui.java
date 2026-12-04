package dev.dov.hack.champ.client.modules.internals;
import dev.dov.hack.champ.client.ChampClient;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.gui.ScreenManager;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.FloatSetting;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.system.Platform;

public class ClickGui extends Module {
    public static FloatSetting scrollSpeed;
    public static BooleanSetting streamProof;
    public static final boolean SUPPORTS_STREAM_PROOF;
    private static final String SCROLL_SPEED_TOOLTIP;

    static {
        SCROLL_SPEED_TOOLTIP = "Timing";
        SUPPORTS_STREAM_PROOF =
                Platform.get() == Platform.WINDOWS || Platform.get() == Platform.MACOSX;
    }

    
    public ClickGui() {
        super(new ModuleInfo(dev.dov.hack.champ.client.init.CatalogText.literal("Click GUI"), dev.dov.hack.champ.client.init.CatalogText.literal("Click-based GUI"), dev.dov.hack.champ.client.modules.ModuleCategory.INTERNALS, 344));
    }

    @Override
    public void postInitialize() {
        streamProof.onChange(ClickGui::applyStreamProofSetting);
        streamProof.setVisibilityPredicate(ClickGui::isStreamProofSettingVisible);
        scrollSpeed.tooltip(SCROLL_SPEED_TOOLTIP);
    }

    @Override
    public void toggle() {
        if (isEnabled()) {
            if (ChampClient.screenManager != null) {
                ChampClient.screenManager.close();
            }
            return;
        }
        setEnabled(true);
    }

    
    @Override
    public void onEnable() {
        try {
            try {
                initializeScreenManagerType();
                if (ChampClient.screenManager != null) {
                    ChampClient.screenManager.open();
                }
            } catch (Exception failure) {
                failure.printStackTrace();
            }
        } finally {
            setEnabled(false);
        }
    }

    
    @Override
    public boolean isEnabled() {
        initializeScreenManagerType();
        return ChampClient.screenManager != null && ChampClient.screenManager.isOpen();
    }

    @Override
    public boolean recordsStateChanges() {
        return false;
    }

    @Override
    public boolean persistsEnabledState() {
        return false;
    }

    public float getScrollSpeed() {
        return scrollSpeed.getValue();
    }

    private static boolean isStreamProofSettingVisible(Object context) {
        return SUPPORTS_STREAM_PROOF;
    }

    private static void applyStreamProofSetting() {
        ChampClient.setExternalRendererEnabled(streamProof.getValue() && SUPPORTS_STREAM_PROOF);
        MinecraftClient currentClient = MinecraftClient.getInstance();
        if (currentClient == null || currentClient.getWindow() == null) {
            return;
        }
        ((dev.dov.hack.champ.client.platform.Platform.DisplayControl) (Object) currentClient.getWindow()).invalidateFullscreenState();
    }

    private static void initializeScreenManagerType() {
        try {
            Class.forName(ScreenManager.class.getName(), true, ScreenManager.class.getClassLoader());
        } catch (ClassNotFoundException failure) {
            throw new IllegalStateException("Resolved class initialization failed", failure);
        }
    }

}
