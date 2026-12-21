package org.skriptlang.skript.registration;

import ch.njol.skript.lang.SyntaxElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.entry.EntryValidator;
import org.skriptlang.skript.lang.structure.Structure;

public class SyntaxRegistryService {

    private final Map<String, List<SyntaxInfo<?>>> syntaxesByKey = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public <I extends SyntaxInfo<?>> Iterable<I> syntaxes(String key) {
        return (Iterable<I>) syntaxesByKey.getOrDefault(key, List.of());
    }

    public <E extends SyntaxElement> void register(String key, SyntaxInfo<? extends E> info) {
        boolean valid = switch (key) {
            case SyntaxRegistry.STRUCTURE -> info instanceof SyntaxInfo.Structure<?>;
            case SyntaxRegistry.EVENT -> info instanceof SyntaxInfo.Structure<?>
                    && ch.njol.skript.lang.SkriptEvent.class.isAssignableFrom(info.type());
            case SyntaxRegistry.EXPRESSION -> info instanceof SyntaxInfo.Expression<?, ?>;
            default -> true;
        };
        if (!valid) {
            throw new IllegalArgumentException("Incompatible syntax info for " + key);
        }
        syntaxesByKey.compute(key, (ignored, current) -> {
            if (current == null) {
                return List.of(info);
            }
            // Insert after equal priorities to preserve registration order.
            int index = current.size();
            while (index > 0 && current.get(index - 1).priority().compareTo(info.priority()) > 0) {
                index--;
            }
            List<SyntaxInfo<?>> updated = new ArrayList<>(current);
            updated.add(index, info);
            return List.copyOf(updated);
        });
    }

    public <E extends SyntaxElement> void register(String key, Class<? extends E> syntaxClass, String... patterns) {
        if (SyntaxRegistry.EVENT.equals(key) && ch.njol.skript.lang.SkriptEvent.class.isAssignableFrom(syntaxClass)) {
            @SuppressWarnings("unchecked")
            Class<? extends Structure> eventType = (Class<? extends Structure>) syntaxClass;
            register(key, new SyntaxInfo.Structure<>(
                    eventType,
                    patterns,
                    syntaxClass.getName(),
                    null,
                    SyntaxInfo.Structure.NodeType.SECTION
            ));
            return;
        }
        @SuppressWarnings("unchecked")
        Class<E> type = (Class<E>) syntaxClass;
        register(key, new SyntaxInfo<>(type, patterns, syntaxClass.getName()));
    }

    public <E extends Structure> void registerStructure(
            Class<? extends E> structureClass,
            SyntaxInfo.Structure.NodeType nodeType,
            @Nullable EntryValidator entryValidator,
            String... patterns
    ) {
        @SuppressWarnings("unchecked")
        Class<E> type = (Class<E>) structureClass;
        SyntaxInfo.Structure<E> info = SyntaxInfo.Structure.<E>builder(type)
                .patterns(patterns)
                .originClassPath(structureClass.getName())
                .entryValidator(entryValidator)
                .nodeType(nodeType)
                .build();
        register(SyntaxRegistry.STRUCTURE, info);
    }

    public void clear(String key) {
        syntaxesByKey.remove(key);
    }

    public void clearAll() {
        syntaxesByKey.clear();
    }
}
