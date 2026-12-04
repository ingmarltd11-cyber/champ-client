package dev.dov.hack.champ.client.render.texture;

import dev.dov.hack.champ.client.gfx.device.RenderDevice;
import dev.dov.hack.champ.client.gfx.texture.Texture;

public record TexturePassResources(Texture outline, Texture horizontalBlur, Texture verticalBlur) {
    public void release(RenderDevice device) {
        device.release(outline);
        device.release(horizontalBlur);
        device.release(verticalBlur);
    }
}
