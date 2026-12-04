package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.event.EventPriority;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.input.AttackKeyEvent;
import dev.dov.hack.champ.client.handlers.DeferredActionQueue;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.targeting.EntityPredicates;
import dev.dov.hack.champ.client.utils.targeting.TargetSelection;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;

public final class BreachSwap extends Module {
    private final ChoiceSetting filter = new ChoiceSetting("Item Filter", "Whitelist", "Whitelist", "Blacklist");
    private final ItemListSetting items = new ItemListSetting("Items");
    private final FloatSetting maximumFall = new FloatSetting("Maximum Fall Distance", 3f, 0f, 25f, .1f, " blocks");
    private final IntSetting chance = new IntSetting("Roll Chance", 100, 0, 100, "%");
    private final IntSetting restoreDelay = new IntSetting("Swap Back Delay", 1, 0, 20, " ticks");
    private final BooleanSetting stun = new BooleanSetting("Stun Slam", false);
    private final IntSetting stunDelay = new IntSetting("Stun Switch Delay", 1, 1, 20, " ticks");
    private LivingEntity followUp;
    private int dueTick, axeSlot;

    public BreachSwap() {
        super(new ModuleInfo("Breach Swap", "Use the highest Breach mace in your hotbar for a hit.", ModuleCategory.COMBAT));
    }

    @Override public void postInitialize() {
        items.tooltip("Conditions");
        filter.tooltip("Conditions");
        stun.tooltip("Stun Slam");
        stunDelay.tooltip("Stun Slam");
        stunDelay.setVisibilityPredicate(ignored -> stun.getValue());
    }

    private int bestMace() {
        int best = -1, level = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = client.player.getInventory().getStack(slot);
            if (!stack.isOf(Items.MACE)) continue;
            int candidate = InventoryItems.getEnchantmentLevel(stack, Enchantments.BREACH);
            if (candidate > level) { level = candidate; best = slot; }
        }
        return best;
    }

    @Subscribe(priority = EventPriority.HIGH)
    private void attack(AttackKeyEvent event) {
        if (isOutsideWorld() || client.currentScreen != null || !client.player.isAlive()
                || client.player.fallDistance > maximumFall.getValue()
                || !(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target) || !TargetSelection.isValidTarget(target)) {
            cancelFollowUp();
            return;
        }
        if (followUp != null) {
            if (followUp != target || client.player.getInventory().getSelectedSlot() != axeSlot
                    || !InventoryItems.holdsAxe() || !stun.getValue()) { cancelFollowUp(); return; }
            if (client.player.age < dueTick) return;
            int mace = bestMace();
            if (mace >= 0 && DeferredActionQueue.ensureSelected(this, mace, restoreDelay.getValue(), true)) {
                if (!event.hasClicks()) event.addClick();
                followUp = null;
            } else cancelFollowUp();
            return;
        }
        if (!event.hasClicks() || DeferredActionQueue.hasPendingActions()) return;
        if (items.getSelectedCount() > 0 && items.acceptsHeldItem() == filter.isSelected("Blacklist")) return;
        if (ThreadLocalRandom.current().nextInt(100) >= chance.getValue()) return;
        int mace = bestMace();
        if (mace < 0) return;
        if (stun.getValue() && target instanceof PlayerEntity player && EntityPredicates.isBlocking(player)
                && !EntityPredicates.isOutsideBlockingArc(player)) {
            axeSlot = InventoryItems.findStackInHotbar(InventoryItems::isAxe);
            if (axeSlot >= 0 && DeferredActionQueue.ensureSelected(this, axeSlot, -1, true)) {
                followUp = target;
                dueTick = client.player.age + stunDelay.getValue();
                return;
            }
        }
        DeferredActionQueue.ensureSelected(this, mace, restoreDelay.getValue(), true);
    }

    private void cancelFollowUp() {
        if (followUp == null) return;
        followUp = null;
        DeferredActionQueue.finish(this);
    }

    @Override public void onDisable() {
        followUp = null;
        DeferredActionQueue.finish(this);
        super.onDisable();
    }
}
