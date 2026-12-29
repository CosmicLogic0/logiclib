package com.cosmiclogic.logiclib.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

import net.minecraftforge.client.ConfigScreenHandler;






import java.util.function.Function;

/** The Config button in Forge's Mods list. */
public final class ForgeConfigScreens implements ConfigScreens.Loader {

    private static ModContainer mod(String modId) {



        return ModList.get().getModContainerById(modId).orElseThrow(() -> new IllegalArgumentException("no mod called " + modId));

    }

    @Override
    public void add(String modId, Function<Screen, Screen> screen) {

        mod(modId).registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> screen.apply(parent)));






    }

    @Override
    public Screen open(String modId, Screen parent) {
        Minecraft mc = Minecraft.getInstance();

        return mod(modId).getCustomExtension(ConfigScreenHandler.ConfigScreenFactory.class).map(f -> f.screenFunction().apply(mc, parent)).orElse(null);





    }
}
