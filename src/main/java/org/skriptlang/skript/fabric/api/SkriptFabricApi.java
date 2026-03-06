package org.skriptlang.skript.fabric.api;

import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.runtime.SkriptCoreRuntime;
import org.skriptlang.skript.core.trigger.CoreTrigger;

public final class SkriptFabricApi {

    private static volatile SkriptCoreRuntime coreRuntime;

    private SkriptFabricApi() {
    }

    public static boolean isReady() {
        return coreRuntime != null;
    }

    public static CoreEventKey registerEvent(String eventId, String... aliases) {
        return runtime().registerEvent(eventId, aliases);
    }

    public static void registerTrigger(String eventId, CoreTrigger trigger) {
        CoreEventKey eventKey = runtime().eventKey(eventId);
        if (eventKey == null) {
            throw new IllegalArgumentException("Unknown event id: " + eventId);
        }
        runtime().registerTrigger(eventKey, trigger);
    }

    public static CoreEventKey resolveEventAlias(String alias) {
        return runtime().resolveEventAlias(alias);
    }

    public static void bindCoreRuntime(SkriptCoreRuntime runtime) {
        coreRuntime = runtime;
    }

    private static SkriptCoreRuntime runtime() {
        SkriptCoreRuntime runtime = coreRuntime;
        if (runtime == null) {
            throw new IllegalStateException("Skript runtime is not initialized yet");
        }
        return runtime;
    }
}
