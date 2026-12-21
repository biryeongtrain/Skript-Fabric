package org.skriptlang.skript.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo;
import org.skriptlang.skript.fabric.compat.FabricMetadataStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SkriptFabric implements ModInitializer {

    public static final String MOD_ID = "skript-fabric";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);


    @Override
    public void onInitialize() {
        LOGGER.info("Initializing Skript-Fabric...");
        SkriptFabricBootstrap.initialize();

        // Provide the server reference to EnchantmentClassInfo for dynamic registry access
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            EnchantmentClassInfo.setServer(server);
            LOGGER.info("Enchantment registry access initialized.");
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            EnchantmentClassInfo.setServer(null);
            FabricMetadataStore.clearAll();
        });

        LOGGER.info("Skript-Fabric initialized.");
    }
}
