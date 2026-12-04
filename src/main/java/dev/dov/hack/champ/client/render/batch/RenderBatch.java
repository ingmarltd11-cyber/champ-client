package dev.dov.hack.champ.client.render.batch;

import dev.dov.hack.champ.client.gfx.command.CommandEncoder;
import dev.dov.hack.champ.client.gfx.command.RenderPass;

public interface RenderBatch {
    
    default void prepare(CommandEncoder encoder) {}

    
    default void reset() {}

    void draw(CommandEncoder encoder, RenderPass pass);

    void destroy();
}
