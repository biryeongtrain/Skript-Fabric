package org.skriptlang.skript.core.runtime;

import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;
import org.skriptlang.skript.core.trigger.CoreTrigger;
import org.skriptlang.skript.core.trigger.CoreTriggerRegistry;

public final class SkriptCoreRuntime {

    private final CoreTriggerRegistry triggerRegistry = new CoreTriggerRegistry();

    public void registerTrigger(CoreEventType eventType, CoreTrigger trigger) {
        triggerRegistry.register(eventType, trigger);
    }

    public boolean unregisterTrigger(CoreEventType eventType, CoreTrigger trigger) {
        return triggerRegistry.unregister(eventType, trigger);
    }

    public CoreEventResult dispatch(CoreEvent event) {
        return triggerRegistry.dispatch(event);
    }

    public void reset() {
        triggerRegistry.clear();
    }
}
