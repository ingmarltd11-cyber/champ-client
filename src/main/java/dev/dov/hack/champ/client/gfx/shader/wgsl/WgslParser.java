package dev.dov.hack.champ.client.gfx.shader.wgsl;

import dev.jadyen.hack.champ.natives.NativeModule;

public final class WgslParser {
    public NativeModule parse(String source) {
        return parseSource(source);
    }

    public static NativeModule parseSource(String source) {
        return new NativeModule(source);
    }
}
