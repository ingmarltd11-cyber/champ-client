package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.settings.MultiChoiceSetting;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.world.chunk.WorldChunk;

public final class StorageESP extends BlockHighlightModule {
    private final MultiChoiceSetting containers = new MultiChoiceSetting("Containers",
            "Chests", "Trapped Chests", "Ender Chests", "Barrels", "Shulker Boxes", "Hoppers", "Furnaces", "Spawners");

    public StorageESP() {
        super("Storage ESP", "Highlight selected container types in loaded chunks.");
        for (String type : new String[]{"Chests", "Trapped Chests", "Ender Chests", "Barrels", "Shulker Boxes", "Spawners"}) {
            containers.setSelected(type, true);
        }
        containers.onChange(this::clearScan);
    }

    @Override boolean accepts(BlockState state) {
        if (state.isOf(Blocks.CHEST)) return containers.isSelected("Chests");
        if (state.isOf(Blocks.TRAPPED_CHEST)) return containers.isSelected("Trapped Chests");
        if (state.isOf(Blocks.ENDER_CHEST)) return containers.isSelected("Ender Chests");
        if (state.isOf(Blocks.BARREL)) return containers.isSelected("Barrels");
        if (state.getBlock() instanceof ShulkerBoxBlock) return containers.isSelected("Shulker Boxes");
        if (state.getBlock() instanceof AbstractFurnaceBlock) return containers.isSelected("Furnaces");
        if (state.isOf(Blocks.HOPPER)) return containers.isSelected("Hoppers");
        return state.isOf(Blocks.SPAWNER) && containers.isSelected("Spawners");
    }

    @Override void collect(WorldChunk chunk, Nearest nearest, int minY, int maxY) {
        for (var pos : chunk.getBlockEntityPositions()) {
            if (pos.getY() >= minY && pos.getY() <= maxY && accepts(chunk.getBlockState(pos))) {
                nearest.add(pos.getX(), pos.getY(), pos.getZ());
            }
        }
    }

    @Subscribe private void tick(ClientTickEvent event) { tickScan(); }
    @Subscribe private void render(WorldRenderEvent event) { draw(event); }
}
