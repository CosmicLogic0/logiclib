package com.cosmiclogic.logiclib;

import com.cosmiclogic.logiclib.server.CreatorServer;
import net.fabricmc.api.ModInitializer;

/** Fabric entry point (client and server). */
public class LogicLibFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        LogicLib.init();
        CreatorServer.requestForSelfTestIfAsked();
    }
}
