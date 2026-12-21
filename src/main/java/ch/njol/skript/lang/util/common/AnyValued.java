package ch.njol.skript.lang.util.common;

import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.expressions.ExprSubnodeValue;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import ch.njol.skript.util.StringMode;
import org.jetbrains.annotations.UnknownNullability;
import org.skriptlang.skript.lang.converter.Converters;

/**
 * Provider for values that can be read and optionally changed.
 *
 * @deprecated Use {@link org.skriptlang.skript.lang.properties.Property#TYPED_VALUE} instead.
 */
@Deprecated(since = "2.13", forRemoval = true)
public interface AnyValued<Type> extends AnyProvider {

    @UnknownNullability
    Type value();

    default <Converted> Converted convertedValue(ClassInfo<Converted> expected) {
        Type value = value();
        if (value == null) {
            return null;
        }
        return ExprSubnodeValue.convertedValue(value, expected);
    }

    default boolean supportsValueChange() {
        return false;
    }

    default void changeValue(Type value) throws UnsupportedOperationException {
        throw new UnsupportedOperationException();
    }

    Class<Type> valueType();

    default void resetValue() throws UnsupportedOperationException {
        changeValueSafely(null);
    }

    default void changeValueSafely(Object value) throws UnsupportedOperationException {
        if (value == null) {
            changeValue(null);
            return;
        }
        Class<Type> typeClass = valueType();
        Object converted;
        if (typeClass == String.class) {
            converted = Classes.toString(value, StringMode.MESSAGE);
        } else {
            ClassInfo.Parser<?> parser = Classes.getSuperClassInfo(typeClass).getParser();
            converted = value instanceof String string && parser != null && parser.canParse(ParseContext.CONFIG)
                    ? parser.parse(string, ParseContext.CONFIG)
                    : Converters.convert(value, typeClass);
        }
        if (typeClass.isInstance(converted)) {
            changeValue(typeClass.cast(converted));
        }
    }
}
