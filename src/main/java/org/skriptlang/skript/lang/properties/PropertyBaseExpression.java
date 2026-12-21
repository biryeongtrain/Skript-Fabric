package org.skriptlang.skript.lang.properties;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.util.LiteralUtils;
import ch.njol.skript.util.Utils;
import ch.njol.util.Kleenean;
import com.google.common.primitives.Primitives;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.common.properties.expressions.PropExprName;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.lang.properties.Property.PropertyInfo;
import org.skriptlang.skript.lang.properties.handlers.base.ExpressionPropertyHandler;

import java.lang.reflect.Array;
import java.util.*;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * A base class for properties that requires only few overridden methods. Any property using this class must have a
 * handler implementing {@link ExpressionPropertyHandler}.
 * <br>
 * This class handles multiple possible property handlers for different input types,
 * as well as change modes and type checking.
 * <br>
 * {@link #convert(Event, ExpressionPropertyHandler, Object)} can be overridden to customize how the property value is retrieved.
 *
 * @param <Handler> The type of ExpressionPropertyHandler used by this expression.
 * @see PropExprName PropExprName - An example implementation of this class.
 */
@ApiStatus.Experimental
public abstract class PropertyBaseExpression<Handler extends ExpressionPropertyHandler<?,?>> extends SimpleExpression<Object>
	implements PropertyBaseSyntax<Handler> {

	protected Expression<?> expr;
	protected PropertyMap<Handler> properties;
	protected Class<?>[] returnTypes;
	protected Class<?> returnType;
	protected final Property<Handler> property = getProperty();
	protected boolean useCIP;


	@Override
	public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return initProperty(expressions[0]);
	}

	protected boolean initProperty(Expression<?> source) {
		if (!LiteralUtils.canInitSafely(LiteralUtils.defendExpression(source)))
			return false; // don't use bad types error message if it's just a nonsense expression.

		this.expr = PropertyBaseSyntax.asProperty(property, source);
		if (expr == null) {
			Skript.error(getBadTypesErrorMessage(source));
			return false;
		}

		// get all possible property infos for the expression's return types
		properties = PropertyBaseSyntax.getPossiblePropertyInfos(property, expr);
		if (properties.isEmpty()) {
			Skript.error(getBadTypesErrorMessage(expr));
			return false; // no name property found
		}

		useCIP = properties.values().stream().anyMatch(info -> info.handler().requiresSourceExprChange());
		changeDetails.clear();

		// determine possible return types
		returnTypes = getPropertyReturnTypes(properties, Handler::possibleReturnTypes);
		returnType = Utils.getSuperType(returnTypes);
		return LiteralUtils.canInitSafely(expr);
	}

	protected Class<?> @NotNull [] getPropertyReturnTypes(@NotNull PropertyMap<Handler> properties, Function<Handler, Class<?>[]> getReturnType) {
		return properties.values().stream()
			.flatMap((propertyInfo) -> Arrays.stream(getReturnType.apply(propertyInfo.handler())))
			.map(PropertyBaseExpression::elementType)
			.distinct()
			.toArray(Class<?>[]::new);
	}

	protected static Class<?> elementType(Class<?> type) {
		return Primitives.wrap(Utils.getComponentType(type));
	}

	@Override
	protected Object @Nullable [] get(SkriptEvent event) {
		return expr.stream(event)
			.filter(Objects::nonNull)
			.flatMap(source -> {
				var handler = properties.getHandler(source.getClass());
				if (handler == null)
					return Stream.empty();
				var value = convert(event, handler, source);
				if (value instanceof Object[] array)
					return Arrays.stream(array);
				if (value != null && value.getClass().isArray())
					return IntStream.range(0, Array.getLength(value)).mapToObj(i -> Array.get(value, i));
				return Stream.ofNullable(value);
			})
			.filter(Objects::nonNull)
			.toArray(size -> (Object[]) Array.newInstance(getReturnType(), size));
	}

	/**
	 * Converts a source object to the property value using the given handler.
	 * Users that override this method may have to cast the handler to have the appropriate generics.
	 * It is guaranteed that the handler can handle the source object, but the Java generics system cannot
	 * reflect that. See the default implementation for an example of this sort of casting.
	 *
	 * @param event The event in which the conversion is happening.
	 * @param handler The handler to use for conversion.
	 * @param source The source object to convert.
	 * @return The converted property value, or null if the conversion failed.
	 * @param <T> The type of the source object and the type the handler will accept.
	 */
	@SuppressWarnings("unchecked")
	protected <T> @Nullable Object convert(SkriptEvent event, Handler handler, T source) {
		return ((ExpressionPropertyHandler<T, ?>) handler).convert(event, source);
	}

	private final Map<ChangeMode, Map<Class<?>, Class<?>[]>> changeDetails = new EnumMap<>(ChangeMode.class);

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		Map<Class<?>, Class<?>[]> details = new HashMap<>();
		changeDetails.put(mode, details);
		boolean acceptsWithoutDelta = false;
		Set<Class<?>> allowedChangeTypes = new HashSet<>();
		for (var entry : properties.entrySet()) {
			Class<?> propertyType = entry.getKey();
			if (useCIP && !Changer.ChangerUtils.acceptsChange(expr, ChangeMode.SET, propertyType)) {
				details.put(propertyType, null);
				continue;
			}
			Class<?>[] types = entry.getValue().handler().acceptChange(mode);
			details.put(propertyType, types);
			if (types == null)
				continue;
			if (mode == ChangeMode.DELETE || mode == ChangeMode.RESET)
				acceptsWithoutDelta = true;
			else
				Collections.addAll(allowedChangeTypes, types);
		}
		if (acceptsWithoutDelta)
			return new Class<?>[0];
		return allowedChangeTypes.isEmpty() ? null : allowedChangeTypes.toArray(Class<?>[]::new);
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		Map<Class<?>, Class<?>[]> details = changeDetails.get(mode);
		if (details == null)
			return;
		Function<Object, ?> updateTypeFunction = (propertyHaver) -> {
			if (propertyHaver == null)
				return null;
			Class<?> holderType = properties.resolve(propertyHaver.getClass());
			if (holderType == null)
				return propertyHaver;

			Class<?>[] allowedTypes = details.get(holderType);
			if (allowedTypes == null)
				return propertyHaver;
			PropertyInfo<Handler> propertyInfo = properties.get(holderType);

			// delete and reset do not care about types
			if (mode == ChangeMode.DELETE || mode == ChangeMode.RESET) {
				@SuppressWarnings("unchecked")
				var handler = (ExpressionPropertyHandler<Object, ?>) propertyInfo.handler();
				handler.change(propertyHaver, null, mode);
				return propertyHaver;
			}

			// check if delta matches any of the allowed types
			assert delta != null;
			Object[] verifiedDelta = delta;
			Class<?>[] flatAllowedTypes = new Class[allowedTypes.length];
			for (int i = 0; i < allowedTypes.length; i++) {
				flatAllowedTypes[i] = Utils.getComponentType(allowedTypes[i]);
			}
			boolean tryConverting = false;
			deltaLoop: for (Object object : verifiedDelta) {
				for (Class<?> allowedType : flatAllowedTypes) {
					if (allowedType.isInstance(object)) {
						continue deltaLoop;
					}
				}
				// delta value cannot be mapped to any allowed types
				tryConverting = true;
			}
			if (tryConverting) {
				// typing of delta may not be safe, create a new array
				Object[] newDelta = new Object[verifiedDelta.length];
				Converters.convert(verifiedDelta, newDelta, flatAllowedTypes);
				for (Object object : newDelta) {
					if (object == null) { // conversion failed
						return propertyHaver;
					}
				}
				verifiedDelta = newDelta;
			}
			// all values verified, convert
			//noinspection unchecked
			var handler = (ExpressionPropertyHandler<Object, ?>) propertyInfo.handler();
			handler.change(propertyHaver, verifiedDelta, mode);
			return propertyHaver;
		};

		if (useCIP) {
			// Change the underlying expression to propagate changes.
			expr.changeInPlace(event, updateTypeFunction::apply);
		} else {
			expr.stream(event).forEach(updateTypeFunction::apply);
		}
	}

	@Override
	public boolean isSingle() {
		return expr.isSingle() && properties.values().stream().noneMatch(info ->
			info.handler().returnType().isArray() || Arrays.stream(info.handler().possibleReturnTypes()).anyMatch(Class::isArray));
	}

	@Override
	public Class<?> getReturnType() {
		return returnType;
	}

	@Override
	public Class<?>[] possibleReturnTypes() {
		return returnTypes;
	}

	@Override
	public String toString(SkriptEvent event, boolean debug) {
		return getPropertyName() + " of " + expr.toString(event, debug);
	}

}
