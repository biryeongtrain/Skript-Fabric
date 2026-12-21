package ch.njol.skript.lang.function;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;

/**
 * Contains a set of functions and signatures.
 */
public class Namespace {

    /**
     * Origin of functions in this namespace.
     */
    public enum Origin {
        JAVA,
        SCRIPT
    }

    /**
     * Key identifying a namespace.
     */
    public static class Key {

        private final Origin origin;
        private final @Nullable String scriptName;

        public Key(Origin origin, @Nullable String scriptName) {
            this.origin = origin;
            this.scriptName = scriptName;
        }

        public Origin getOrigin() {
            return origin;
        }

        public @Nullable String getScriptName() {
            return scriptName;
        }

        @Override
        public int hashCode() {
            int result = origin.hashCode();
            result = 31 * result + (scriptName != null ? scriptName.hashCode() : 0);
            return result;
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof Key other)) {
                return false;
            }
            return origin == other.origin && Objects.equals(scriptName, other.scriptName);
        }
    }

    private record Info(String name, boolean local) {
        static Info of(Signature<?> signature) {
            return new Info(signature.getName(), signature.isLocal());
        }
    }

    private static final class Entry {
        final Signature<?> signature;
        @Nullable Function<?> function;

        Entry(Signature<?> signature) {
            this.signature = signature;
        }
    }

    // Name-only lookups prefer the first registered overload still present.
    private final Map<Info, Map<FunctionRegistry.FunctionIdentifier, Entry>> overloads = new LinkedHashMap<>();

    private Stream<Entry> entries(String name, boolean local) {
        return overloads.getOrDefault(new Info(name, local), Map.of()).values().stream();
    }

    public @Nullable Signature<?> getSignature(String name, boolean local) {
        return entries(name, local).map(entry -> entry.signature).findFirst().orElse(null);
    }

    public @Nullable Signature<?> getSignature(String name) {
        Signature<?> signature = getSignature(name, true);
        return signature == null ? getSignature(name, false) : signature;
    }

    public void addSignature(Signature<?> signature) {
        var entries = overloads.computeIfAbsent(Info.of(signature), ignored -> new LinkedHashMap<>());
        if (entries.putIfAbsent(signature.identifier, new Entry(signature)) != null) {
            throw new IllegalArgumentException("function overload already used");
        }
    }

    public boolean removeSignature(Signature<?> signature) {
        Info info = Info.of(signature);
        var entries = overloads.get(info);
        if (entries == null) {
            return false;
        }
        var id = signature.identifier;
        Entry entry = entries.get(id);
        if (entry == null || entry.signature != signature) {
            return false;
        }
        entries.remove(id);
        if (entries.isEmpty()) {
            overloads.remove(info);
        }
        return true;
    }

    public Collection<Signature<?>> getSignatures() {
        return overloads.values().stream().flatMap(entries -> entries.values().stream())
                .<Signature<?>>map(entry -> entry.signature).toList();
    }

    public @Nullable Function<?> getFunction(String name, boolean local) {
        return entries(name, local).map(entry -> entry.function).filter(Objects::nonNull).findFirst().orElse(null);
    }

    public @Nullable Function<?> getFunction(String name) {
        Function<?> function = getFunction(name, true);
        return function == null ? getFunction(name, false) : function;
    }

    public void addFunction(Function<?> function) {
        Signature<?> signature = function.getSignature();
        var entries = overloads.computeIfAbsent(Info.of(signature), ignored -> new LinkedHashMap<>());
        Entry entry = entries.computeIfAbsent(signature.identifier, ignored -> new Entry(signature));
        entry.function = function;
    }

    public Collection<Function<?>> getFunctions() {
        return overloads.values().stream().flatMap(entries -> entries.values().stream())
                .<Function<?>>map(entry -> entry.function).filter(Objects::nonNull).toList();
    }

    boolean isEmpty() {
        return overloads.isEmpty();
    }

    void clear() {
        overloads.clear();
    }
}
