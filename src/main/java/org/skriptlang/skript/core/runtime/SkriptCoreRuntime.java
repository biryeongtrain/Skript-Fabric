package org.skriptlang.skript.core.runtime;

import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventRegistry;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.trigger.CoreTrigger;
import org.skriptlang.skript.core.trigger.CoreTriggerRegistry;

public final class SkriptCoreRuntime {

    private final CoreTriggerRegistry triggerRegistry = new CoreTriggerRegistry();
    private final CoreEventRegistry eventRegistry = new CoreEventRegistry();

    public CoreEventKey registerEvent(String eventId, String... aliases) {
        return eventRegistry.registerEvent(eventId, aliases);
    }

    public CoreEventKey eventKey(String eventId) {
        return eventRegistry.getEvent(eventId);
    }

    public CoreEventKey resolveEventAlias(String alias) {
        return eventRegistry.resolveAlias(alias);
    }

    public void registerTrigger(CoreEventKey eventKey, CoreTrigger trigger) {
        triggerRegistry.register(eventKey, trigger);
    }

    public boolean unregisterTrigger(CoreEventKey eventKey, CoreTrigger trigger) {
        return triggerRegistry.unregister(eventKey, trigger);
    }

    public CoreEventResult dispatch(CoreEvent event) {
        return triggerRegistry.dispatch(event);
    }

    public void reset() {
        triggerRegistry.clear();
    }
}
