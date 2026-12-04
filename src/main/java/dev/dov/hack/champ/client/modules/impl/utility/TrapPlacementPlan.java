package dev.dov.hack.champ.client.modules.impl.utility;

import dev.dov.hack.champ.client.utils.placement.PlacementTarget;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;

public record TrapPlacementPlan(PlacementTarget target, Predicate<ItemStack> itemFilter, int hotbarSlot, boolean ignoreInterveningBlocks) {
}
