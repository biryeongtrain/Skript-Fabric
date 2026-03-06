package ch.njol.skript.lang.parser;

import ch.njol.skript.config.Node;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.script.Script;

public final class ParserInstance {

    private static final ThreadLocal<ParserInstance> LOCAL = ThreadLocal.withInitial(ParserInstance::new);
    private static final Map<Class<? extends Data>, Function<ParserInstance, ? extends Data>> DATA_FACTORIES = new ConcurrentHashMap<>();

    public abstract static class Data {

        private final ParserInstance parserInstance;

        protected Data(ParserInstance parserInstance) {
            this.parserInstance = parserInstance;
        }

        public ParserInstance parser() {
            return parserInstance;
        }
    }

    private final Map<Class<? extends Data>, Data> data = new ConcurrentHashMap<>();
    private @Nullable Script currentScript;
    private @Nullable Node node;

    public static ParserInstance get() {
        return LOCAL.get();
    }

    public static <T extends Data> void registerData(Class<T> type, Function<ParserInstance, T> factory) {
        DATA_FACTORIES.put(type, factory);
    }

    @SuppressWarnings("unchecked")
    public <T extends Data> T getData(Class<T> type) {
        Data value = data.computeIfAbsent(type, key -> {
            Function<ParserInstance, ? extends Data> factory = DATA_FACTORIES.get(type);
            if (factory != null) {
                return factory.apply(this);
            }
            try {
                return type.getDeclaredConstructor(ParserInstance.class).newInstance(this);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("No parser data factory for " + type.getName(), e);
            }
        });
        return (T) value;
    }

    public boolean isActive() {
        return currentScript != null;
    }

    public @Nullable Script getCurrentScript() {
        return currentScript;
    }

    public void setCurrentScript(@Nullable Script currentScript) {
        this.currentScript = currentScript;
    }

    public @Nullable Node getNode() {
        return node;
    }

    public void setNode(@Nullable Node node) {
        this.node = node;
    }
}
