package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.lang.function.ExprFunctionCall;
import ch.njol.skript.lang.function.FunctionReference;
import ch.njol.skript.lang.function.Functions;
import ch.njol.skript.lang.parser.ParseStackOverflowException;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.skript.lang.parser.ParsingStack;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.registrations.Classes;
import ch.njol.util.Kleenean;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

public class SkriptParser {

    public static final int PARSE_EXPRESSIONS = 1 << 0;
    public static final int PARSE_LITERALS = 1 << 1;
    public static final int ALL_FLAGS = PARSE_EXPRESSIONS | PARSE_LITERALS;

    private final String input;
    private final int flags;
    private final ParseContext context;

    public SkriptParser(String input, int flags, ParseContext context) {
        this.input = input == null ? "" : input.trim();
        this.flags = flags;
        this.context = context;
    }

    public static class ParseResult {
        public String expr = "";
        public Expression<?>[] exprs = new Expression<?>[0];
        public int mark;
        public final List<Integer> marks = new ArrayList<>();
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

    public <T> @Nullable Expression<? extends T> parseExpression(Class<? extends T>[] returnTypes) {
        return parseExpression(returnTypes, false);
    }

    @SuppressWarnings("unchecked")
    private <T> @Nullable Expression<? extends T> parseExpression(Class<? extends T>[] returnTypes, boolean placeholder) {
        if (input.isEmpty() || returnTypes == null || returnTypes.length == 0) {
            return null;
        }
        if ((flags & PARSE_EXPRESSIONS) != 0) {
            FunctionReference<? extends T> reference = parseFunctionReference(returnTypes);
            if (reference != null && reference.validateFunction(true)) {
                return new ExprFunctionCall<>(reference, returnTypes);
            }
            Expression<?> registered = parseRegisteredExpression(returnTypes);
            if (registered != null) {
                return (Expression<? extends T>) registered;
            }
        }
        if ((flags & PARSE_LITERALS) != 0) {
            for (Class<? extends T> type : returnTypes) {
                Object literal = parseLiteralForType(input, type);
                // Only an explicit %object(s)% slot accepts arbitrary bare text.
                // InputSource also asks for Object, but must reject unknown expressions.
                if (literal == null && placeholder && type == Object.class) {
                    literal = parseLiteralForType(input, String.class);
                }
                if (literal != null) {
                    return new SimpleLiteral<>((T) literal, false);
                }
            }
        }
        return null;
    }

    // Guard only re-entry of the same pattern on the same text. Shorter nested operands
    // and other patterns of the same syntax must still be tried.
    private record ExpressionAttempt(SyntaxInfo<?> info, int index, String input) implements AutoCloseable {
        private static final ThreadLocal<Set<ExpressionAttempt>> ACTIVE = ThreadLocal.withInitial(HashSet::new);

        static @Nullable ExpressionAttempt enter(SyntaxInfo<?> info, int index, String input) {
            ExpressionAttempt attempt = new ExpressionAttempt(info, index, input);
            return ACTIVE.get().add(attempt) ? attempt : null;
        }

        @Override
        public void close() {
            Set<ExpressionAttempt> active = ACTIVE.get();
            active.remove(this);
            if (active.isEmpty()) {
                ACTIVE.remove();
            }
        }
    }

    private @Nullable Expression<?> parseRegisteredExpression(Class<?>[] returnTypes) {
        var syntaxes = Skript.instance().syntaxRegistry().<SyntaxInfo<? extends Expression<?>>>syntaxes(SyntaxRegistry.EXPRESSION);
        for (var info : syntaxes) {
            if (info instanceof SyntaxInfo.Expression<?, ?> typed && !accepts(returnTypes, typed.returnType())) {
                continue;
            }
            for (int index = 0; index < info.patterns().length; index++) {
                try (var attempt = ExpressionAttempt.enter(info, index, input)) {
                    if (attempt == null) {
                        continue;
                    }
                    Expression<?> expression = parsePattern(info, index);
                    if (expression != null && accepts(returnTypes, expression.getReturnType())
                            && (!(expression instanceof Literal<?>) || (flags & PARSE_LITERALS) != 0)) {
                        return expression;
                    }
                }
            }
        }
        return null;
    }

    private static boolean accepts(Class<?>[] types, Class<?> candidate) {
        for (Class<?> type : types) {
            if (type.isAssignableFrom(candidate)) {
                return true;
            }
        }
        return false;
    }

    public @Nullable FunctionReference<?> parseFunctionReference() {
        return parseFunctionReference(null);
    }

    @SuppressWarnings("unchecked")
    private <T> @Nullable FunctionReference<? extends T> parseFunctionReference(@Nullable Class<? extends T>[] returnTypes) {
        return (FunctionReference<? extends T>) FunctionReference.parse(input, currentScriptName(), returnTypes);
    }

    private static @Nullable String currentScriptName() {
        var currentScript = ParserInstance.get().getCurrentScript();
        if (currentScript != null && currentScript.getConfig() != null) {
            return currentScript.getConfig().getFileName();
        }
        return null;
    }

    public static <E extends SyntaxElement> @Nullable E parseStatic(
            String expr,
            Iterator<? extends SyntaxElementInfo<? extends E>> iterator,
            ParseContext context,
            @Nullable String defaultError
    ) {
        SkriptParser parser = new SkriptParser(expr, PARSE_LITERALS, context);
        while (iterator.hasNext()) {
            SyntaxElementInfo<? extends E> legacy = iterator.next();
            SyntaxInfo<? extends E> info = new SyntaxInfo<>(legacy.getElementClass(), legacy.getPatterns(), legacy.getOriginClassPath());
            E parsed = parser.parseInfo(info, null);
            if (parsed != null) {
                return parsed;
            }
        }
        reportFailure(defaultError);
        return null;
    }

    public static <E extends SyntaxElement> @Nullable E parseModern(
            String expr,
            Iterator<? extends SyntaxInfo<? extends E>> iterator,
            ParseContext context,
            @Nullable String defaultError
    ) {
        return parseModern(expr, iterator, context, defaultError, ALL_FLAGS);
    }

    static <E extends SyntaxElement> @Nullable E parseModern(
            String expr, Iterator<? extends SyntaxInfo<? extends E>> iterator, ParseContext context,
            @Nullable String defaultError, int flags
    ) {
        return new SkriptParser(expr, flags, context).parse(iterator, defaultError, null);
    }

    static <E extends SyntaxElement> @Nullable E parseWithSection(
            String input, Iterator<? extends SyntaxInfo<? extends E>> iterator, @Nullable SectionNode node,
            @Nullable List<TriggerItem> items, @Nullable String defaultError
    ) {
        Section.SectionContext section = ParserInstance.get().getData(Section.SectionContext.class);
        SkriptParser parser = new SkriptParser(input, ALL_FLAGS, ParseContext.DEFAULT);
        return section.modify(node, items, () -> parser.parse(iterator, defaultError, section));
    }

    private <E extends SyntaxElement> @Nullable E parse(
            Iterator<? extends SyntaxInfo<? extends E>> iterator, @Nullable String defaultError,
            @Nullable Section.SectionContext section
    ) {
        while (iterator.hasNext()) {
            E parsed = parseInfo(iterator.next(), section);
            if (parsed != null) {
                return parsed;
            }
        }
        reportFailure(defaultError);
        return null;
    }

    private static void reportFailure(@Nullable String message) {
        if (message != null && !message.isBlank()) {
            Skript.error(message);
        }
    }

    private <E extends SyntaxElement> @Nullable E parseInfo(SyntaxInfo<? extends E> info, @Nullable Section.SectionContext section) {
        String[] patterns = info.patterns();
        for (int i = 0; patterns != null && i < patterns.length; i++) {
            if (section != null) {
                // A failed candidate must not grant ownership to the next candidate.
                section.owner = null;
                section.ownerErrorRepresentation = null;
            }
            E element = parsePattern(info, i);
            if (element != null && (section == null || section.sectionNode == null || section.claimed())) {
                return element;
            }
        }
        return null;
    }

    private <E extends SyntaxElement> @Nullable E parsePattern(SyntaxInfo<? extends E> info, int index) {
        ParserInstance parser = ParserInstance.get();
        ParsingStack stack = parser.getParsingStack();
        ParsingStack.Element frame = new ParsingStack.Element(info, index);
        ParseResult result;
        E element;
        stack.push(frame);
        try {
            result = match(info.patterns()[index]);
            if (result == null) {
                return null;
            }
            element = instantiate(info.type());
        } catch (StackOverflowError error) {
            throw new ParseStackOverflowException(error, new ParsingStack(stack));
        } finally {
            ParsingStack.Element popped = stack.pop();
            assert popped == frame;
        }
        if (element == null) {
            return null;
        }
        try {
            if (element instanceof EventRestrictedSyntax restricted && !parser.isCurrentEvent(restricted.supportedEvents())) {
                return null;
            }
            return element.init(result.exprs, index, Kleenean.FALSE, result) ? element : null;
        } catch (StackOverflowError error) {
            ParsingStack snapshot = new ParsingStack(stack);
            snapshot.push(frame);
            throw new ParseStackOverflowException(error, snapshot);
        }
    }

    private static <E extends SyntaxElement> @Nullable E instantiate(Class<? extends E> type) {
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            Skript.error("Constructor of " + type.getName() + " failed: " + cause);
        } catch (ReflectiveOperationException failure) {
            Skript.error("Cannot instantiate " + type.getName() + ": " + failure);
        }
        return null;
    }

    private static final Pattern ALTERNATIVES = Pattern.compile("%[^%]*%|\\p{L}+(?:/\\p{L}+)+");
    private static final Pattern TOKEN = Pattern.compile("%([^%]*)%|(\\d+)[:¦]|\\s+|[\\[\\]()|%]|[^\\[\\]()|%\\s\\d]+|\\d+");
    // An omitted optional can leave a separator at either edge or next to another separator.
    private static final String SPACE = "(?>\\s+|\\A|\\z|(?<=\\s))";

    private static String normalizePattern(String pattern) {
        return ALTERNATIVES.matcher(pattern.trim()).replaceAll(match -> {
            String token = match.group();
            return Matcher.quoteReplacement(token.startsWith("%") ? token : "(" + token.replace('/', '|') + ")");
        });
    }

    private record Placeholder(String names, int flags, boolean nullable) {
        static Placeholder of(String declaration) {
            String remaining = declaration.trim().toLowerCase(Locale.ROOT);
            int mask = ALL_FLAGS;
            boolean nullable = false;
            int i = 0;
            while (i < remaining.length() && "-*~".indexOf(remaining.charAt(i)) >= 0) {
                switch (remaining.charAt(i++)) {
                    case '-' -> nullable = true;
                    case '*' -> mask &= PARSE_LITERALS;
                    case '~' -> mask &= PARSE_EXPRESSIONS;
                }
            }
            return new Placeholder(remaining.substring(i).trim(), mask, nullable);
        }
    }

    // The regex is the fast path and a prefilter for the scanner. Only placeholders
    // have capture groups. The steps retain branch targets and zero-width marks.
    private sealed interface Step {}
    private record Text(Pattern pattern) implements Step {}
    private record Capture(int slot) implements Step {}
    private record Span(int start, int end) {}
    private record Mark(int value) implements Step {}
    private record Branch(int alternative) implements Step {}
    private record Jump(int target) implements Step {}

    private record CompiledPattern(Pattern regex, List<Placeholder> placeholders, List<Step> steps, boolean needsScan) {}

    private static @Nullable CompiledPattern compilePattern(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            return null;
        }
        PatternCompiler compiler = new PatternCompiler(normalizePattern(pattern));
        if (!compiler.group("")) {
            return null;
        }
        return new CompiledPattern(Pattern.compile(compiler.regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL),
                compiler.placeholders, compiler.steps, compiler.needsScan);
    }

    private static final class PatternCompiler {
        private final Matcher tokens;
        private final StringBuilder regex = new StringBuilder();
        private final List<Placeholder> placeholders = new ArrayList<>();
        private final List<Step> steps = new ArrayList<>();
        private boolean needsScan;

        PatternCompiler(String pattern) {
            tokens = TOKEN.matcher(pattern);
        }

        boolean group(String closing) {
            boolean optional = closing.equals("]");
            regex.append("(?:");
            int firstSlot = placeholders.size();
            int skip = optional ? branch() : -1;
            List<Integer> exits = new ArrayList<>();
            int choice = branch();
            while (tokens.find()) {
                String token = tokens.group();
                if (tokens.group(1) != null) {
                    Placeholder placeholder = Placeholder.of(tokens.group(1));
                    if (placeholder.names.isBlank() || placeholder.flags == 0) {
                        return false;
                    }
                    steps.add(new Capture(placeholders.size()));
                    placeholders.add(placeholder);
                    regex.append(placeholder.nullable ? "(.+?)?" : "(.+?)");
                } else if (tokens.group(2) != null) {
                    try {
                        steps.add(new Mark(Integer.parseInt(tokens.group(2))));
                    } catch (NumberFormatException invalid) {
                        return false;
                    }
                    needsScan = true;
                } else if (token.equals("[") || token.equals("(")) {
                    if (!group(token.equals("[") ? "]" : ")")) {
                        return false;
                    }
                } else if (token.equals("|")) {
                    regex.append('|');
                    exits.add(steps.size());
                    steps.add(new Jump(0));
                    steps.set(choice, new Branch(steps.size()));
                    choice = branch();
                } else if (token.equals("]") || token.equals(")")) {
                    if (!token.equals(closing)) {
                        return false;
                    }
                    break;
                } else if (token.equals("%")) {
                    return false;
                } else {
                    String literal = token.isBlank() ? SPACE : Pattern.quote(token);
                    regex.append(literal);
                    steps.add(new Text(Pattern.compile(literal, Pattern.CASE_INSENSITIVE)));
                }
            }
            if (!closing.isEmpty() && !tokens.hasMatch()) {
                return false;
            }
            regex.append(optional ? ")?" : ")");
            if (optional) {
                steps.set(skip, new Branch(steps.size()));
            }
            if (!exits.isEmpty() && placeholders.size() > firstSlot) {
                // Two branches may match identical text but require different conversions.
                needsScan = true;
            }
            for (int exit : exits) {
                steps.set(exit, new Jump(steps.size()));
            }
            return true;
        }

        private int branch() {
            steps.add(new Branch(0));
            return steps.size() - 1;
        }
    }

    private @Nullable ParseResult match(String pattern) {
        CompiledPattern compiled = compilePattern(pattern);
        if (compiled == null) {
            return null;
        }
        Matcher matcher = compiled.regex.matcher(input);
        if (!matcher.matches()) {
            return null;
        }
        Span[] captures = new Span[compiled.placeholders.size()];
        if (!compiled.needsScan && (captures.length == 0 || (input.indexOf('"') < 0 && input.indexOf('(') < 0))) {
            for (int i = 0; i < captures.length; i++) {
                if (matcher.start(i + 1) >= 0) {
                    captures[i] = new Span(matcher.start(i + 1), matcher.end(i + 1));
                }
            }
            return convert(compiled, captures, List.of());
        }
        return scan(compiled, 0, 0, captures, new ArrayList<>());
    }

    private @Nullable ParseResult scan(CompiledPattern compiled, int step, int offset, Span[] captures, List<Integer> marks) {
        int previousMarks = marks.size();
        try {
            while (step < compiled.steps.size()) {
                switch (compiled.steps.get(step++)) {
                    case Jump jump -> step = jump.target;
                    case Branch branch -> {
                        if (branch.alternative > 0) {
                            ParseResult result = scan(compiled, step, offset, captures, marks);
                            if (result != null) {
                                return result;
                            }
                            step = branch.alternative;
                        }
                    }
                    case Mark mark -> marks.add(mark.value);
                    case Text text -> {
                        Matcher matcher = text.pattern.matcher(input).region(offset, input.length())
                                .useAnchoringBounds(false).useTransparentBounds(true);
                        if (!matcher.lookingAt()) {
                            return null;
                        }
                        offset = matcher.end();
                    }
                    case Capture capture -> {
                        ParseResult result = scanCapture(compiled, step, offset, capture.slot, captures, marks);
                        if (result != null) {
                            return result;
                        }
                        if (!compiled.placeholders.get(capture.slot).nullable) {
                            return null;
                        }
                    }
                }
            }
            return offset == input.length() ? convert(compiled, captures, marks) : null;
        } finally {
            while (marks.size() > previousMarks) {
                marks.removeLast();
            }
        }
    }

    // Try only top-level boundaries. Keep offsets while backtracking so a long
    // quoted operand does not allocate a copy of every candidate prefix.
    private @Nullable ParseResult scanCapture(
            CompiledPattern compiled, int step, int offset, int slot, Span[] captures, List<Integer> marks
    ) {
        int depth = 0;
        boolean quoted = false;
        for (int i = offset; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (quoted && ch == '\\' && i + 1 < input.length()) {
                i++;
                continue;
            }
            if (ch == '"') {
                quoted = !quoted;
            } else if (!quoted && ch == '(') {
                depth++;
            } else if (!quoted && ch == ')' && depth > 0) {
                depth--;
            }
            if (quoted || depth != 0 || (step == compiled.steps.size() && i + 1 < input.length())) {
                continue;
            }
            captures[slot] = new Span(offset, i + 1);
            ParseResult result = scan(compiled, step, i + 1, captures, marks);
            captures[slot] = null;
            if (result != null) {
                return result;
            }
        }
        return null;
    }

    private @Nullable ParseResult convert(CompiledPattern compiled, Span[] captures, List<Integer> marks) {
        ParseResult result = new ParseResult();
        result.expr = input;
        result.exprs = new Expression<?>[captures.length];
        for (int i = 0; i < captures.length; i++) {
            // Mandatory captures use .+?; null can only come from an inactive branch or nullable slot.
            if (captures[i] == null) {
                continue;
            }
            String text = input.substring(captures[i].start, captures[i].end).trim();
            Placeholder placeholder = compiled.placeholders.get(i);
            int mask = flags & placeholder.flags;
            if (text.isEmpty() || mask == 0) {
                return null;
            }
            Class<?>[] types = resolvePlaceholderTypes(placeholder.names, text);
            if (types == null) {
                return null;
            }
            SkriptParser operand = new SkriptParser(text, mask, context);
            Expression<?> expression = operand.parseExpression(types, true);
            if (expression == null) {
                return null;
            }
            result.exprs[i] = expression;
        }
        for (int mark : marks) {
            result.mark ^= mark;
            result.marks.add(mark);
        }
        return result;
    }

    private @Nullable Class<?>[] resolvePlaceholderTypes(String declaration, String text) {
        String[] names = declaration.split("/", -1);
        Class<?>[] types = new Class<?>[names.length];
        for (int i = 0; i < names.length; i++) {
            String name = names[i].trim();
            Class<?> type = coreType(name);
            if (type == null) {
                type = registeredType(name, text);
            }
            if (type == null) {
                return null;
            }
            types[i] = type;
        }
        return types;
    }

    private static @Nullable Class<?> coreType(String name) {
        return switch (name.endsWith("s") ? name.substring(0, name.length() - 1) : name) {
            case "object" -> Object.class;
            case "string", "text" -> String.class;
            case "integer", "int" -> Integer.class;
            case "long" -> Long.class;
            case "number" -> Number.class;
            case "double", "decimal" -> Double.class;
            case "boolean", "bool" -> Boolean.class;
            case "classinfo" -> ClassInfo.class;
            case "enchantment" -> Enchantment.class;
            case "enchantmenttype" -> EnchantmentType.class;
            case "itemstack" -> ItemStack.class;
            default -> null;
        };
    }

    private @Nullable Class<?> registeredType(String name, String text) {
        // This version of Classes exposes matching ClassInfos, not a code-name index.
        // getPatternInfos always invokes DEFAULT parsers, so never use it for other contexts.
        if (context == ParseContext.DEFAULT) {
            List<ClassInfo<?>> infos = Classes.getPatternInfos(text);
            if (infos != null) {
                for (ClassInfo<?> info : infos) {
                    if (typeNameMatches(info.getC(), name)) {
                        return info.getC();
                    }
                }
            }
        } else {
            Object value = Classes.parse(text, Object.class, context);
            if (value != null && typeNameMatches(value.getClass(), name)) {
                return value.getClass();
            }
        }
        for (SyntaxInfo<?> info : Skript.instance().syntaxRegistry().syntaxes(SyntaxRegistry.EXPRESSION)) {
            if (info instanceof SyntaxInfo.Expression<?, ?> expression && typeNameMatches(expression.returnType(), name)) {
                return expression.returnType();
            }
        }
        return null;
    }

    private static boolean typeNameMatches(Class<?> type, String name) {
        String simple = type.getSimpleName();
        return simple.equalsIgnoreCase(name) || (simple + "s").equalsIgnoreCase(name);
    }

    private boolean matchesExpressionSyntax() {
        for (SyntaxInfo<?> info : Skript.instance().syntaxRegistry().syntaxes(SyntaxRegistry.EXPRESSION)) {
            if (Literal.class.isAssignableFrom(info.type())) {
                continue;
            }
            for (int index = 0; index < info.patterns().length; index++) {
                // Check the operands too: "slot blue" is still a valid bare string
                // when the only registered expression is "slot %integer%".
                try (var attempt = ExpressionAttempt.enter(info, index, input)) {
                    if (attempt != null && match(info.patterns()[index]) != null) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private @Nullable Object parseLiteralForType(String text, Class<?> type) {
        boolean quoted = text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"");
        if ((type == String.class || type == Object.class) && quoted) {
            return text.substring(1, text.length() - 1);
        }
        if (type == String.class) {
            // Don't turn a known call or expression into bare text simply because
            // the slot forbids evaluating it. Quoted strings were handled above.
            int open = text.indexOf('(');
            if (open > 0 && text.endsWith(")")
                    && Functions.getSignature(text.substring(0, open).trim(), currentScriptName()) != null) {
                return null;
            }
            return (flags & PARSE_EXPRESSIONS) == 0 && matchesExpressionSyntax() ? null : text;
        }
        Object parsed = Classes.parse(text, type, context);
        if (parsed != null) {
            return parsed;
        }
        if (type == ClassInfo.class) {
            Class<?> described = coreType(text.toLowerCase(Locale.ROOT));
            return described == null ? null : Classes.getSuperClassInfo(described);
        }
        if (type == Number.class || type == Object.class) {
            Integer integer = Classes.parse(text, Integer.class, context);
            if (integer != null) {
                return integer;
            }
        }
        if (type == Long.class || type == Number.class || type == Object.class) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                if (type == Long.class) {
                    return null;
                }
            }
            Double decimal = Classes.parse(text, Double.class, context);
            if (decimal != null || type == Number.class) {
                return decimal;
            }
            return Classes.parse(text, Boolean.class, context);
        }
        return null;
    }
}
