package com.cosmiclogic.logiclib.client;

import com.google.common.collect.BiMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.IModGuiFactory;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.function.Function;

/**
 * The Config button in the 1.12.2 Mods list. There, Forge makes the list of screens itself from each {@code @Mod}'s
 * guiFactory once the game has loaded, so the registered screens are put into that list afterwards.
 */
public final class ForgeConfigScreens implements ConfigScreens.Loader {

    @Override
    @SuppressWarnings("unchecked")
    public void add(String modId, Function<GuiScreen, GuiScreen> screen) {
        ModContainer mod = Loader.instance().getIndexedModList().get(modId);
        if (mod == null) {
            throw new IllegalArgumentException("no mod called " + modId);
        }
        try {
            Field f = FMLClientHandler.class.getDeclaredField("guiFactories");   // Forge's own name, the same in every build
            f.setAccessible(true);
            ((BiMap<ModContainer, IModGuiFactory>) f.get(FMLClientHandler.instance())).put(mod, new Factory(screen));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public GuiScreen open(String modId, GuiScreen parent) {
        IModGuiFactory f = FMLClientHandler.instance().getGuiFactoryFor(Loader.instance().getIndexedModList().get(modId));
        return f == null || !f.hasConfigGui() ? null : f.createConfigGui(parent);
    }

    private static final class Factory implements IModGuiFactory {
        private final Function<GuiScreen, GuiScreen> screen;

        Factory(Function<GuiScreen, GuiScreen> screen) {
            this.screen = screen;
        }

        @Override
        public void initialize(Minecraft mc) {
        }

        @Override
        public boolean hasConfigGui() {
            return true;
        }

        @Override
        public GuiScreen createConfigGui(GuiScreen parent) {
            return screen.apply(parent);
        }

        @Override
        public Set<RuntimeOptionCategoryElement> runtimeGuiCategories() {
            return Collections.emptySet();
        }
    }
}
