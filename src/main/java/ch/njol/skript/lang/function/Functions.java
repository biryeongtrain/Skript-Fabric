package ch.njol.skript.lang.function;

import ch.njol.skript.Skript;
import ch.njol.skript.SkriptAPIException;
import com.google.common.collect.LinkedHashMultimap;
import com.google.common.collect.SetMultimap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Static function utilities and global namespace access.
 */
public abstract class Functions {

    private Functions() {
    }

    public static @Nullable Function<?> currentFunction = null;

    private static final Map<Namespace.Key, Namespace> namespaces = new HashMap<>();
    private static final Namespace javaNamespace;
    private static final SetMultimap<String, Namespace> globalFunctions = LinkedHashMultimap.create();
    private static final Collection<FunctionReference<?>> toValidate = new ArrayList<>();

    public static boolean callFunctionEvents = false;

    static {
        javaNamespace = new Namespace();
        namespaces.put(new Namespace.Key(Namespace.Origin.JAVA, "unknown"), javaNamespace);
    }

    public static final String functionNamePattern = "[\\p{IsAlphabetic}_][\\p{IsAlphabetic}\\d_]*";

    public static Function<?> register(Function<?> function) {
        Skript.checkAcceptRegistrations();
        String name = function.getName();
        if (!name.matches(functionNamePattern)) {
            throw new SkriptAPIException("Invalid function name '" + name + "'");
        }
        Signature<?> signature = function.getSignature();
        FunctionRegistry registry = FunctionRegistry.getRegistry();
        if (registry.isDeclared(signature)) {
            throw new SkriptAPIException("Function overload already registered: " + signature);
        }
        registry.register(null, function);
        javaNamespace.addFunction(function);
        globalFunctions.put(name, javaNamespace);
        return function;
    }

    public static @Nullable Signature<?> registerSignature(Signature<?> signature) {
        FunctionRegistry registry = FunctionRegistry.getRegistry();
        if (registry.isDeclared(signature)) {
            return null;
        }
        registry.register(signature.isLocal() ? signature.namespace() : null, signature);
        Namespace.Key namespaceKey = new Namespace.Key(Namespace.Origin.SCRIPT, signature.namespace());
        Namespace namespace = namespaces.computeIfAbsent(namespaceKey, ignored -> new Namespace());
        namespace.addSignature(signature);
        if (!signature.isLocal()) {
            globalFunctions.put(signature.getName(), namespace);
        }
        return signature;
    }

    public static @Nullable Function<?> getGlobalFunction(String name) {
        for (Namespace namespace : globalFunctions.get(name)) {
            Function<?> function = namespace.getFunction(name, false);
            if (function != null) {
                return function;
            }
        }
        return null;
    }

    public static @Nullable Signature<?> getGlobalSignature(String name) {
        for (Namespace namespace : globalFunctions.get(name)) {
            Signature<?> signature = namespace.getSignature(name, false);
            if (signature != null) {
                return signature;
            }
        }
        return null;
    }

    public static @Nullable Function<?> getLocalFunction(String name, String script) {
        Namespace namespace = getScriptNamespace(script);
        if (namespace == null) {
            return null;
        }
        return namespace.getFunction(name);
    }

    public static @Nullable Signature<?> getLocalSignature(String name, String script) {
        Namespace namespace = getScriptNamespace(script);
        if (namespace == null) {
            return null;
        }
        return namespace.getSignature(name);
    }

    public static @Nullable Function<?> getFunction(String name, @Nullable String script) {
        if (script != null) {
            Function<?> local = getLocalFunction(name, script);
            if (local != null) {
                return local;
            }
        }
        return getGlobalFunction(name);
    }

    public static @Nullable Signature<?> getSignature(String name, @Nullable String script) {
        if (script != null) {
            Signature<?> local = getLocalSignature(name, script);
            if (local != null) {
                return local;
            }
        }
        return getGlobalSignature(name);
    }

    public static @Nullable Namespace getScriptNamespace(String script) {
        return namespaces.get(new Namespace.Key(Namespace.Origin.SCRIPT, script));
    }

    public static boolean unregisterSignature(Signature<?> signature) {
        FunctionRegistry.getRegistry().remove(signature);
        Namespace namespace = getScriptNamespace(signature.namespace());
        if (namespace != null && namespace.removeSignature(signature)) {
            if (namespace.isEmpty()) {
                namespaces.remove(new Namespace.Key(Namespace.Origin.SCRIPT, signature.namespace()));
            }
        } else if (javaNamespace.removeSignature(signature)) {
            namespace = javaNamespace;
        } else {
            return false;
        }
        if (!signature.isLocal() && namespace.getSignature(signature.getName(), false) == null) {
            globalFunctions.remove(signature.getName(), namespace);
        }
        return true;
    }

    public static int clearFunctions(String script) {
        Namespace namespace = namespaces.remove(new Namespace.Key(Namespace.Origin.SCRIPT, script));
        List<Signature<?>> removed = FunctionRegistry.getRegistry().removeScript(script);
        if (namespace != null) {
            globalFunctions.values().removeIf(candidate -> candidate == namespace);
            namespace.clear();
        }
        for (Signature<?> signature : removed) {
            if (javaNamespace.removeSignature(signature) && javaNamespace.getSignature(signature.getName(), false) == null) {
                globalFunctions.remove(signature.getName(), javaNamespace);
            }
        }
        for (Signature<?> signature : removed) {
            queueCalls(signature, script);
        }
        return removed.size();
    }

    public static void unregisterFunction(Signature<?> signature) {
        unregisterSignature(signature);
        queueCalls(signature, null);
    }

    private static void queueCalls(Signature<?> signature, @Nullable String unloadingScript) {
        for (Object call : signature.calls()) {
            if (call instanceof FunctionReference<?> reference
                    && (unloadingScript == null || !unloadingScript.equals(reference.namespace()))) {
                toValidate.add(reference);
            }
        }
    }

    public static void validateFunctions() {
        for (FunctionReference<?> reference : toValidate) {
            reference.validate();
        }
        toValidate.clear();
    }

    public static Collection<Function<?>> getFunctions() {
        return javaNamespace.getFunctions();
    }

    public static void clear() {
        namespaces.clear();
        globalFunctions.clear();
        toValidate.clear();
        javaNamespace.clear();
        FunctionRegistry.getRegistry().clear();
        namespaces.put(new Namespace.Key(Namespace.Origin.JAVA, "unknown"), javaNamespace);
    }
}
