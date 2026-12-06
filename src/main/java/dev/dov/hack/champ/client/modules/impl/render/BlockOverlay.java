package dev.dov.hack.champ.client.modules.impl.render;

import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.*;
import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.render.WorldRenderEvent;
import dev.dov.hack.champ.client.render.world.WorldProjection;
import net.minecraft.util.hit.*;
public final class BlockOverlay extends Module {
    public BlockOverlay() {
        super(new ModuleInfo("Block Overlay", "Highlight the outline of the block under your crosshair.", ModuleCategory.RENDER));
    }

    private final ColorSetting color = new ColorSetting("Color", 166, 119, 255, 190);
    @Subscribe private void draw(WorldRenderEvent event) {
        if (client.world == null || !(client.crosshairTarget instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK) return;
        var pos = hit.getBlockPos();
        var shape = client.world.getBlockState(pos).getOutlineShape(client.world, pos);
        for (var box : shape.getBoundingBoxes())
            WorldProjection.drawBoxOutline(event.getRenderContext().getOverlayGeometry(), box.offset(pos), color.getArgb());
    }
}
