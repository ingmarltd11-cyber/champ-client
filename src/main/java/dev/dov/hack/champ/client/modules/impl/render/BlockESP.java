package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.settings.RegistryListSetting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.world.chunk.WorldChunk;

public final class BlockESP extends BlockHighlightModule {
    private final RegistryListSetting<Block> targets = new RegistryListSetting<>("Target Blocks", () -> Registries.BLOCK);

    public BlockESP() {
        super("Block ESP", "Highlight selected blocks in loaded chunks.");
        targets.setEntrySelected(Blocks.DIAMOND_ORE, true);
        targets.setEntrySelected(Blocks.DEEPSLATE_DIAMOND_ORE, true);
        targets.onChange(this::clearScan);
    }

    @Override boolean accepts(BlockState state) {
        return !state.isAir() && targets.isEntrySelected(state.getBlock());
    }

    @Override void collect(WorldChunk chunk, Nearest nearest, int minY, int maxY) {
        if (targets.getSelectedCount() == 0) return;
        var sections = chunk.getSectionArray();
        int startX = chunk.getPos().getStartX(), startZ = chunk.getPos().getStartZ();
        for (int index = 0; index < sections.length; index++) {
            int base = (chunk.getBottomSectionCoord() + index) << 4;
            var section = sections[index];
            if (base > maxY || base + 15 < minY || section.isEmpty() || !section.hasAny(this::accepts)) continue;
            for (int y = Math.max(0, minY-base); y < 16 && base+y <= maxY; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (accepts(section.getBlockState(x,y,z))) nearest.add(startX+x, base+y, startZ+z);
                    }
                }
            }
        }
    }

    @Subscribe private void tick(ClientTickEvent event) { tickScan(); }
    @Subscribe private void render(WorldRenderEvent event) { draw(event); }
}
