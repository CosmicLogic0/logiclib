package com.cosmiclogic.logiclib.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
//#if MC >= 1.19
import net.minecraftforge.client.ConfigScreenHandler;
//#elif MC >= 1.17
import net.minecraftforge.client.ConfigGuiHandler;
//#else
import net.minecraftforge.fml.ExtensionPoint;
//#endif

import java.util.function.Function;

/** The Config button in Forge's Mods list. */
public final class ForgeConfigScreens implements ConfigScreens.Loader {

    private static ModContainer mod(String modId) {
        //#if MC >= 26.1
        return ModList.getModContainerById(modId).orElseThrow(() -> new IllegalArgumentException("no mod called " + modId));
        //#else
        return ModList.get().getModContainerById(modId).orElseThrow(() -> new IllegalArgumentException("no mod called " + modId));
        //#endif
    }

    @Override
    public void add(String modId, Function<Screen, Screen> screen) {
        //#if MC >= 1.19
        mod(modId).registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> screen.apply(parent)));
        //#elif MC >= 1.17
        mod(modId).registerExtensionPoint(ConfigGuiHandler.ConfigGuiFactory.class,
                () -> new ConfigGuiHandler.ConfigGuiFactory((mc, parent) -> screen.apply(parent)));
        //#else
        mod(modId).registerExtensionPoint(ExtensionPoint.CONFIGGUIFACTORY, () -> (mc, parent) -> screen.apply(parent));
        //#endif
    }

    @Override
    public Screen open(String modId, Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 1.19
        return mod(modId).getCustomExtension(ConfigScreenHandler.ConfigScreenFactory.class).map(f -> f.screenFunction().apply(mc, parent)).orElse(null);
        //#elif MC >= 1.17
        return mod(modId).getCustomExtension(ConfigGuiHandler.ConfigGuiFactory.class).map(f -> f.screenFunction().apply(mc, parent)).orElse(null);
        //#else
        return mod(modId).getCustomExtension(ExtensionPoint.CONFIGGUIFACTORY).map(f -> f.apply(mc, parent)).orElse(null);
        //#endif
    }
}
