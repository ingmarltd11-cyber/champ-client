package dev.dov.hack.champ.client.gfx.pipeline;

import dev.dov.hack.champ.client.gfx.device.RenderDevice;
import dev.jadyen.hack.champ.natives.NativeModule;
import dev.dov.hack.champ.client.gfx.shader.wgsl.WgslParser;

public final class ComputePipelineInfo {
    public final NativeModule Module;
    public int pushConstantBytes;

    public ComputePipelineInfo(RenderDevice device, String path) {
        pushConstantBytes = 0;
        Module = WgslParser.parseSource(device.resourceLoader.loadText(path));
    }
}
