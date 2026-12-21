package ch.njol.skript.variables;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;

/**
 * Global and local variable stores. Each scope's map is also its mutation lock.
 */
public final class Variables {

    private static final Map<String, Object> GLOBAL_VARIABLES = new HashMap<>();
    private static final Map<ScopeKey, Map<String, Object>> LOCAL_VARIABLES = new HashMap<>();
    private static final ReferenceQueue<Object> DEAD_SCOPES = new ReferenceQueue<>();
    private static final AtomicLong MODIFICATIONS = new AtomicLong();
    private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]+");
    private static final Pattern SEPARATOR = Pattern.compile("::");

    private record Component(String text, @Nullable BigInteger number) {
        Component(String text) {
            this(text, INTEGER.matcher(text).matches() ? new BigInteger(text) : null);
        }
    }

    // Keep distinct spellings such as "01" and "1" separate even when their numbers match.
    private static final Comparator<Component> COMPONENT_ORDER = Comparator
            .comparing(Component::number, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Component::text);

    private Variables() {
    }

    private static final class ScopeKey extends WeakReference<Object> {
        private final int hash;

        ScopeKey(Object key, @Nullable ReferenceQueue<Object> queue) {
            super(key, queue);
            hash = System.identityHashCode(key);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            Object key = get();
            return this == other || key != null && other instanceof ScopeKey that && key == that.get();
        }
    }

    @Contract("_, _, true -> !null")
    private static @Nullable Map<String, Object> scope(@Nullable SkriptEvent event, boolean local, boolean create) {
        if (!local) {
            return GLOBAL_VARIABLES;
        }
        Object key = event == null ? Variables.class : (event.handle() == null ? event : event.handle());
        synchronized (LOCAL_VARIABLES) {
            Reference<?> dead;
            while ((dead = DEAD_SCOPES.poll()) != null) {
                LOCAL_VARIABLES.remove(dead);
            }
            Map<String, Object> map = LOCAL_VARIABLES.get(new ScopeKey(key, null));
            if (map == null && create) {
                map = new HashMap<>();
                LOCAL_VARIABLES.put(new ScopeKey(key, DEAD_SCOPES), map);
            }
            Reference.reachabilityFence(key);
            return map;
        }
    }

    public static long modificationCount() {
        return MODIFICATIONS.get();
    }

    public static void runAtomically(@Nullable SkriptEvent event, boolean local, Runnable mutation) {
        synchronized (scope(event, local, true)) {
            mutation.run();
        }
    }

    public static @Nullable Object getVariable(String name, @Nullable SkriptEvent event, boolean local) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Map<String, Object> map = scope(event, local, false);
        if (map == null) {
            return null;
        }
        synchronized (map) {
            return map.get(name);
        }
    }

    public static void setVariable(String name, @Nullable Object value, @Nullable SkriptEvent event, boolean local) {
        updateVariable(name, ignored -> value, event, local);
    }

    public static void updateVariable(String name, UnaryOperator<Object> update, @Nullable SkriptEvent event, boolean local) {
        if (name == null || name.isBlank()) {
            return;
        }
        Map<String, Object> map = scope(event, local, true);
        synchronized (map) {
            map.compute(name, (key, current) -> update.apply(current));
            MODIFICATIONS.incrementAndGet();
        }
    }

    public static void removePrefix(String prefix, @Nullable SkriptEvent event, boolean local) {
        if (prefix == null || prefix.isBlank()) {
            return;
        }
        Map<String, Object> map = scope(event, local, false);
        if (map == null) {
            return;
        }
        synchronized (map) {
            if (map.keySet().removeIf(key -> key.startsWith(prefix))) {
                MODIFICATIONS.incrementAndGet();
            }
        }
    }

    public static void appendList(String prefix, Object[] values, @Nullable SkriptEvent event, boolean local) {
        if (prefix == null || prefix.isBlank() || values.length == 0) {
            return;
        }
        Map<String, Object> map = scope(event, local, true);
        synchronized (map) {
            long max = 0;
            Matcher index = INTEGER.matcher("");
            for (String key : map.keySet()) {
                if (key.startsWith(prefix) && index.reset(key).region(prefix.length(), key.length()).matches()
                        && key.charAt(prefix.length()) != '-') {
                    try {
                        max = Math.max(max, Long.parseLong(key, prefix.length(), key.length(), 10));
                    } catch (NumberFormatException overflow) {
                        // INTEGER already validated the syntax, so only range overflow is possible.
                        throw new ArithmeticException("List index exceeds Long.MAX_VALUE");
                    }
                }
            }
            // Reserve the whole batch before writing any of it.
            Math.addExact(max, values.length);
            for (Object value : values) {
                map.put(prefix + ++max, value);
            }
            MODIFICATIONS.incrementAndGet();
        }
    }

    public static Map<String, Object> getVariablesWithPrefix(String prefix, @Nullable SkriptEvent event, boolean local) {
        if (prefix == null || prefix.isBlank()) {
            return Map.of();
        }
        Map<String, Object> map = scope(event, local, false);
        if (map == null) {
            return Map.of();
        }
        record Match(String key, Object value, Component[] path) {}
        List<Match> matches = new ArrayList<>();
        synchronized (map) {
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                String key = entry.getKey();
                if (key.startsWith(prefix)) {
                    Component[] path = Arrays.stream(SEPARATOR.split(key, -1))
                            .map(Component::new).toArray(Component[]::new);
                    matches.add(new Match(key, entry.getValue(), path));
                }
            }
        }
        matches.sort((a, b) -> Arrays.compare(a.path(), b.path(), COMPONENT_ORDER));
        Map<String, Object> sorted = LinkedHashMap.newLinkedHashMap(matches.size());
        matches.forEach(match -> sorted.put(match.key(), match.value()));
        return sorted;
    }

    public static void clearAll() {
        synchronized (GLOBAL_VARIABLES) {
            GLOBAL_VARIABLES.clear();
        }
        synchronized (LOCAL_VARIABLES) {
            LOCAL_VARIABLES.clear();
        }
        MODIFICATIONS.incrementAndGet();
    }
}
