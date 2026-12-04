package dev.dov.hack.champ.client.gfx.pipeline;

import dev.dov.hack.champ.client.gfx.resource.GpuResource;

public abstract class ComputePipeline extends GpuResource {
    public final ComputePipelineInfo info;

    public ComputePipeline(ComputePipelineInfo info) {
        this.info = info;
    }

    @Override
    public abstract void destroy();
}
