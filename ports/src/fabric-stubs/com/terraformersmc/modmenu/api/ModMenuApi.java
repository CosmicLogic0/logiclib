package com.terraformersmc.modmenu.api;

import java.util.Collections;
import java.util.Map;

/** Compile-only copy of Mod Menu's API interface (not shipped; Mod Menu provides the real one). */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> null;
    }

    default Map<String, ConfigScreenFactory<?>> getProvidedConfigScreenFactories() {
        return Collections.emptyMap();
    }
}
