package dev.dov.hack.champ.client.gui.dashboard;

import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.Module;

public record FeatureRow(ModuleCategory moduleCategory, Module Module, float y, float height, float visibility) {
}