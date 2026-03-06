package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.function.FunctionReference;
import ch.njol.util.Kleenean;
import java.util.Iterator;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.registration.SyntaxInfo;

public class SkriptParser {

    public static final int PARSE_EXPRESSIONS = 1 << 0;
    public static final int PARSE_LITERALS = 1 << 1;
    public static final int ALL_FLAGS = PARSE_EXPRESSIONS | PARSE_LITERALS;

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

    public static class ExprInfo {
        public int flagMask = ALL_FLAGS;
        public boolean[] isPlural = new boolean[0];
        public int time;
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

    public @Nullable FunctionReference<?> parseFunctionReference() {
        String script = null;
        var currentScript = ch.njol.skript.lang.parser.ParserInstance.get().getCurrentScript();
        if (currentScript != null && currentScript.getConfig() != null) {
            script = currentScript.getConfig().getFileName();
        }
        return FunctionReference.parse(input, script, null);
    }

    @SuppressWarnings("unchecked")
    public static <E extends SyntaxElement> @Nullable E parseStatic(
            String expr,
            Iterator<? extends SyntaxElementInfo<? extends E>> iterator,
            ParseContext context,
            @Nullable String defaultError
    ) {
        String input = expr == null ? "" : expr.trim();
        while (iterator.hasNext()) {
            SyntaxElementInfo<? extends E> info = iterator.next();
            int matchedPattern = matchPattern(input, info.getPatterns());
            if (matchedPattern < 0) {
                continue;
            }
            E element = instantiate(info.getElementClass());
            if (element == null) {
                continue;
            }
            ParseResult parseResult = new ParseResult();
            parseResult.expr = input;
            if (element.init(new Expression<?>[0], matchedPattern, Kleenean.FALSE, parseResult)) {
                return element;
            }
        }
        if (defaultError != null && !defaultError.isBlank()) {
            Skript.error(defaultError);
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
        String input = expr == null ? "" : expr.trim();
        while (iterator.hasNext()) {
            SyntaxInfo<? extends E> info = iterator.next();
            int matchedPattern = matchPattern(input, info.patterns());
            if (matchedPattern < 0) {
                continue;
            }
            E element = instantiate(info.type());
            if (element == null) {
                continue;
            }
            ParseResult parseResult = new ParseResult();
            parseResult.expr = input;
            if (element.init(new Expression<?>[0], matchedPattern, Kleenean.FALSE, parseResult)) {
                return element;
            }
        }
        if (defaultError != null && !defaultError.isBlank()) {
            Skript.error(defaultError);
        }
        return null;
    }

    private static <E extends SyntaxElement> @Nullable E instantiate(Class<? extends E> type) {
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static int matchPattern(String expr, String[] patterns) {
        if (patterns == null || patterns.length == 0) {
            return 0;
        }
        for (int i = 0; i < patterns.length; i++) {
            if (matches(expr, patterns[i])) {
                return i;
            }
        }
        return -1;
    }

    private static boolean matches(String expr, String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return false;
        }
        String regex = compilePattern(pattern);
        if (regex.isEmpty()) {
            return false;
        }
        return Pattern.compile("^" + regex + "$", Pattern.CASE_INSENSITIVE)
                .matcher(normalizeWhitespace(expr))
                .matches();
    }

    private static String compilePattern(String pattern) {
        String normalizedPattern = normalizePattern(pattern);
        StringBuilder regex = new StringBuilder();

        boolean inExpression = false;
        int optionalDepth = 0;
        for (int i = 0; i < normalizedPattern.length(); i++) {
            char ch = normalizedPattern.charAt(i);
            if (inExpression) {
                if (ch == '%') {
                    regex.append("(.+?)");
                    inExpression = false;
                }
                continue;
            }
            if (ch == '%') {
                inExpression = true;
                continue;
            }
            if (Character.isWhitespace(ch)) {
                regex.append("\\s+");
                while (i + 1 < normalizedPattern.length() && Character.isWhitespace(normalizedPattern.charAt(i + 1))) {
                    i++;
                }
                continue;
            }
            if (ch == '[') {
                regex.append("(?:");
                optionalDepth++;
                continue;
            }
            if (ch == ']') {
                if (optionalDepth > 0) {
                    regex.append(")?");
                    optionalDepth--;
                }
                continue;
            }
            if (ch == '(' || ch == ')' || ch == '|') {
                regex.append(ch);
                continue;
            }
            regex.append(Pattern.quote(String.valueOf(ch)));
        }
        while (optionalDepth-- > 0) {
            regex.append(")?");
        }
        if (inExpression) {
            return "";
        }
        return regex.toString();
    }

    private static String normalizePattern(String pattern) {
        String normalized = normalizeWhitespace(pattern.trim());
        normalized = normalized.replaceAll("\\d+¦", "");
        normalized = normalized.replaceAll("\\[([^\\]]+)]\\s+", "[$1 ]");
        normalized = normalized.replaceAll("([\\p{L}]+)/(\\p{L}+)", "($1|$2)");
        return normalized;
    }

    private static String normalizeWhitespace(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.trim().replaceAll("\\s+", " ");
    }
}
