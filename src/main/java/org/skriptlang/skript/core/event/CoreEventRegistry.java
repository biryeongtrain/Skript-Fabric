package org.skriptlang.skript.core.event;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CoreEventRegistry {

    private final Map<String, CoreEventKey> eventsById = new ConcurrentHashMap<>();
    private final Map<String, CoreEventKey> eventsByAlias = new ConcurrentHashMap<>();

    public CoreEventKey registerEvent(String eventId, String... aliases) {
        String normalizedId = CoreEventKey.normalize(eventId);
        CoreEventKey key = eventsById.computeIfAbsent(normalizedId, CoreEventKey::new);
        for (String alias : aliases) {
            eventsByAlias.put(CoreEventKey.normalize(alias), key);
        }
        return key;
    }

    public CoreEventKey getEvent(String eventId) {
        return eventsById.get(CoreEventKey.normalize(eventId));
    }

    public CoreEventKey resolveAlias(String alias) {
        return eventsByAlias.get(CoreEventKey.normalize(alias));
    }
}
