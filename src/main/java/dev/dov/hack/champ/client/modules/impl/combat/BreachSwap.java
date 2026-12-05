package dev.dov.hack.champ.client.modules.impl.combat;

import dev.dov.hack.champ.client.ChampClient;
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
    private final BooleanSetting triggerBot = new BooleanSetting("Compatible with Trigger Bot", false);
    private final BooleanSetting autoMace = new BooleanSetting("Compatible with Auto Mace", false);
    private final BooleanSetting swapBack = new BooleanSetting("Swap Back", true);
    private final IntSetting restoreDelay = new IntSetting("Swap Back Delay", 1, 0, 20, " ticks");
    private final BooleanSetting stun = new BooleanSetting("Stun Slam", false);
    private final IntSetting stunDelay = new IntSetting("Stun Switch Delay", 1, 1, 20, " ticks");
    private LivingEntity followUp;
    private int dueTick, axeSlot;

    public BreachSwap() {
        super(new ModuleInfo("Breach Swap", "Use the highest Breach mace in your hotbar for a hit.", ModuleCategory.COMBAT));
    }

    @Override public void postInitialize() {
        restoreDelay.setVisibilityPredicate(ignored -> swapBack.getValue());
        items.tooltip("Conditions");
        filter.tooltip("Conditions");
        stun.tooltip("Stun Slam");
        stunDelay.tooltip("Stun Slam");
        stunDelay.setVisibilityPredicate(ignored -> stun.getValue());
    }

    static BreachSwap active() {
        BreachSwap module = (BreachSwap) ChampClient.ModuleManager.findFeature(BreachSwap.class);
        return module != null && module.isEnabled() ? module : null;
    }

    boolean usesTriggerBot() { return triggerBot.getValue(); }
    boolean usesAutoMace() { return autoMace.getValue(); }
    boolean shouldSwapBack() { return swapBack.getValue(); }
    int swapBackTicks() { return restoreDelay.getValue(); }

    int eligibleMace() {
        if (client.player.fallDistance > maximumFall.getValue()) return -1;
        if (items.getSelectedCount() > 0 && items.acceptsHeldItem() == filter.isSelected("Blacklist")) return -1;
        return bestMace();
    }

    boolean passesRoll() { return ThreadLocalRandom.current().nextInt(100) < chance.getValue(); }

    private boolean selectForHit(int mace) {
        return DeferredActionQueue.ensureSelected(this, mace, shouldSwapBack() ? swapBackTicks() : 0, shouldSwapBack());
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
            if (mace >= 0 && selectForHit(mace)) {
                if (!event.hasClicks()) event.addClick();
                followUp = null;
            } else cancelFollowUp();
            return;
        }
        if (event.hasClicks()) prepareHit(target);
    }

    boolean prepareHit(LivingEntity target) {
        if (followUp != null || DeferredActionQueue.hasPendingActions() || !client.player.isAlive()) return false;
        int mace = eligibleMace();
        if (mace < 0 || !passesRoll()) return false;
        if (stun.getValue() && target instanceof PlayerEntity player && EntityPredicates.isBlocking(player)
                && !EntityPredicates.isOutsideBlockingArc(player)) {
            axeSlot = InventoryItems.findStackInHotbar(InventoryItems::isAxe);
            if (axeSlot >= 0 && DeferredActionQueue.ensureSelected(this, axeSlot, -1, true)) {
                followUp = target;
                dueTick = client.player.age + stunDelay.getValue();
                return true;
            }
        }
        return selectForHit(mace);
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
