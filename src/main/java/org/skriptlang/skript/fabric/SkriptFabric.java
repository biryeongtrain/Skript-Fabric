package org.skriptlang.skript.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.skriptlang.skript.fabric.bootstrap.SkriptBootstrap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SkriptFabric implements ModInitializer {

    public static final String MOD_ID = "skript-fabric";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private final SkriptBootstrap bootstrap = new SkriptBootstrap(LOGGER);

    @Override
    public void onInitialize() {
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            LOGGER.info("Client environment detected; Skript-Fabric stays inactive.");
            return;
        }
        bootstrap.initialize();
    }
}
