package com.cosmiclogic.logiclib.client;

import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.util.function.Function;

/** The Config button in NeoForge's Mods list. */
public final class NeoForgeConfigScreens implements ConfigScreens.Loader {

    private static ModContainer mod(String modId) {
        return ModList.get().getModContainerById(modId).orElseThrow(() -> new IllegalArgumentException("no mod called " + modId));
    }

    @Override
    public void add(String modId, Function<Screen, Screen> screen) {
        IConfigScreenFactory factory = (mod, parent) -> screen.apply(parent);
        mod(modId).registerExtensionPoint(IConfigScreenFactory.class, factory);
    }

    @Override
    public Screen open(String modId, Screen parent) {
        ModContainer mod = mod(modId);
        return mod.getCustomExtension(IConfigScreenFactory.class).map(f -> f.createScreen(mod, parent)).orElse(null);
    }
}
