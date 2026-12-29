package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.LogicLib;
import net.minecraft.client.gui.GuiScreen;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The settings screens mods have registered for the "Config" button in the Mods list (0.3.0). Mods use
 * {@link LogicConfigScreen#register}; each loader's part of LogicLib puts them where that loader looks for them (on Fabric,
 * Mod Menu asks for the whole list).
 */
public final class ConfigScreens {

    /** Puts one screen where the loader looks for it. */
    public interface Loader {
        void add(String modId, Function<GuiScreen, GuiScreen> screen);

        /** What the loader's Config button for this mod opens, or null if there is none (for the self-test). */
        GuiScreen open(String modId, GuiScreen parent);
    }

    private static final Map<String, Function<GuiScreen, GuiScreen>> ALL = new ConcurrentHashMap<>();
    private static Loader loader;

    private ConfigScreens() {
    }

    /** Called once by LogicLib's loader-specific client start. Mods that registered earlier are added now. */
    public static synchronized void start(Loader l) {
        loader = l;
        ALL.forEach(ConfigScreens::tell);
    }

    static synchronized void add(String modId, Function<GuiScreen, GuiScreen> screen) {
        ALL.put(modId, screen);
        if (loader != null) {
            tell(modId, screen);
        }
    }

    private static void tell(String modId, Function<GuiScreen, GuiScreen> screen) {
        try {
            loader.add(modId, screen);
        } catch (Throwable t) {
            // The mod works without the button; its own way to open the screen still does too.
            LogicLib.LOG.warn("Couldn't add {}'s Config button to the Mods list: {}", modId, t.toString());
        }
    }

    static GuiScreen open(String modId, GuiScreen parent) {
        return loader == null ? null : loader.open(modId, parent);
    }

    /** Every registered screen by mod id; mods that register later show up in it too. */
    public static Map<String, Function<GuiScreen, GuiScreen>> all() {
        return Collections.unmodifiableMap(ALL);
    }
}
