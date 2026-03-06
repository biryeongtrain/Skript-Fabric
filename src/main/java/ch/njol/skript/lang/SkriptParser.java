package ch.njol.skript.lang;

import java.util.Iterator;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxInfo;

public class SkriptParser {

    public static final int ALL_FLAGS = 0;

    private final String input;
    private final int flags;
    private final ParseContext context;

    public SkriptParser(String input, int flags, ParseContext context) {
        this.input = input;
        this.flags = flags;
        this.context = context;
    }

    public static class ParseResult {
        public String expr = "";
    }

    public static String notOfType(Class<?>[] types) {
        StringBuilder builder = new StringBuilder("not of type ");
        for (int i = 0; i < types.length; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(types[i].getSimpleName());
        }
        return builder.toString();
    }

    @SuppressWarnings("unchecked")
    public <T> @Nullable Expression<? extends T> parseExpression(Class<? extends T>[] returnTypes) {
        return null;
    }

    @SuppressWarnings("unchecked")
    public static <E extends SyntaxElement> @Nullable E parseStatic(
            String expr,
            Iterator<? extends SyntaxElementInfo<? extends E>> iterator,
            ParseContext context,
            @Nullable String defaultError
    ) {
        while (iterator.hasNext()) {
            SyntaxElementInfo<? extends E> info = iterator.next();
            try {
                E element = info.getElementClass().getDeclaredConstructor().newInstance();
                return element;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static <E extends SyntaxElement> @Nullable E parseModern(
            String expr,
            Iterator<? extends SyntaxInfo<? extends E>> iterator,
            ParseContext context,
            @Nullable String defaultError
    ) {
        while (iterator.hasNext()) {
            SyntaxInfo<? extends E> info = iterator.next();
            try {
                E element = info.type().getDeclaredConstructor().newInstance();
                return element;
            } catch (ReflectiveOperationException ignored) {
            }
        }
        return null;
    }
}
