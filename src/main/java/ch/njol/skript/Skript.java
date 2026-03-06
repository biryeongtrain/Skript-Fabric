package ch.njol.skript;

import java.lang.reflect.Constructor;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.skriptlang.skript.lang.experiment.ExperimentRegistry;
import org.skriptlang.skript.registration.SyntaxRegistryService;

public class Skript implements SkriptAddon {

    private static final Logger LOGGER = LoggerFactory.getLogger("skript-fabric");
    private static final Skript INSTANCE = new Skript();
    private static volatile boolean acceptRegistrations = false;
    private static volatile boolean debug = false;

    private final SyntaxRegistryService syntaxRegistryService = new SyntaxRegistryService();
    private final ExperimentRegistry experimentRegistry = new ExperimentRegistry(this);
    private final Map<Class<?>, Object> registries = new ConcurrentHashMap<>();

    public static Skript instance() {
        return INSTANCE;
    }

    public static SkriptAddon getAddonInstance() {
        return INSTANCE;
    }

    public static void checkAcceptRegistrations() {
        // Intentionally permissive in compatibility mode.
    }

    public static boolean isAcceptRegistrations() {
        return acceptRegistrations;
    }

    public static void setAcceptRegistrations(boolean value) {
        acceptRegistrations = value;
    }

    public static void warning(String message) {
        LOGGER.warn(message);
    }

    public static void error(String message) {
        LOGGER.error(message);
    }

    public static void debug(String message) {
        LOGGER.debug(message);
    }

    public static boolean debug() {
        return debug;
    }

    public static void setDebug(boolean value) {
        debug = value;
    }

    public static ExperimentRegistry experiments() {
        return INSTANCE.experimentRegistry;
    }

    public SyntaxRegistryService syntaxRegistry() {
        return syntaxRegistryService;
    }

    @Override
    public String name() {
        return "Skript";
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T registry(Class<T> type) {
        return (T) registries.computeIfAbsent(type, this::newRegistryInstance);
    }

    private Object newRegistryInstance(Class<?> type) {
        try {
            Constructor<?> ctor = type.getDeclaredConstructor(Skript.class);
            ctor.setAccessible(true);
            return ctor.newInstance(this);
        } catch (ReflectiveOperationException ignored) {
        }
        try {
            Constructor<?> ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            return ctor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create registry: " + type.getName(), e);
        }
    }
}
