package dev.dov.hack.champ.client.modules.impl.combat;

import static dev.dov.hack.champ.client.init.CatalogText.literal;
import dev.dov.hack.champ.client.settings.NamedRangeGroupSetting;
import dev.dov.hack.champ.client.settings.range.NamedRange;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MaceItem;
import net.minecraft.registry.RegistryKey;
import dev.dov.hack.champ.client.MinecraftAccess;

final class MacePriority implements MinecraftAccess {
    private static final float SMASH_THRESHOLD = 1.5f;
    private static final float BREACH_UPPER_BOUND = 7.0f;
    private static final float MAXIMUM_FALL_DISTANCE = 20.0f;
    private final NamedRange breachRange = new NamedRange(literal("Breach"), SMASH_THRESHOLD, BREACH_UPPER_BOUND);
    private final NamedRange windBurstRange = new NamedRange(literal("Wind Burst"), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE);
    private final NamedRange densityRange = new NamedRange(literal("Density"), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE);
    private final NamedRange fallbackRange = new NamedRange(literal("Fallback")).disabled();
    final NamedRangeGroupSetting setting = new NamedRangeGroupSetting(literal("Priority Order"), breachRange, windBurstRange, densityRange, fallbackRange)
        .bounds(literal("Fall Distance"), 0.0f, MAXIMUM_FALL_DISTANCE, 0.1f, literal(" Blocks"))
        .band(literal("Any"), 0.0f, MAXIMUM_FALL_DISTANCE)
        .band(literal("Smash"), SMASH_THRESHOLD, MAXIMUM_FALL_DISTANCE)
        .band(literal("Ground"), 0.0f, SMASH_THRESHOLD);

    MacePriority() { this(false); }

    MacePriority(boolean allowFallback) {
        fallbackRange.setEnabled(allowFallback);
    }

    int findSlot() {
        float fallDistance = (float) CLIENT.player.fallDistance;
        for (NamedRange range : setting.getRanges()) {
            if (!range.isEnabled() || !setting.contains(range, fallDistance)) continue;
            int slot = findBestMace(enchantmentFor(range));
            if (slot != -1) return slot;
        }
        return -1;
    }

    private int findBestMace(RegistryKey<Enchantment> enchantment) {
        int bestSlot = -1;
        int bestLevel = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = CLIENT.player.getInventory().getStack(slot);
            if (!(stack.getItem() instanceof MaceItem) || hasDisabledEnchantment(stack)) continue;
            int level = enchantment == null ? (hasNoConfiguredEnchantment(stack) ? 1 : 0)
                : InventoryItems.getEnchantmentLevel(stack, enchantment);
            if (level > bestLevel) { bestSlot = slot; bestLevel = level; }
        }
        return bestSlot;
    }

    private boolean hasDisabledEnchantment(ItemStack stack) {
        for (NamedRange range : setting.getRanges()) {
            RegistryKey<Enchantment> enchantment = enchantmentFor(range);
            if (enchantment != null && !range.isEnabled()
                    && InventoryItems.getEnchantmentLevel(stack, enchantment) > 0) return true;
        }
        return false;
    }

    private boolean hasNoConfiguredEnchantment(ItemStack stack) {
        for (NamedRange range : setting.getRanges()) {
            RegistryKey<Enchantment> enchantment = enchantmentFor(range);
            if (enchantment != null && InventoryItems.getEnchantmentLevel(stack, enchantment) > 0) return false;
        }
        return true;
    }

    private RegistryKey<Enchantment> enchantmentFor(NamedRange range) {
        if (range == densityRange) return Enchantments.DENSITY;
        if (range == breachRange) return Enchantments.BREACH;
        if (range == windBurstRange) return Enchantments.WIND_BURST;
        return null;
    }

}
