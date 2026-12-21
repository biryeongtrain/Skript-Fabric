package ch.njol.skript.lang.function;

import ch.njol.skript.Skript;
import ch.njol.skript.SkriptAPIException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.util.Registry;

/**
 * Registry for function signatures and implementations.
 */
public final class FunctionRegistry implements Registry<Function<?>> {

    private static final Pattern FUNCTION_NAME_PATTERN = Pattern.compile(Functions.functionNamePattern);
    private static final FunctionRegistry REGISTRY = new FunctionRegistry();

    public static FunctionRegistry getRegistry() {
        return REGISTRY;
    }

    private final NamespaceIdentifier globalNamespace = new NamespaceIdentifier(null);
    private final Map<NamespaceIdentifier, NamespaceData> namespaces = new HashMap<>();

    private FunctionRegistry() {
    }

    @Override
    public synchronized @Unmodifiable @NotNull Collection<Function<?>> elements() {
        Set<Function<?>> functions = new HashSet<>();
        for (NamespaceData data : namespaces.values()) {
            functions.addAll(data.functions.values());
        }
        return Collections.unmodifiableSet(functions);
    }

    public synchronized void clear() {
        namespaces.clear();
    }

    public synchronized void remove(@NotNull Signature<?> signature) {
        Objects.requireNonNull(signature, "signature");
        NamespaceIdentifier namespaceId = namespaceId(signature.isLocal() ? signature.namespace() : null);
        FunctionIdentifier identifier = signature.identifier;
        NamespaceData data = namespaces.get(namespaceId);
        if (data == null || data.signatures.get(identifier) != signature) {
            return;
        }
        data.signatures.remove(identifier);
        data.functions.remove(identifier);
        Set<FunctionIdentifier> identifiers = data.identifiers.get(identifier.name);
        identifiers.remove(identifier);
        if (identifiers.isEmpty()) {
            data.identifiers.remove(identifier.name);
        }
        if (data.signatures.isEmpty()) {
            namespaces.remove(namespaceId);
        }
    }

    synchronized List<Signature<?>> removeScript(String script) {
        List<Signature<?>> removed = new ArrayList<>();
        for (NamespaceData data : namespaces.values()) {
            for (Signature<?> signature : data.signatures.values()) {
                if (script.equals(signature.namespace())) {
                    removed.add(signature);
                }
            }
        }
        removed.forEach(this::remove);
        return removed;
    }

    synchronized boolean isDeclared(Signature<?> signature) {
        NamespaceIdentifier namespace = namespaceId(signature.isLocal() ? signature.namespace() : null);
        return getExactSignature(namespace, signature.identifier) != null;
    }

    synchronized @Nullable Function<?> implementation(Signature<?> declaration) {
        NamespaceIdentifier namespace = namespaceId(declaration.isLocal() ? declaration.namespace() : null);
        FunctionIdentifier id = declaration.identifier;
        return getExactSignature(namespace, id) == declaration ? getExactFunction(namespace, id) : null;
    }

    synchronized boolean isRegistered(Function<?> function) {
        Signature<?> signature = function.getSignature();
        NamespaceIdentifier namespace = namespaceId(signature.isLocal() ? signature.namespace() : null);
        return getExactFunction(namespace, signature.identifier) == function;
    }

    public synchronized void register(@Nullable String namespace, @NotNull Signature<?> signature) {
        Objects.requireNonNull(signature, "signature");
        validateLocality(namespace, signature.isLocal(), "signature");
        NamespaceIdentifier namespaceId = namespaceId(namespace);
        NamespaceData data = namespaces.computeIfAbsent(namespaceId, ignored -> new NamespaceData());
        FunctionIdentifier identifier = signature.identifier;
        if (data.signatures.putIfAbsent(identifier, signature) != null) {
            alreadyRegisteredError(signature.getName(), identifier, namespaceId);
        }
        data.identifiers.computeIfAbsent(identifier.name, ignored -> new HashSet<>()).add(identifier);
        Skript.debug("Registered function signature: " + signature);
    }

    public synchronized void register(@Nullable String namespace, @NotNull Function<?> function) {
        Objects.requireNonNull(function, "function");
        Signature<?> signature = function.getSignature();
        validateLocality(namespace, signature.isLocal(), "function");
        if (!FUNCTION_NAME_PATTERN.matcher(function.getName()).matches()) {
            throw new SkriptAPIException("Invalid function name '" + function.getName() + "'");
        }

        NamespaceIdentifier namespaceId = namespaceId(namespace);
        FunctionIdentifier identifier = signature.identifier;
        Signature<?> declaration = getExactSignature(namespaceId, identifier);
        if (declaration == null) {
            register(namespace, signature);
        } else if (declaration != signature && !compatible(declaration, signature)) {
            throw new SkriptAPIException("Function implementation does not match declaration: " + declaration);
        }

        NamespaceData data = namespaces.get(namespaceId);
        if (data.functions.putIfAbsent(identifier, function) != null) {
            alreadyRegisteredError(function.getName(), identifier, namespaceId);
        }
        Skript.debug("Registered function implementation: " + function);
    }

    private static boolean compatible(Signature<?> declaration, Signature<?> implementation) {
        if (declaration.returnType() != implementation.returnType()
                || declaration.isSingle() != implementation.isSingle()) {
            return false;
        }
        Parameter<?>[] declared = declaration.getParameters();
        Parameter<?>[] actual = implementation.getParameters();
        for (int i = 0; i < declared.length; i++) {
            if (declared[i].isOptional() != actual[i].isOptional()) {
                return false;
            }
        }
        return true;
    }

    public synchronized Retrieval<Signature<?>> getExactSignature(@Nullable String namespace, String name, Class<?>... args) {
        NamespaceIdentifier namespaceId = namespaceId(namespace);
        FunctionIdentifier identifier = new FunctionIdentifier(name, args.length, Arrays.copyOf(args, args.length));

        Signature<?> local = getExactSignature(namespaceId, identifier);
        if (local != null) {
            return new Retrieval<>(RetrievalResult.EXACT, local, null);
        }
        if (namespace != null) {
            Signature<?> global = getExactSignature(globalNamespace, identifier);
            if (global != null) {
                return new Retrieval<>(RetrievalResult.EXACT, global, null);
            }
        }
        return new Retrieval<>(RetrievalResult.NOT_REGISTERED, null, null);
    }

    public synchronized Retrieval<Signature<?>> getSignature(@Nullable String namespace, String name, Class<?>... args) {
        return lookup(namespace, name, args, data -> data.signatures);
    }

    public synchronized Retrieval<Function<?>> getExactFunction(@Nullable String namespace, String name, Class<?>... args) {
        NamespaceIdentifier namespaceId = namespaceId(namespace);
        FunctionIdentifier identifier = new FunctionIdentifier(name, args.length, Arrays.copyOf(args, args.length));

        Function<?> function = getExactFunction(namespaceId, identifier);
        if (namespace != null && getExactSignature(namespaceId, identifier) == null) {
            function = getExactFunction(globalNamespace, identifier);
        }
        return new Retrieval<>(function == null ? RetrievalResult.NOT_REGISTERED : RetrievalResult.EXACT, function, null);
    }

    public synchronized Retrieval<Function<?>> getFunction(@Nullable String namespace, String name, Class<?>... args) {
        return lookup(namespace, name, args, data -> data.functions);
    }

    private <T> Retrieval<T> lookup(@Nullable String namespace, String name, Class<?>[] args,
            java.util.function.Function<NamespaceData, Map<FunctionIdentifier, T>> entries) {
        List<T> candidates = new ArrayList<>();
        NamespaceData local = namespace == null ? null : namespaces.get(namespaceId(namespace));
        collectMatching(candidates, local, null, name, args, entries);
        collectMatching(candidates, namespaces.get(globalNamespace), local, name, args, entries);
        return resolveRetrieval(candidates);
    }

    private static <T> void collectMatching(List<T> candidates, @Nullable NamespaceData data,
            @Nullable NamespaceData local, String name, Class<?>[] args,
            java.util.function.Function<NamespaceData, Map<FunctionIdentifier, T>> entries) {
        if (data == null) {
            return;
        }
        Map<FunctionIdentifier, T> values = entries.apply(data);
        for (FunctionIdentifier identifier : data.identifiers.getOrDefault(name, Set.of())) {
            // A local declaration shadows only this overload, even before its body is loaded.
            if (local != null && local.signatures.containsKey(identifier)) {
                continue;
            }
            T candidate = values.get(identifier);
            if (candidate != null && matches(args, identifier)) {
                candidates.add(candidate);
            }
        }
    }

    private static <T> Retrieval<T> resolveRetrieval(List<T> candidates) {
        if (candidates.isEmpty()) {
            return new Retrieval<>(RetrievalResult.NOT_REGISTERED, null, null);
        }
        if (candidates.size() == 1) {
            return new Retrieval<>(RetrievalResult.EXACT, candidates.getFirst(), null);
        }
        Class<?>[][] conflicts = new Class<?>[candidates.size()][];
        for (int i = 0; i < candidates.size(); i++) {
            Object candidate = candidates.get(i);
            if (candidate instanceof Signature<?> signature) {
                conflicts[i] = Arrays.stream(signature.getParameters()).map(Parameter::type).toArray(Class[]::new);
            } else if (candidate instanceof Function<?> function) {
                conflicts[i] = Arrays.stream(function.getParameters()).map(Parameter::type).toArray(Class[]::new);
            } else {
                conflicts[i] = new Class<?>[0];
            }
        }
        return new Retrieval<>(RetrievalResult.AMBIGUOUS, null, conflicts);
    }

    private @Nullable Signature<?> getExactSignature(NamespaceIdentifier namespace, FunctionIdentifier identifier) {
        NamespaceData data = namespaces.get(namespace);
        return data == null ? null : data.signatures.get(identifier);
    }

    private @Nullable Function<?> getExactFunction(NamespaceIdentifier namespace, FunctionIdentifier identifier) {
        NamespaceData data = namespaces.get(namespace);
        return data == null ? null : data.functions.get(identifier);
    }

    private static boolean matches(Class<?>[] provided, FunctionIdentifier expected) {
        if (expected.args.length == 1 && expected.args[0].isArray()) {
            if (provided.length < expected.minArgCount) {
                return false;
            }
            Class<?> arrayType = component(expected.args[0]);
            for (Class<?> providedArg : provided) {
                Class<?> from = component(providedArg);
                if (from == null || arrayType == null || !Converters.converterExists(from, arrayType)) {
                    return false;
                }
            }
            return true;
        }
        if (provided.length > expected.args.length || provided.length < expected.minArgCount) {
            return false;
        }
        for (int i = 0; i < provided.length; i++) {
            if (provided[i] != null && provided[i].isArray() && !expected.args[i].isArray()) {
                return false;
            }
            Class<?> from = component(provided[i]);
            Class<?> to = component(expected.args[i]);
            if (from == null || to == null) {
                return false;
            }
            if (to.isAssignableFrom(from)) {
                continue;
            }
            if (!Converters.converterExists(from, to)) {
                return false;
            }
        }
        return true;
    }

    private static @Nullable Class<?> component(@Nullable Class<?> type) {
        if (type == null) {
            return null;
        }
        return type.isArray() ? type.getComponentType() : type;
    }

    private NamespaceIdentifier namespaceId(@Nullable String namespace) {
        return namespace == null ? globalNamespace : new NamespaceIdentifier(namespace);
    }

    private static void validateLocality(@Nullable String namespace, boolean local, String type) {
        if (local && namespace == null) {
            throw new IllegalArgumentException("Cannot register a local " + type + " in the global namespace");
        }
        if (!local && namespace != null) {
            throw new IllegalArgumentException("Cannot register a global " + type + " in a local namespace");
        }
    }

    private static void alreadyRegisteredError(String name, FunctionIdentifier identifier, NamespaceIdentifier namespace) {
        String[] args = Arrays.stream(identifier.args).map(Class::getSimpleName).toArray(String[]::new);
        throw new SkriptAPIException("Function '" + name + "' with parameters " + Arrays.toString(args)
                + " is already registered in " + namespace);
    }

    public enum RetrievalResult {
        NOT_REGISTERED,
        AMBIGUOUS,
        EXACT
    }

    public record Retrieval<T>(
            @NotNull RetrievalResult result,
            @Nullable T retrieved,
            @Nullable Class<?>[][] conflictingArgs
    ) {
    }

    private static final class NamespaceData {
        private final Map<FunctionIdentifier, Signature<?>> signatures = new HashMap<>();
        private final Map<FunctionIdentifier, Function<?>> functions = new HashMap<>();
        private final Map<String, Set<FunctionIdentifier>> identifiers = new HashMap<>();
    }

    static final class NamespaceIdentifier {
        private final @Nullable String name;

        private NamespaceIdentifier(@Nullable String name) {
            this.name = name;
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(name);
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof NamespaceIdentifier other)) {
                return false;
            }
            return Objects.equals(name, other.name);
        }

        @Override
        public String toString() {
            return name == null ? "<global>" : "'" + name + "'";
        }
    }

    static final class FunctionIdentifier {
        private final String name;
        final int minArgCount;
        private final Class<?>[] args;

        private FunctionIdentifier(String name, int minArgCount, Class<?>[] args) {
            this.name = name;
            this.minArgCount = minArgCount;
            this.args = args;
        }

        FunctionIdentifier(String name, Collection<Parameter<?>> parameters) {
            this.name = name;
            this.args = new Class<?>[parameters.size()];
            int required = 0;
            int index = 0;
            for (Parameter<?> parameter : parameters) {
                args[index++] = parameter.type();
                if (!parameter.isOptional()) {
                    required = index;
                }
            }
            this.minArgCount = required;
        }

        @Override
        public int hashCode() {
            int result = name.hashCode();
            result = 31 * result + Arrays.hashCode(args);
            return result;
        }

        @Override
        public boolean equals(Object object) {
            if (this == object) {
                return true;
            }
            if (!(object instanceof FunctionIdentifier other)) {
                return false;
            }
            return name.equals(other.name) && Arrays.equals(args, other.args);
        }
    }
}
