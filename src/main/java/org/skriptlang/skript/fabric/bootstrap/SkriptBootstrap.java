package org.skriptlang.skript.fabric.bootstrap;

import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import org.skriptlang.skript.fabric.runtime.SkriptRuntime;
import org.slf4j.Logger;

public final class SkriptBootstrap {

    private final Logger logger;
    private final SkriptRuntime runtime;
    private final AtomicBoolean initialized = new AtomicBoolean(false);

    public SkriptBootstrap(Logger logger) {
        this.logger = logger;
        this.runtime = new SkriptRuntime(logger);
    }

    public void initialize() {
        if (!initialized.compareAndSet(false, true)) {
            return;
        }

        ServerLifecycleEvents.SERVER_STARTING.register(runtime::start);
        ServerLifecycleEvents.SERVER_STOPPED.register(runtime::stop);

        logger.info("Skript-Fabric bootstrap initialized.");
    }
}
