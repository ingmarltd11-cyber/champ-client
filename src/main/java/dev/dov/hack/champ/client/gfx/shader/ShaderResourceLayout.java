package dev.dov.hack.champ.client.gfx.shader;

import dev.jadyen.hack.champ.natives.NativeModule;
import dev.dov.hack.champ.client.gfx.shader.wgsl.WgslToGlsl;

public record ShaderResourceLayout(ResourceBindingKind[] bindingKinds, int[] bindingCounts) {
    public static ShaderResourceLayout reflect(NativeModule NativeModule) {
        return WgslToGlsl.reflectLayout(NativeModule.wgslSource());
    }
}
