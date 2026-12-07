package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.modules.internals.SilentAim;

import dev.dov.hack.champ.client.init.CatalogSettings;
import dev.dov.hack.champ.client.init.CatalogText;
import dev.dov.hack.champ.client.event.EventPriority;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.AttackKeyEvent;
import dev.dov.hack.champ.client.event.input.HandleInputEvent;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.KeybindSetting;
import dev.dov.hack.champ.client.keyboard.InputKey;
import dev.dov.hack.champ.client.utils.targeting.EntityPredicates;
import dev.dov.hack.champ.client.mixin.accessor.ClientPlayerInteractionManagerAccessor;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Hand;
import dev.dov.hack.champ.client.event.input.MouseMovementEvent;
import dev.dov.hack.champ.client.event.input.UseKeyEvent;
import dev.dov.hack.champ.client.modules.impl.combat.MaceFlightState;
import dev.dov.hack.champ.client.modules.impl.combat.MaceImpactPrediction;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.handlers.rotation.AimTransition;
import dev.dov.hack.champ.client.handlers.DeferredActionQueue;
import dev.dov.hack.champ.client.handlers.rotation.RotationPriority;
import dev.dov.hack.champ.client.handlers.rotation.RotationSettings;
import dev.dov.hack.champ.client.handlers.rotation.RotationVisibility;
import dev.dov.hack.champ.client.handlers.ServerFallDistanceTracker;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderState;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ChoiceSetting;
import dev.dov.hack.champ.client.settings.FloatRangeSetting;
import dev.dov.hack.champ.client.settings.FloatSetting;
import dev.dov.hack.champ.client.utils.CooldownTimer;
import dev.dov.hack.champ.client.utils.interaction.ActionReadiness;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.simulation.FallSample;
import dev.dov.hack.champ.client.utils.simulation.MovementSimulation;
import dev.dov.hack.champ.client.utils.simulation.TickWindow;
import dev.dov.hack.champ.client.utils.strings.Concat;
import dev.dov.hack.champ.client.utils.targeting.AimPointMode;
import dev.dov.hack.champ.client.utils.targeting.AimPointSettings;
import dev.dov.hack.champ.client.utils.targeting.EntityRaycasts;
import dev.dov.hack.champ.client.utils.targeting.TargetSelection;
import dev.dov.hack.champ.client.settings.ItemListSetting;
import dev.dov.hack.champ.client.settings.HotbarSlotsSetting;
import dev.dov.hack.champ.client.event.interaction.ItemUsageTickEvent;
import dev.dov.hack.champ.client.utils.interaction.EntityInteractions;
import java.util.List;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class AutoMace extends Module {
    private static final CharSequence BLATANT = CatalogText.literal("Blatant");
    private static final CharSequence LATE = CatalogText.literal("Late");
    private static final CharSequence CLOSEST = CatalogText.literal("Closest");
    private static final CharSequence NATURAL = CatalogText.literal("Natural");
    private static final CharSequence RANGE_SEPARATOR = CatalogText.literal("-");
    private static final int EQUIPMENT_USE_TICK = 2;
    private static final int EQUIPMENT_FINISH_TICK = 4;
    private static final int MINIMUM_PREDICTED_HIT_TICK = 3;
    private static final int AIM_PREDICTION_TICKS = 6;
    private static final int GLIDE_END_TIMEOUT_TICKS = 8;
    private static final double MINIMUM_SMASH_DISTANCE = 1.5;

    private static FloatSetting fallDistance;
    private static FloatRangeSetting cps;
    private static BooleanSetting workWithMaceSwap;
    private static BooleanSetting autoAim;
    private static ChoiceSetting aimMath;
    private static ChoiceSetting aimVector;
    private static ChoiceSetting targetPriority;
    private static BooleanSetting random;
    private static BooleanSetting silentRotations;
    private static BooleanSetting throughWalls;
    private static FloatSetting horizontalSpeed;
    private static FloatSetting verticalSpeed;
    private static FloatSetting range;
    private static FloatSetting yawFOV;
    private static FloatSetting pitchFOV;
    private static FloatSetting multipoint;
    private static BooleanSetting automaticallyUnequipElytra;
    private static ChoiceSetting unequipTiming;
    private static FloatSetting lateWindow;
    private static BooleanSetting reEquipElytra;

    private final MacePriority priority = new MacePriority(true);
    private final ItemListSetting allowedItems = new ItemListSetting("Item Whitelist");
    private final HotbarSlotsSetting allowedSlots = new HotbarSlotsSetting("Hotbar Whitelist");
    private final BooleanSetting spearTap = new BooleanSetting("Spear D-tap", true);
    private final FloatSetting minimumDamage = new FloatSetting("Minimum Damage", 10f, 0f, 35f, 1f);
    private final FloatRangeSetting stunDelay = new FloatRangeSetting("Stun Switch Delay", 1f, 1f, 1f, 20f, 1f, " Ticks");
    private final FloatRangeSetting returnDelay = new FloatRangeSetting("Delay", 0f, 0f, 0f, 20f, 1f, " Ticks");
    private final ChoiceSetting returnTo = new ChoiceSetting("Return To", "Original", "Original", "Slot", "Item");
    private final HotbarSlotsSetting returnSlots = new HotbarSlotsSetting("Return Slots");
    private final ItemListSetting returnItems = new ItemListSetting("Return Items");
    private boolean spearStrike;
    private final BooleanSetting silentSwap = new BooleanSetting("Silent Swap", false);
    private final BooleanSetting swapBack = new BooleanSetting("Swap Back", true);
    private final IntSetting swapDelay = new IntSetting("Swap Delay", 0, 0, 500, "ms");
    private final IntSetting backDelay = new IntSetting("Swap Back Delay", 0, 0, 500, "ms");
    private final BooleanSetting stunSlam = new BooleanSetting("Stun Slam", false);
    private final ChoiceSetting stunMode = new ChoiceSetting("Stun Mode", "Hold Key", "Hold Key", "Roll Chance");
    private final KeybindSetting stunKey = new KeybindSetting("Stun Key", InputKey.NONE);
    private final IntSetting chance = new IntSetting("Stun Chance", 50, 0, 100, "%");
    private enum Strike { AXE, MACE, RETURN }
    private Strike strike;
    private LivingEntity strikeTarget;
    private int startSlot, shownSlot, maceSlot, axeSlot;
    private long readyAt;
    private boolean hidden, restore;
    private int breachReturnTicks;

    private CooldownTimer attackTimer;
    private long attackDelayMillis;
    private boolean disablePending;
    private int originalSlot;
    private int equipmentSlot;
    private int equipmentStageTicks;
    private boolean reEquippingElytra;
    private boolean equipmentUseIssued;
    private boolean chestplateSwapObserved;
    private ActionReadiness actionReadiness;
    private ClientPlayerEntity trackedPlayer;
    private MaceFlightState flightState;
    private int glideEndWaitTicks;

    public AutoMace() {
        super(new ModuleInfo(CatalogText.literal("Auto Mace"), CatalogText.literal("Automatically attacks while holding a mace"), ModuleCategory.COMBAT));
    }

    @Override
    public void postInitialize() {
        attackTimer = new CooldownTimer();
        attackDelayMillis = 0L;
        disablePending = false;
        originalSlot = -1;
        equipmentSlot = -1;
        actionReadiness = new ActionReadiness();
        flightState = MaceFlightState.IDLE;
        configureSettings();
    }

    private void configureSettings() {
        workWithMaceSwap.description("Select a mace from your hotbar for a smash.");
        settings.addAll(List.of(silentSwap, swapDelay, swapBack, backDelay));
        settings.addAll(List.of(priority.setting, allowedItems, allowedSlots, spearTap, minimumDamage,
                returnDelay, returnTo, returnSlots, returnItems));
        settings.addAll(List.of(stunSlam, stunMode, stunKey, chance, stunDelay));
        priority.setting.tooltip("Mace Priority");
        allowedItems.tooltip("Conditions");
        allowedSlots.tooltip("Conditions");
        spearTap.tooltip("Spear D-tap");
        minimumDamage.tooltip("Spear D-tap");
        minimumDamage.setVisibilityPredicate(v -> spearTap.getValue());
        stunDelay.tooltip("Stun Slam");
        stunDelay.setVisibilityPredicate(v -> stunSlam.getValue());
        returnDelay.tooltip("Return");
        returnDelay.description("Extra delay in ticks before returning after a successful smash.");
        returnDelay.setVisibilityPredicate(v -> swapBack.getValue());
        returnTo.tooltip("Return");
        returnTo.setVisibilityPredicate(v -> swapBack.getValue());
        returnSlots.tooltip("Return");
        returnItems.tooltip("Return");
        returnSlots.setVisibilityPredicate(v -> swapBack.getValue() && returnTo.isSelected("Slot"));
        returnItems.setVisibilityPredicate(v -> swapBack.getValue() && returnTo.isSelected("Item"));
        backDelay.setVisibilityPredicate(v -> swapBack.getValue());
        stunMode.setVisibilityPredicate(v -> stunSlam.getValue());
        stunKey.setVisibilityPredicate(v -> stunSlam.getValue() && stunMode.isSelected("Hold Key"));
        chance.setVisibilityPredicate(v -> stunSlam.getValue() && stunMode.isSelected("Roll Chance"));
        aimMath.setVisibilityPredicate(ignored -> autoAim.getValue());
        aimVector.setVisibilityPredicate(ignored -> autoAim.getValue());
        targetPriority.setVisibilityPredicate(ignored -> autoAim.getValue());
        random.setVisibilityPredicate(ignored -> autoAim.getValue());
        silentRotations.setVisibilityPredicate(ignored -> autoAim.getValue());
        throughWalls.setVisibilityPredicate(ignored -> autoAim.getValue());
        horizontalSpeed.setVisibilityPredicate(ignored -> autoAim.getValue() && !aimMath.isSelected(BLATANT));
        verticalSpeed.setVisibilityPredicate(ignored -> autoAim.getValue() && !aimMath.isSelected(BLATANT));
        range.setVisibilityPredicate(ignored -> autoAim.getValue() || automaticallyUnequipElytra.getValue());
        yawFOV.setVisibilityPredicate(ignored -> autoAim.getValue());
        pitchFOV.setVisibilityPredicate(ignored -> autoAim.getValue());
        multipoint.setVisibilityPredicate(ignored -> autoAim.getValue());
        cps.tooltip("Timing");
        stunSlam.tooltip("Stun Slam");
        stunMode.tooltip("Stun Slam");
        stunKey.tooltip("Stun Slam");
        chance.tooltip("Stun Slam");
        horizontalSpeed.tooltip("Timing");
        verticalSpeed.tooltip("Timing");
        automaticallyUnequipElytra.description(CatalogText.literal("Equips a chestplate when the predicted fall can reach a mace target."));
        unequipTiming.description(CatalogText.literal("Normal starts at the first predicted opportunity. Late keeps gliding until a hit is inside the Late Window."));
        unequipTiming.setVisibilityPredicate(ignored -> automaticallyUnequipElytra.getValue());
        lateWindow.description(CatalogText.literal("Maximum ticks from starting the armor swap to the predicted hit. Lower swaps later; higher gives more preparation time. Includes the stun follow-up when needed."));
        lateWindow.setVisibilityPredicate(ignored -> automaticallyUnequipElytra.getValue() && unequipTiming.isSelected(LATE));
        reEquipElytra.description(CatalogText.literal("Puts the elytra back on after a smash bounce or when the dive ends on the ground, in liquid, or on a climbable block."));
        reEquipElytra.setVisibilityPredicate(ignored -> automaticallyUnequipElytra.getValue());
        automaticallyUnequipElytra.tooltip("Elytra");
        unequipTiming.tooltip("Elytra");
        lateWindow.tooltip("Elytra");
        reEquipElytra.tooltip("Elytra");
    }

    @Override
    public CharSequence getSuffix() {
        return Concat.sequences(new CharSequence[] {
                Concat.formattedFloat(cps.getLower(), 1), RANGE_SEPARATOR, Concat.formattedFloat(cps.getUpper(), 1)});
    }

    @Override
    public void onEnable() {
        disablePending = false;
        resetFlightState(true);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        if (client == null) {
            throw new NullPointerException("object reference is null");
        }
        if (client.player != null) {
            finishStrike(true);
            restoreEquipmentSlot();
        }
        resetFlightState(true);
        if (silentRotations.getValue() && rotations().isOwnedBy(this)) {
            disablePending = true;
            return;
        }
        disablePending = false;
        rotations().cancel(this);
        super.onDisable();
    }

    @Subscribe
    private void onMouseMovement(MouseMovementEvent.Post event) {
        if (disablePending) {
            finishDeferredDisable();
            return;
        }
        if (!autoAim.getValue()) {
            if (rotations().isOwnedBy(this)) {
                releaseOrCancelRotation();
            }
            return;
        }
        if (isOutsideWorld() || MinecraftRenderState.getScreen() != null) {
            rotations().beginReturn(this);
            return;
        }
        if (client.player.isGliding() || client.player.isOnGround()
                || !(client.player.getVelocity().y < 0.0) || hasEquipmentSwap()) {
            releaseOrCancelRotation();
            return;
        }
        if (!canUseMace()) {
            if (silentRotations.getValue() && rotations().isOwnedBy(this)
                    && (MaceSwap.hasPendingSwap() || SpearReach.hasPendingSwap())) {
                return;
            }
            releaseOrCancelRotation();
            return;
        }
        boolean ready = isSmashReady();
        MaceImpactPrediction prediction = ready ? null : predictImpact(AIM_PREDICTION_TICKS);
        if (!ready && prediction == null) {
            releaseOrCancelRotation();
            return;
        }
        LivingEntity target = prediction == null ? null : TargetSelection.resolveTarget(prediction.target());
        if (target == null) {
            target = selectAimTarget();
        }
        if (target == null) {
            releaseOrCancelRotation();
            return;
        }
        boolean accepted;
        if (prediction != null && prediction.target() == target) {
            accepted = rotations().aim(this, RotationPriority.HIGH, MovementSimulation.predictedAimPoint(target, prediction.impactTick()), rotationSettings());
        } else {
            accepted = rotations().aim(this, RotationPriority.HIGH, target, aimPointSettings(), rotationSettings());
        }
        if (!accepted) {
            releaseOrCancelRotation();
        }
    }

    @Subscribe(priority = EventPriority.HIGH)
    private void onHandleInput(HandleInputEvent.Pre event) {
        if (trackedPlayer != client.player) {
            resetFlightState(true);
            spearStrike = false;
            strike = null;
            strikeTarget = null;
            trackedPlayer = client.player;
        }
        if (disablePending || isOutsideWorld() || MinecraftRenderState.getScreen() != null) {
            return;
        }
        if (!client.player.isAlive()) {
            resetFlightState(true);
            return;
        }
        if (strike == null) updateDive();
    }

    @Subscribe
    private void onAttackKey(AttackKeyEvent event) {
        if (disablePending || isOutsideWorld() || client.interactionManager == null) return;
        int selected = client.player.getInventory().getSelectedSlot();
        long now = System.nanoTime() / 1_000_000L;
        if (strike != null && (client.player != trackedPlayer || selected != shownSlot
                || !client.player.isAlive() || MinecraftRenderState.getScreen() != null)) {
            finishStrike(true);
            return;
        }
        if (strike == Strike.RETURN) {
            if (now >= readyAt) finishStrike(true);
            return;
        }
        LivingEntity target = attackTarget();
        if (target == null || !client.player.isAlive() || client.player.isUsingItem() || (!spearStrike && !isSmashReady()) || MinecraftRenderState.getScreen() != null
                || hasEquipmentSwap() || DeferredActionQueue.hasPendingActions()
                || (strike != null && strikeTarget != target)) {
            finishStrike(true);
            return;
        }
        if (strike == null) {
            if (!attackTimer.hasElapsedMillis((double) attackDelayMillis)) return;
            maceSlot = selectMace(true);
            if (maceSlot < 0) return;
            strikeTarget = target;
            startSlot = shownSlot = selected;
            hidden = (silentSwap.getValue() && !SilentAim.forceVisible());
            axeSlot = InventoryItems.findStackInHotbar(InventoryItems::isAxe);
            boolean stun = axeSlot >= 0 && stunSlam.getValue() && blocking(target)
                    && (stunMode.isSelected("Hold Key") ? stunKey.getKey().isPressed()
                    : ThreadLocalRandom.current().nextInt(100) < chance.getValue());
            strike = stun ? Strike.AXE : Strike.MACE;
            readyAt = now + (selected == (stun ? axeSlot : maceSlot) ? 0 : swapDelay.getValue())
                    + (stun ? Math.round(ShieldBreaker.reactionDelay.sampleGaussian()) + Math.round(ShieldBreaker.attackDelay.sampleGaussian()) : 0);
        }
        if (now < readyAt) return;
        if (strike == Strike.AXE && (!blocking(target)
                || (stunMode.isSelected("Hold Key") && !stunKey.getKey().isPressed()))) strike = Strike.MACE;
        boolean axe = strike == Strike.AXE;
        int slot = axe ? axeSlot : maceSlot;
        ItemStack stack = client.player.getInventory().getStack(slot);
        if (axe ? !InventoryItems.isAxe(stack) : !stack.isOf(Items.MACE)) {
            finishStrike(true);
            return;
        }
        InventoryItems.selectHotbarSlot(slot);
        event.setClickCount(0);
        client.interactionManager.attackEntity(client.player, target);
        client.player.swingHand(Hand.MAIN_HAND);
        if (hidden) InventoryItems.selectHotbarSlot(startSlot);
        shownSlot = hidden ? startSlot : slot;
        if (axe) {
            strike = Strike.MACE;
            readyAt = now + Math.max(swapDelay.getValue(), 50L * Math.max(1, Math.round(stunDelay.sampleGaussian())));
        } else {
            resetAttackTimer();
            strike = Strike.RETURN;
            readyAt = now + (breachReturnTicks >= 0 ? 50L * breachReturnTicks
                    : backDelay.getValue() + 50L * Math.round(returnDelay.sampleGaussian()));
            if (restore && silentSwap.getValue() && SilentAim.forceVisible()) readyAt = Math.max(readyAt, now + 50L);
            if (!restore || now >= readyAt) finishStrike(restore);
        }
    }

    private static boolean blocking(LivingEntity target) {
        return target instanceof PlayerEntity player && EntityPredicates.isBlocking(player)
                && !EntityPredicates.isOutsideBlockingArc(player);
    }

    private void finishStrike(boolean returnSlot) {
        if (strike == null) return;
        if (client.player == trackedPlayer && client.player != null && client.interactionManager != null) {
            if (client.player.getInventory().getSelectedSlot() == shownSlot) {
                InventoryItems.selectHotbarSlot(returnSlot ? (strike == Strike.RETURN && breachReturnTicks < 0 ? configuredReturnSlot() : startSlot) : maceSlot);
            }
            ((ClientPlayerInteractionManagerAccessor) client.interactionManager).invokeSyncSelectedSlot();
        }
        spearStrike = false;
        strike = null;
        strikeTarget = null;
    }

    @Subscribe
    private void onUseKey(UseKeyEvent event) {
        if (!hasEquipmentSwap() || isOutsideWorld() || equipmentStageTicks != EQUIPMENT_USE_TICK
                || equipmentUseIssued || client.player.getInventory().getSelectedSlot() != equipmentSlot) {
            return;
        }
        boolean matches = reEquippingElytra ? InventoryItems.mainHandStack().isOf(Items.ELYTRA)
                : InventoryItems.holdsChestplateInMainHand();
        if (!matches) {
            return;
        }
        if (!event.hasClicks()) {
            event.addClick();
        }
        equipmentUseIssued = true;
    }

    private void updateDive() {
        if (!automaticallyUnequipElytra.getValue()) {
            restoreEquipmentSlot();
            resetFlightState(true);
            return;
        }
        updateReequipReadiness();
        if (hasEquipmentSwap(false)) {
            updateUnequip();
            return;
        }
        if (hasEquipmentSwap(true)) {
            updateReequip();
            return;
        }
        if (!client.player.isGliding()) {
            tryReequip();
            resetFlightState(false);
            return;
        }
        if (flightState == MaceFlightState.WAITING_FOR_GLIDE_END) {
            if (++glideEndWaitTicks > GLIDE_END_TIMEOUT_TICKS) {
                flightState = MaceFlightState.ABORTED_THIS_FLIGHT;
            }
            return;
        }
        if (flightState == MaceFlightState.ABORTED_THIS_FLIGHT) {
            return;
        }
        if (DeferredActionQueue.hasPendingActions() || client.player.isUsingItem()
                || client.player.isTouchingWater() || client.player.isInLava()) {
            return;
        }
        if (InventoryItems.findMaceWithEnchantmentInHotbar(null, true) == -1) {
            return;
        }
        int chestplate = InventoryItems.findChestplateInHotbar();
        if (chestplate == -1 || !shouldStartUnequip()) {
            return;
        }
        startEquipmentSwap(chestplate, false);
        if (!hasEquipmentSwap()) {
            flightState = MaceFlightState.ABORTED_THIS_FLIGHT;
        }
    }

    private void updateUnequip() {
        if (client.player.getInventory().getSelectedSlot() != equipmentSlot) {
            boolean observed = observeChestplateSwap();
            clearEquipmentSwapState();
            finishUnequip(observed);
            return;
        }
        observeChestplateSwap();
        if (!client.player.isGliding() && !chestplateSwapObserved && equipmentStageTicks < EQUIPMENT_USE_TICK) {
            restoreEquipmentSlot();
            resetFlightState(false);
            return;
        }
        if (++equipmentStageTicks < EQUIPMENT_FINISH_TICK) {
            return;
        }
        boolean observed = chestplateSwapObserved;
        restoreEquipmentSlot();
        finishUnequip(observed);
    }

    private boolean observeChestplateSwap() {
        if (chestplateSwapObserved || equipmentSlot < 0) {
            return chestplateSwapObserved;
        }
        chestplateSwapObserved = !InventoryItems.wearsElytra()
                && client.player.getInventory().getStack(equipmentSlot).isOf(Items.ELYTRA);
        if (chestplateSwapObserved && reEquipElytra.getValue()) {
            actionReadiness.beginWaiting();
            updateReequipReadiness();
        }
        return chestplateSwapObserved;
    }

    private void finishUnequip(boolean observed) {
        flightState = observed ? MaceFlightState.WAITING_FOR_GLIDE_END : MaceFlightState.ABORTED_THIS_FLIGHT;
        glideEndWaitTicks = 0;
        if (!observed) {
            actionReadiness.reset();
        }
        if (!client.player.isGliding()) {
            resetFlightState(false);
        }
    }

    private void updateReequip() {
        if (client.player.getInventory().getSelectedSlot() != equipmentSlot) {
            clearEquipmentSwapState();
            actionReadiness.reset();
            return;
        }
        if (++equipmentStageTicks < EQUIPMENT_FINISH_TICK) {
            return;
        }
        restoreEquipmentSlot();
        actionReadiness.reset();
    }

    private void updateReequipReadiness() {
        if (!reEquipElytra.getValue() || InventoryItems.wearsElytra()) {
            actionReadiness.reset();
            return;
        }
        if (client.player.isGliding()) {
            return;
        }
        boolean supported = client.player.isOnGround() || client.player.isTouchingWater()
                || client.player.isInLava() || client.player.isClimbing();
        actionReadiness.update(client.player.getY() - client.player.lastY, supported);
    }

    private void tryReequip() {
        if (!actionReadiness.isReady() || DeferredActionQueue.hasPendingActions() || client.player.isUsingItem()) {
            return;
        }
        int elytra = InventoryItems.findStackInHotbar(stack -> stack.isOf(Items.ELYTRA));
        if (elytra == -1) {
            actionReadiness.reset();
            return;
        }
        startEquipmentSwap(elytra, true);
    }

    private void startEquipmentSwap(int slot, boolean reEquip) {
        if (hasEquipmentSwap() || DeferredActionQueue.hasPendingActions()) {
            return;
        }
        int currentSlot = client.player.getInventory().getSelectedSlot();
        if (currentSlot != slot && !DeferredActionQueue.select(this, slot, -1, false)) {
            return;
        }
        originalSlot = currentSlot;
        equipmentSlot = slot;
        equipmentStageTicks = 0;
        reEquippingElytra = reEquip;
        equipmentUseIssued = false;
        chestplateSwapObserved = false;
    }

    private boolean shouldStartUnequip() {
        if (unequipTiming.isSelected(LATE)) {
            return shouldStartLateUnequip();
        }
        List<FallSample> immediate = MovementSimulation.fallSamples(0);
        List<FallSample> delayed = MovementSimulation.fallSamples(1);
        if (immediate.size() <= 1 || delayed.size() <= 1) {
            return false;
        }
        Box bounds = MovementSimulation.sampleBounds(immediate).union(MovementSimulation.sampleBounds(delayed));
        double minimumFall = Math.max(MINIMUM_SMASH_DISTANCE, fallDistance.getValue());
        double targetRange = range.getValue();
        for (LivingEntity target : predictionTargets(bounds)) {
            if (!MovementSimulation.isHorizontallyReachable(immediate, target, targetRange)
                    && !MovementSimulation.isHorizontallyReachable(delayed, target, targetRange)) {
                continue;
            }
            if (MovementSimulation.firstImpactTick(immediate, target, minimumFall) >= MINIMUM_PREDICTED_HIT_TICK
                    && MovementSimulation.firstImpactTick(delayed, target, minimumFall) >= MINIMUM_PREDICTED_HIT_TICK) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldStartLateUnequip() {
        List<FallSample> first = MovementSimulation.fallSamples(2);
        List<FallSample> second = MovementSimulation.fallSamples(3);
        if (first.size() <= 1 || second.size() <= 1) {
            return false;
        }
        Box bounds = MovementSimulation.sampleBounds(first).union(MovementSimulation.sampleBounds(second));
        double minimumFall = Math.max(MINIMUM_SMASH_DISTANCE, fallDistance.getValue());
        int lastTick = Math.round(lateWindow.getValue());
        for (LivingEntity target : predictionTargets(bounds)) {
            int followupTicks = stunSlam.getValue() && blocking(target) ? Math.round(stunDelay.getUpper()) : 0;
            TickWindow window = new TickWindow(EQUIPMENT_FINISH_TICK, lastTick, followupTicks);
            if (MovementSimulation.canHitWithinWindow(first, target, minimumFall, range.getValue(), window)
                    && MovementSimulation.canHitWithinWindow(second, target, minimumFall, range.getValue(), window)) {
                return true;
            }
        }
        return false;
    }

    private MaceImpactPrediction predictImpact(int latestTick) {
        List<FallSample> samples = MovementSimulation.fallSamples(0);
        if (samples.size() <= 1) {
            return null;
        }
        double minimumFall = fallDistance.getValue();
        MaceImpactPrediction best = null;
        for (LivingEntity target : predictionTargets(MovementSimulation.sampleBounds(samples))) {
            int tick = MovementSimulation.firstImpactTick(samples, target, minimumFall);
            if (tick < 0 || tick > latestTick) {
                continue;
            }
            if (best == null || tick < best.impactTick()) {
                best = new MaceImpactPrediction(target, tick);
            }
        }
        return best;
    }

    private List<LivingEntity> predictionTargets(Box bounds) {
        return client.world.getEntitiesByClass(LivingEntity.class, bounds.expand(MovementSimulation.attackRange() + 1.0), this::isPredictionTarget);
    }

    private boolean isPredictionTarget(LivingEntity entity) {
        return entity != client.player && entity.isAlive() && !entity.isRemoved() && !entity.isInvulnerable()
                && TargetSelection.isValidTarget(entity) && entity.getY() <= client.player.getY() + 1.0;
    }

    private boolean hasEquipmentSwap() {
        return equipmentSlot >= 0;
    }

    private boolean hasEquipmentSwap(boolean reEquip) {
        return hasEquipmentSwap() && reEquippingElytra == reEquip;
    }

    private void restoreEquipmentSlot() {
        if (!hasEquipmentSwap()) {
            return;
        }
        if (originalSlot >= 0 && client.player.getInventory().getSelectedSlot() == equipmentSlot) {
            InventoryItems.selectHotbarSlot(originalSlot);
        }
        clearEquipmentSwapState();
    }

    private void clearEquipmentSwapState() {
        DeferredActionQueue.finish(this, false);
        originalSlot = -1;
        equipmentSlot = -1;
        equipmentStageTicks = 0;
        reEquippingElytra = false;
        equipmentUseIssued = false;
        chestplateSwapObserved = false;
    }

    private void resetFlightState(boolean clearEquipmentState) {
        flightState = MaceFlightState.IDLE;
        glideEndWaitTicks = 0;
        chestplateSwapObserved = false;
        if (!clearEquipmentState) {
            return;
        }
        actionReadiness.reset();
        clearEquipmentSwapState();
    }

    private LivingEntity selectAimTarget() {
        double targetRange = range.getValue();
        double rangeSquared = targetRange * targetRange;
        Vec3d eye = client.player.getCameraPosVec(1.0F);
        List<LivingEntity> candidates = client.world.getEntitiesByClass(LivingEntity.class, client.player.getBoundingBox().expand(targetRange), entity -> isAimCandidate(eye, rangeSquared, entity));
        LivingEntity target = TargetSelection.resolveTarget(
                EntityRaycasts.selectTarget(client.player, candidates, eye, targetPriority));
        if (target == null || eye.squaredDistanceTo(target.getEntityPos()) > rangeSquared) {
            return null;
        }
        return isWithinFov(target) ? target : null;
    }

    private AimPointSettings aimPointSettings() {
        return new AimPointSettings(aimVector.isSelected(CLOSEST) ? AimPointMode.CLOSEST : AimPointMode.STRAIGHT, multipoint.getValue(), random.getValue(), throughWalls.getValue());
    }

    private RotationSettings rotationSettings() {
        return new RotationSettings(silentRotations.getValue() ? RotationVisibility.SILENT : RotationVisibility.VISIBLE, aimTransition(), horizontalSpeed.getValue() * 20.0F, verticalSpeed.getValue() * 20.0F);
    }

    private LivingEntity attackTarget() {
        LivingEntity target = crosshairLivingTarget();
        if (target == null || !TargetSelection.isValidTarget(target)) {
            return null;
        }
        LivingEntity locked = TargetSelection.resolveTarget(target);
        if (locked == null || locked != target || target.isInvulnerable() || target.isDead() || !target.isAlive()) {
            return null;
        }
        return target;
    }

    private void resetAttackTimer() {
        float sampledCps = cps.sampleGaussian();
        attackDelayMillis = sampledCps <= 0.0F ? 0L : (long) (1000.0F / sampledCps);
        attackTimer.reset();
    }

    private boolean isSmashReady() {
        return !client.player.isGliding() && ServerFallDistanceTracker.fallDistance(client.player) > fallDistance.getValue();
    }

    private LivingEntity crosshairLivingTarget() {
        if (client.crosshairTarget == null || client.crosshairTarget.getType() != HitResult.Type.ENTITY) {
            return null;
        }
        if (!(((EntityHitResult) client.crosshairTarget).getEntity() instanceof LivingEntity target)) {
            return null;
        }
        return Teams.protects(target) || !target.isAlive() || target.isRemoved() ? null : target;
    }

    private int selectMace(boolean commit) {
        if (commit) {
            breachReturnTicks = -1;
            restore = swapBack.getValue();
        }
        BreachSwap breach = BreachSwap.active();
        if (breach != null && breach.usesAutoMace()) {
            int best = breach.eligibleMace();
            if (best >= 0 && (!commit || breach.passesRoll())) {
                if (commit) {
                    breachReturnTicks = breach.swapBackTicks();
                    restore = breach.shouldSwapBack();
                }
                return best;
            }
        }
        if (!workWithMaceSwap.getValue()) {
            return InventoryItems.mainHandStack().isOf(Items.MACE) ? client.player.getInventory().getSelectedSlot() : -1;
        }
        if (!allowedItems.acceptsHeldItem() || !allowedSlots.permitsCurrentSlot()) return -1;
        return priority.findSlot();
    }

    private boolean canUseMace() { return selectMace(false) >= 0; }

    @Subscribe
    private void onSpearUse(ItemUsageTickEvent event) {
        if (disablePending || isOutsideWorld() || event.getUser() != client.player || strike != null
                || !workWithMaceSwap.getValue() || !spearTap.getValue() || !InventoryItems.isSpear(event.getStack().getItem())
                || hasEquipmentSwap() || DeferredActionQueue.hasPendingActions() || MinecraftRenderState.getScreen() != null) return;
        LivingEntity target = attackTarget();
        if (target == null || !attackTimer.hasElapsedMillis((double) attackDelayMillis)) return;
        for (var hit : event.getAttackEvaluations()) {
            if (hit.target() != target || !hit.isAvailable() || !hit.damage() || hit.damageAmount() < minimumDamage.getValue()) continue;
            maceSlot = selectMace(true);
            if (maceSlot < 0) return;
            EntityInteractions.stopUsingItem();
            startSlot = shownSlot = client.player.getInventory().getSelectedSlot();
            hidden = (silentSwap.getValue() && !SilentAim.forceVisible());
            strikeTarget = target;
            spearStrike = true;
            strike = Strike.MACE;
            readyAt = System.nanoTime() / 1_000_000L + swapDelay.getValue();
            return;
        }
    }

    private int configuredReturnSlot() {
        int slot = returnTo.isSelected("Slot") ? returnSlots.chooseSelectedSlot()
                : returnTo.isSelected("Item") ? InventoryItems.findStackInHotbar(stack -> returnItems.isEntrySelected(stack.getItem())) : startSlot;
        return slot >= 0 ? slot : startSlot;
    }

    private void releaseOrCancelRotation() {
        if (silentRotations.getValue()) {
            rotations().beginReturn(this);
        } else {
            rotations().cancel(this);
        }
    }

    private void finishDeferredDisable() {
        if (rotations().beginReturn(this)) {
            return;
        }
        disablePending = false;
        super.onDisable();
    }

    private AimTransition aimTransition() {
        if (aimMath.isSelected(NATURAL)) {
            return AimTransition.NATURAL;
        }
        return aimMath.isSelected(BLATANT) ? AimTransition.SNAP : AimTransition.EASED;
    }

    private boolean isWithinFov(LivingEntity entity) {
        return EntityRaycasts.isWithinFov(client.player, entity, yawFOV.getValue(), pitchFOV.getValue());
    }

    private boolean isAimCandidate(Vec3d eye, double rangeSquared, LivingEntity entity) {
        return entity != client.player && !entity.isDead() && entity.isAlive() && TargetSelection.isValidTarget(entity)
                && eye.squaredDistanceTo(entity.getEntityPos()) <= rangeSquared && isWithinFov(entity);
    }

    
    public static void appendBootstrapSettings(AutoMace Module) {
        CatalogSettings.append(Module, fallDistance);
        CatalogSettings.append(Module, cps);
        CatalogSettings.append(Module, workWithMaceSwap);
        CatalogSettings.append(Module, autoAim);
        CatalogSettings.append(Module, aimMath);
        CatalogSettings.append(Module, aimVector);
        CatalogSettings.append(Module, targetPriority);
        CatalogSettings.append(Module, random);
        CatalogSettings.append(Module, silentRotations);
        CatalogSettings.append(Module, throughWalls);
        CatalogSettings.append(Module, horizontalSpeed);
        CatalogSettings.append(Module, verticalSpeed);
        CatalogSettings.append(Module, range);
        CatalogSettings.append(Module, yawFOV);
        CatalogSettings.append(Module, pitchFOV);
        CatalogSettings.append(Module, multipoint);
        CatalogSettings.append(Module, automaticallyUnequipElytra);
        CatalogSettings.append(Module, unequipTiming);
        CatalogSettings.append(Module, lateWindow);
        CatalogSettings.append(Module, reEquipElytra);
    }

    
    public static void assignBootstrapSettings(AutoMace Module, FloatRangeSetting preparedCps, BooleanSetting preparedWorkWithMaceSwap, FloatSetting preparedMultipoint, FloatSetting preparedPitchFOV, ChoiceSetting preparedTargetPriority, FloatSetting preparedRange, BooleanSetting preparedReEquipElytra, BooleanSetting preparedSilentRotations, FloatSetting preparedFallDistance, BooleanSetting preparedAutomaticallyUnequipElytra, BooleanSetting preparedAutoAim, BooleanSetting preparedRandom, FloatSetting preparedVerticalSpeed, BooleanSetting preparedThroughWalls, FloatSetting preparedYawFOV, ChoiceSetting preparedUnequipTiming, FloatSetting preparedHorizontalSpeed, FloatSetting preparedLateWindow, ChoiceSetting preparedAimMath, ChoiceSetting preparedAimVector) {
        cps = preparedCps;
        workWithMaceSwap = preparedWorkWithMaceSwap;
        multipoint = preparedMultipoint;
        pitchFOV = preparedPitchFOV;
        targetPriority = preparedTargetPriority;
        range = preparedRange;
        reEquipElytra = preparedReEquipElytra;
        silentRotations = preparedSilentRotations;
        fallDistance = preparedFallDistance;
        automaticallyUnequipElytra = preparedAutomaticallyUnequipElytra;
        autoAim = preparedAutoAim;
        random = preparedRandom;
        verticalSpeed = preparedVerticalSpeed;
        throughWalls = preparedThroughWalls;
        yawFOV = preparedYawFOV;
        unequipTiming = preparedUnequipTiming;
        horizontalSpeed = preparedHorizontalSpeed;
        lateWindow = preparedLateWindow;
        aimMath = preparedAimMath;
        aimVector = preparedAimVector;
    }
}
