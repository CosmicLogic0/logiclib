package com.cosmiclogic.logiclib.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.screens.Screen;

import java.util.AbstractMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Only loaded by Mod Menu, if the player has it: gives it every screen made with {@link LogicConfigScreen#register}. */
public final class LogicLibModMenu implements ModMenuApi {

    @Override
    public Map<String, ConfigScreenFactory<?>> getProvidedConfigScreenFactories() {
        // Looked up when Mod Menu reads it, so mods that register after Mod Menu started are in it too.
        return new AbstractMap<String, ConfigScreenFactory<?>>() {
            @Override
            public Set<Map.Entry<String, ConfigScreenFactory<?>>> entrySet() {
                Set<Map.Entry<String, ConfigScreenFactory<?>>> out = new LinkedHashSet<>();
                for (Map.Entry<String, Function<Screen, Screen>> e : ConfigScreens.all().entrySet()) {
                    ConfigScreenFactory<Screen> factory = parent -> e.getValue().apply(parent);
                    out.add(new AbstractMap.SimpleImmutableEntry<>(e.getKey(), factory));
                }
                return out;
            }
        };
    }
}
