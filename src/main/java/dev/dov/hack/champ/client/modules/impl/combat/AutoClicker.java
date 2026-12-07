package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.init.CatalogSettings;
import dev.dov.hack.champ.client.init.CatalogText;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.FrameStartEvent;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.mixin.accessor.KeyBindingAccessor;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderState;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ChoiceSetting;
import dev.dov.hack.champ.client.settings.FloatRangeSetting;
import dev.dov.hack.champ.client.settings.HotbarSlotsSetting;
import dev.dov.hack.champ.client.settings.ItemListSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import java.util.concurrent.ThreadLocalRandom;

public class AutoClicker extends Module {
    private static final CharSequence randomizationOption2 = CatalogText.literal("None");
    private static final CharSequence randomizationOption = CatalogText.literal("Normal");
    private static FloatRangeSetting cps;
    private static ChoiceSetting randomization;
    private static ItemListSetting itemWhitelist;
    private static HotbarSlotsSetting hotbarWhitelist;
    private static BooleanSetting requireClick;
    private static BooleanSetting breakBlocks;
    private final ChoiceSetting buttons = new ChoiceSetting("Click Buttons", "Left", "Left", "Right", "Both");
    private final IntSetting rightCps = new IntSetting("Right CPS", 8, 1, 20, " CPS");
    private final IntSetting breakDelay = new IntSetting("Break Start Delay", 2, 0, 20, " ticks");
    private final IntSetting variation = new IntSetting("Timing Variation", 15, 0, 80, "%");
    private final IntSetting jitter = new IntSetting("Jitter", 0, 0, 20, " x 0.1 degrees");
    private final BooleanSetting entityOnly = new BooleanSetting("Left Click Entities Only", false);
    private final BooleanSetting waitCooldown = new BooleanSetting("Wait For Attack Cooldown", false);
    private long nextLeft;
    private long nextRight;
    private BlockPos miningTarget;
    private int miningSince;
    private ClientPlayerEntity owner;
    private float yawOffset;
    private float pitchOffset;

    public AutoClicker() {
        super(new ModuleInfo(CatalogText.literal("Auto Clicker"), CatalogText.literal("Automatically clicks the selected mouse buttons"), ModuleCategory.COMBAT));
    }


    public static void appendBootstrapSettings(AutoClicker Module) {
        CatalogSettings.append(Module, cps);
        CatalogSettings.append(Module, randomization);
        CatalogSettings.append(Module, itemWhitelist);
        CatalogSettings.append(Module, hotbarWhitelist);
        CatalogSettings.append(Module, requireClick);
        CatalogSettings.append(Module, breakBlocks);
        CatalogSettings.append(Module, Module.buttons);
        CatalogSettings.append(Module, Module.rightCps);
        CatalogSettings.append(Module, Module.breakDelay);
        CatalogSettings.append(Module, Module.variation);
        CatalogSettings.append(Module, Module.jitter);
        CatalogSettings.append(Module, Module.entityOnly);
        CatalogSettings.append(Module, Module.waitCooldown);
    }

    public static CharSequence bootstrapRandomizationOption() { return randomizationOption; }
    public static CharSequence bootstrapRandomizationOption2() { return randomizationOption2; }

    public static void assignBootstrapSettings(AutoClicker Module, HotbarSlotsSetting preparedHotbarWhitelist, BooleanSetting preparedBreakBlocks, ItemListSetting preparedItemWhitelist, BooleanSetting preparedRequireClick, FloatRangeSetting preparedCps, ChoiceSetting preparedRandomization) {
        hotbarWhitelist = preparedHotbarWhitelist;
        breakBlocks = preparedBreakBlocks;
        itemWhitelist = preparedItemWhitelist;
        requireClick = preparedRequireClick;
        cps = preparedCps;
        randomization = preparedRandomization;
    }

    @Override
    public void postInitialize() {
        requireClick.description("Only repeat a button while its binding is held");
        breakBlocks.description("Continue mining after aiming at the same block for the start delay");
        breakDelay.setVisibilityPredicate(v -> breakBlocks.getValue() && !buttons.isSelected("Right"));
        rightCps.setVisibilityPredicate(v -> !buttons.isSelected("Left"));
        variation.setVisibilityPredicate(v -> !randomization.isSelected("None"));
    }

    @Override public void onDisable() {
        reset();
        super.onDisable();
    }

    private void reset() {
        if (owner != null && (yawOffset != 0 || pitchOffset != 0)) applyJitter(0);
        owner = null;
        miningTarget = null;
        nextLeft = nextRight = 0;
    }

    private boolean ready() {
        return !isOutsideWorld() && MinecraftRenderState.getScreen() == null && client.currentScreen == null
            && client.isWindowFocused() && client.player.isAlive() && !client.player.isSpectator()
            && !client.player.isUsingItem() && client.interactionManager != null
            && itemWhitelist.acceptsHeldItem() && hotbarWhitelist.permitsCurrentSlot();
    }

    public boolean miningInput(boolean pressed) {
        if (!isEnabled() || !ready() || buttons.isSelected("Right") || !breakBlocks.getValue()
            || entityOnly.getValue() || (requireClick.getValue() && !pressed)
            || !(client.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            miningTarget = null;
            return pressed;
        }
        if (!hit.getBlockPos().equals(miningTarget)) {
            miningTarget = hit.getBlockPos();
            miningSince = client.player.age;
        }
        return client.player.age - miningSince >= breakDelay.getValue();
    }

    @Subscribe
    private void onFrameStart(FrameStartEvent event) {
        if (owner != client.player) reset();
        if (!ready()) {
            reset();
            return;
        }
        if (client.crosshairTarget instanceof EntityHitResult hit && Teams.protects(hit.getEntity())) {
            reset();
            return;
        }
        owner = client.player;
        long now = System.nanoTime();
        HitResult.Type target = client.crosshairTarget == null ? HitResult.Type.MISS : client.crosshairTarget.getType();
        boolean clicked = false;
        if (!buttons.isSelected("Right") && (!requireClick.getValue() || client.options.attackKey.isPressed())
            && target != HitResult.Type.BLOCK && (!entityOnly.getValue() || target == HitResult.Type.ENTITY)
            && (!waitCooldown.getValue() || owner.getAttackCooldownProgress(0) >= 1) && now >= nextLeft) {
            client.attackCooldown = 0;
            queueClick(client.options.attackKey);
            nextLeft = now + interval((cps.getLower() + cps.getUpper()) / 2.0, true);
            clicked = true;
        }
        if (!buttons.isSelected("Left") && (!requireClick.getValue() || client.options.useKey.isPressed()) && now >= nextRight) {
            queueClick(client.options.useKey);
            nextRight = now + interval(rightCps.getValue(), false);
            clicked = true;
        }
        if (clicked || jitter.getValue() == 0 && (yawOffset != 0 || pitchOffset != 0)) {
            applyJitter(clicked ? jitter.getValue() : 0);
        }
    }

    private static void queueClick(KeyBinding binding) {
        var key = (KeyBindingAccessor) binding;
        key.setTimesPressed(key.getTimesPressed() + 1);
    }

    private long interval(double rate, boolean left) {
        var random = ThreadLocalRandom.current();
        double multiplier = 1;
        if (!randomization.isSelected("None")) {
            if (left) rate = cps.sampleGaussian();
            double noise = randomization.isSelected("Normal") ? random.nextDouble() - random.nextDouble() : random.nextDouble(-1, 1);
            if (randomization.isSelected("Extra Plus") && random.nextDouble() < 0.15) noise = random.nextDouble(1, 2);
            multiplier += noise * variation.getValue() / 100.0;
        }
        return Math.max(50_000_000L, (long) (1_000_000_000L * multiplier / Math.clamp(rate, 1, 20)));
    }

    private void applyJitter(int strength) {
        var random = ThreadLocalRandom.current();
        float amplitude = strength / 10f;
        float nextYaw = (random.nextFloat() * 2 - 1) * amplitude;
        float basePitch = MathHelper.clamp(owner.getPitch() - pitchOffset, -90, 90);
        owner.setYaw(owner.getYaw() - yawOffset + nextYaw);
        owner.setPitch(MathHelper.clamp(basePitch + (random.nextFloat() * 2 - 1) * amplitude, -90, 90));
        pitchOffset = owner.getPitch() - basePitch;
        yawOffset = nextYaw;
    }
}
