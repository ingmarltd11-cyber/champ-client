package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.modules.internals.SilentAim;

import static dev.dov.hack.champ.client.init.CatalogText.literal;

import dev.dov.hack.champ.client.init.CatalogSettings;
import dev.dov.hack.champ.client.event.EventPriority;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.AttackKeyEvent;
import dev.dov.hack.champ.client.event.input.HotbarKeyEvent;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.handlers.DeferredActionQueue;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.FloatRangeSetting;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.targeting.TargetSelection;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;

public class TotemHit extends Module {
    public static BooleanSetting silentSwap;
    public static FloatRangeSetting delay;
    boolean hotbarActionActive;
    private int knockbackSwordSlot;
    private boolean swordSwapPending;
    private long lastSwordSwapTick;
    private static final String TIMING_SECTION = "Timing";

    public TotemHit() {
        this(new ModuleInfo(literal("Totem Hit"), literal("Swaps to knockback sword when attacking with totem"), ModuleCategory.COMBAT));
    }

    public TotemHit(ModuleInfo info) {
        super(info);
    }

    @Override
    public void postInitialize() {
        hotbarActionActive = false;
        knockbackSwordSlot = -1;
        swordSwapPending = false;
        lastSwordSwapTick = -1L;
        delay.setVisibilityPredicate(ignored -> !(silentSwap.getValue() && !SilentAim.forceVisible()));
        delay.tooltip(TIMING_SECTION);
    }

    private int findKnockbackSword() {
        return InventoryItems.findItemWithEnchantmentInHotbar(
            stack -> InventoryItems.isLegacySword(stack.getItem()), Enchantments.KNOCKBACK, false);
    }

    @Override
    public void onDisable() {
        super.onDisable();
        hotbarActionActive = false;
        knockbackSwordSlot = -1;
        swordSwapPending = false;
        lastSwordSwapTick = -1L;
        DeferredActionQueue.finish(this, true);
    }

    @Subscribe
    private void onHotbarKey(HotbarKeyEvent event) {
        if (knockbackSwordSlot == -1 || event.slot != knockbackSwordSlot) return;
        if (client.player == null || (long) client.player.age - lastSwordSwapTick > 2L) {
            resetSwordSwap();
            return;
        }
        knockbackSwordSlot = -1;
        int delayTicks = (silentSwap.getValue() && !SilentAim.forceVisible()) ? 0 : (int) delay.sampleGaussian();
        if (silentSwap.getValue() && SilentAim.forceVisible()) delayTicks = Math.max(1, delayTicks);
        boolean restoreAll = !(silentSwap.getValue() && !SilentAim.forceVisible());
        if (!DeferredActionQueue.select(this, event.slot, delayTicks, restoreAll, () -> hotbarActionActive = false)) {
            resetSwordSwap();
            return;
        }
        event.addClick();
    }

    @Subscribe(priority = EventPriority.LOW)
    private void onAttackKey(AttackKeyEvent event) {
        if (isOutsideWorld() || client.isPaused()) return;
        if (swordSwapPending) {
            boolean recent = (long) client.player.age - lastSwordSwapTick <= 2L;
            resetSwordSwap();
            if (recent && InventoryItems.isLegacySword(client.player.getMainHandStack().getItem())) {
                if (!event.hasClicks()) event.addClick();
                hotbarActionActive = true;
            }
            return;
        }
        if (!event.hasClicks() || client.player.getMainHandStack().getItem() != Items.TOTEM_OF_UNDYING) return;
        if (!(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return;
        if (!TargetSelection.isValidTarget(target)) return;
        int slot = findKnockbackSword();
        if (slot == -1 || DeferredActionQueue.contains(this)) return;
        event.setClickCount(0);
        knockbackSwordSlot = slot;
        swordSwapPending = true;
        lastSwordSwapTick = client.player.age;
    }

    private void resetSwordSwap() {
        knockbackSwordSlot = -1;
        swordSwapPending = false;
        lastSwordSwapTick = -1L;
    }

    public static void appendBootstrapSettings(TotemHit Module) {
        CatalogSettings.append(Module, silentSwap);
        CatalogSettings.append(Module, delay);
    }

    public static void assignBootstrapSettings(TotemHit Module, FloatRangeSetting preparedDelay, BooleanSetting preparedSilentSwap) {
        delay = preparedDelay;
        silentSwap = preparedSilentSwap;
    }
}
