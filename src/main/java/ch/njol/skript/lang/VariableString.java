package ch.njol.skript.lang;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.registrations.Classes;
import ch.njol.skript.util.StringMode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.registration.SyntaxInfo;
import org.skriptlang.skript.registration.SyntaxRegistry;

public final class VariableString {

    private static final Pattern INTERPOLATION = Pattern.compile("%([^%]+)%");
    private record Segment(int start, int end, Expression<?> expression) {
    }

    private final String value;
    private final StringMode mode;
    private final List<Segment> segments;

    private VariableString(String value, StringMode mode, List<Segment> segments) {
        this.value = value;
        this.mode = mode;
        this.segments = segments;
    }

    public static String quote(String value) {
        return '"' + value + '"';
    }

    public static VariableString newInstance(String value, StringMode mode) {
        if (value == null) {
            return null;
        }
        if (value.indexOf('%') < 0) {
            return new VariableString(value, mode, List.of());
        }
        List<Segment> segments = new ArrayList<>();
        Matcher matcher = INTERPOLATION.matcher(value);
        while (matcher.find()) {
            Expression<?> expression = parseSegment(matcher.group(1).trim());
            if (expression != null) {
                segments.add(new Segment(matcher.start(), matcher.end(), expression));
            }
        }
        return new VariableString(value, mode, List.copyOf(segments));
    }

    private static @Nullable Expression<?> parseSegment(String input) {
        if (input.isEmpty()) {
            return null;
        }
        if (input.startsWith("{") && input.endsWith("}")) {
            return Variable.newInstance(input.substring(1, input.length() - 1), new Class<?>[]{Object.class});
        }
        var syntaxes = Skript.instance().syntaxRegistry()
                .<SyntaxInfo<? extends Expression<?>>>syntaxes(SyntaxRegistry.EXPRESSION);
        Expression<?> registered = SkriptParser.parseModern(input, syntaxes.iterator(), ParseContext.DEFAULT, null);
        if (registered != null) {
            return registered;
        }
        if (input.equalsIgnoreCase("player")) {
            return new SimpleExpression<String>() {
                @Override
                protected String[] get(SkriptEvent event) {
                    return event.player() == null ? null : new String[]{event.player().getScoreboardName()};
                }

                @Override
                public Class<String> getReturnType() {
                    return String.class;
                }
            };
        }
        return new SkriptParser(input, SkriptParser.ALL_FLAGS, ParseContext.DEFAULT)
                .parseExpression(new Class<?>[]{Object.class});
    }

    public String value() {
        return value;
    }

    public StringMode mode() {
        return mode;
    }

    public StringMode getMode() {
        return mode;
    }

    public boolean isSimple() {
        return segments.isEmpty();
    }

    public String toString(@Nullable SkriptEvent event, boolean debug) {
        if (event == null || isSimple()) {
            return value;
        }
        StringBuilder result = new StringBuilder();
        int start = 0;
        for (Segment segment : segments) {
            result.append(value, start, segment.start());
            Object[] values = segment.expression().getArray(event);
            if (values.length == 0) {
                result.append(value, segment.start(), segment.end());
            } else if (values.length == 1) {
                result.append(Classes.toString(values[0], mode));
            } else {
                result.append(Classes.toString(values, segment.expression().getAnd()));
            }
            start = segment.end();
        }
        return result.append(value, start, value.length()).toString();
    }

    public String toString(@Nullable SkriptEvent event) {
        return toString(event, false);
    }

    @Override
    public String toString() {
        return value;
    }
}
