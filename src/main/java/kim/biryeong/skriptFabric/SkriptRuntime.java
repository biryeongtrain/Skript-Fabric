package kim.biryeong.skriptFabric;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

final class SkriptRuntime {

    private final Logger logger;
    private final StimuliEventBridge stimuliEventBridge;
    private final AtomicBoolean running = new AtomicBoolean(false);

    SkriptRuntime(Logger logger) {
        this.logger = logger;
        SkriptEventDispatcher dispatcher = new SkriptEventDispatcher();
        this.stimuliEventBridge = new StimuliEventBridge(dispatcher);
    }

    void start(MinecraftServer server) {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        stimuliEventBridge.register();
        logger.info("Skript runtime started.");
    }

    void stop(MinecraftServer server) {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        stimuliEventBridge.unregister();
        logger.info("Skript runtime stopped.");
    }
}
