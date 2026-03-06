package org.skriptlang.skript.fabric.runtime;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import org.skriptlang.skript.core.runtime.SkriptCoreRuntime;
import org.skriptlang.skript.fabric.event.SkriptEventDispatcher;
import org.skriptlang.skript.fabric.event.StimuliEventBridge;
import org.slf4j.Logger;

public final class SkriptRuntime {

    private final Logger logger;
    private final SkriptCoreRuntime coreRuntime;
    private final StimuliEventBridge stimuliEventBridge;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public SkriptRuntime(Logger logger) {
        this.logger = logger;
        this.coreRuntime = new SkriptCoreRuntime();
        SkriptEventDispatcher dispatcher = new SkriptEventDispatcher(coreRuntime);
        this.stimuliEventBridge = new StimuliEventBridge(dispatcher);
    }

    public void start(MinecraftServer server) {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        stimuliEventBridge.register();
        logger.info("Skript runtime started.");
    }

    public void stop(MinecraftServer server) {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        stimuliEventBridge.unregister();
        coreRuntime.reset();
        logger.info("Skript runtime stopped.");
    }
}
