package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.MinecraftAccess;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.placement.BlockPlacement;
import dev.dov.hack.champ.client.utils.placement.PlacementTarget;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

final class BridgePlacement implements MinecraftAccess {
    private BridgePlacement() {}

    static int slot(Predicate<ItemStack> allowed) {
        var inventory = CLIENT.player.getInventory();
        if (allowed.test(CLIENT.player.getMainHandStack())) return inventory.getSelectedSlot();
        return InventoryItems.findStackInHotbar(allowed);
    }

    static boolean place(BlockPos pos, int slot) {
        if (slot < 0 || !CLIENT.world.isInBuildLimit(pos) || !CLIENT.world.getWorldBorder().contains(pos)
                || !BlockPlacement.isReplaceable(pos) || BlockPlacement.intersectsPlayer(pos)) return false;
        PlacementTarget target = BlockPlacement.find(pos, true, true);
        if (target == null) return false;
        var hit = target.hitResult();
        var inventory = CLIENT.player.getInventory();
        ItemStack stack = inventory.getStack(slot);
        var context = new ItemPlacementContext(CLIENT.player, Hand.MAIN_HAND, stack, hit);
        if (!context.canPlace() || !pos.equals(context.getBlockPos()) || !BlockPlacement.canPlaceStack(stack, hit)) return false;
        int previous = inventory.getSelectedSlot();
        InventoryItems.selectHotbarSlot(slot);
        try {
            return BlockPlacement.interactMainHand(hit, true).isAccepted();
        } finally {
            if (inventory.getSelectedSlot() == slot) InventoryItems.selectHotbarSlot(previous);
        }
    }
}
