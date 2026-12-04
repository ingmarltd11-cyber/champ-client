package dev.dov.hack.champ.client.gfx.opengl;

import dev.dov.hack.champ.client.gfx.shader.PrimitiveKind;
import dev.dov.hack.champ.client.gfx.shader.ScalarKind;

public record PushConstantUniform(int location, PrimitiveKind kind, ScalarKind scalarKind, int components, int columns, int offset) {}
