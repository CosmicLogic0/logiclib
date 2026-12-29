package com.cosmiclogic.logiclib.client;

import net.minecraft.client.gui.screens.Screen;

import java.util.function.Function;

/** Fabric has no Mods list of its own; Mod Menu asks {@link LogicLibModMenu} for the screens. */
public final class FabricConfigScreens implements ConfigScreens.Loader {

    @Override
    public void add(String modId, Function<Screen, Screen> screen) {
        // Mod Menu reads ConfigScreens.all() when it needs it.
    }

    @Override
    public Screen open(String modId, Screen parent) {
        Function<Screen, Screen> screen = ConfigScreens.all().get(modId);
        return screen == null ? null : screen.apply(parent);
    }
}
