package org.skriptlang.skript.core.trigger;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventResult;

public final class CoreTriggerRegistry {

    private final Map<CoreEventKey, CopyOnWriteArrayList<CoreTrigger>> triggersByKey = new ConcurrentHashMap<>();

    public void register(CoreEventKey eventKey, CoreTrigger trigger) {
        triggersByKey.computeIfAbsent(eventKey, key -> new CopyOnWriteArrayList<>()).add(trigger);
    }

    public boolean unregister(CoreEventKey eventKey, CoreTrigger trigger) {
        CopyOnWriteArrayList<CoreTrigger> triggers = triggersByKey.get(eventKey);
        return triggers != null && triggers.remove(trigger);
    }

    public void clear() {
        triggersByKey.clear();
    }

    public CoreEventResult dispatch(CoreEvent event) {
        CopyOnWriteArrayList<CoreTrigger> triggers = triggersByKey.get(event.key());
        if (triggers == null || triggers.isEmpty()) {
            return CoreEventResult.PASS;
        }

        for (CoreTrigger trigger : triggers) {
            CoreEventResult result = trigger.execute(event);
            if (result != CoreEventResult.PASS) {
                return result;
            }
        }
        return CoreEventResult.PASS;
    }
}
