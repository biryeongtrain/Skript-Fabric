package ch.njol.skript.lang.function;

import ch.njol.skript.Skript;
import ch.njol.skript.SkriptAPIException;
import java.util.HashMap;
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
    private static final Map<String, Namespace> globalFunctions = new HashMap<>();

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
        javaNamespace.addSignature(function.getSignature());
        javaNamespace.addFunction(function);
        globalFunctions.put(name, javaNamespace);
        FunctionRegistry.getRegistry().register(null, function);
        return function;
    }

    public static @Nullable Signature<?> registerSignature(Signature<?> signature) {
        Namespace.Key namespaceKey = new Namespace.Key(Namespace.Origin.SCRIPT, signature.namespace());
        Namespace namespace = namespaces.computeIfAbsent(namespaceKey, ignored -> new Namespace());

        if (namespace.getSignature(signature.getName(), signature.isLocal()) != null) {
            return null;
        }
        namespace.addSignature(signature);
        if (!signature.isLocal()) {
            globalFunctions.put(signature.getName(), namespace);
        }
        FunctionRegistry registry = FunctionRegistry.getRegistry();
        if (signature.isLocal()) {
            registry.register(signature.namespace(), signature);
        } else {
            registry.register(null, signature);
        }
        return signature;
    }

    public static @Nullable Function<?> getGlobalFunction(String name) {
        Namespace namespace = globalFunctions.get(name);
        if (namespace == null) {
            return null;
        }
        return namespace.getFunction(name, false);
    }

    public static @Nullable Signature<?> getGlobalSignature(String name) {
        Namespace namespace = globalFunctions.get(name);
        if (namespace == null) {
            return null;
        }
        return namespace.getSignature(name, false);
    }

    public static @Nullable Function<?> getLocalFunction(String name, String script) {
        Namespace namespace = getScriptNamespace(script);
        if (namespace == null) {
            return null;
        }
        return namespace.getFunction(name, true);
    }

    public static @Nullable Signature<?> getLocalSignature(String name, String script) {
        Namespace namespace = getScriptNamespace(script);
        if (namespace == null) {
            return null;
        }
        return namespace.getSignature(name, true);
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
        Namespace namespace = signature.isLocal()
                ? getScriptNamespace(signature.namespace())
                : globalFunctions.get(signature.getName());
        if (namespace == null) {
            return false;
        }
        return namespace.removeSignature(signature);
    }

    public static void clear() {
        namespaces.clear();
        globalFunctions.clear();
        javaNamespace.signatures.clear();
        javaNamespace.functions.clear();
        FunctionRegistry.getRegistry().clear();
        namespaces.put(new Namespace.Key(Namespace.Origin.JAVA, "unknown"), javaNamespace);
    }
}
