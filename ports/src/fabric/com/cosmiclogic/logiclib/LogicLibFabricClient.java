package com.cosmiclogic.logiclib;

import com.cosmiclogic.logiclib.client.CreatorServerClient;
import net.fabricmc.api.ClientModInitializer;

/** Fabric client entry point: only loaded on the client, so servers never touch client code. */
public class LogicLibFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        CreatorServerClient.start();
        com.cosmiclogic.logiclib.client.ConfigScreens.start(new com.cosmiclogic.logiclib.client.FabricConfigScreens());
        com.cosmiclogic.logiclib.client.ScreenSelfTest.startIfAsked();
    }
}
