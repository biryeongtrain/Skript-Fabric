package org.skriptlang.skript.common.properties.conditions;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Condition;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.SyntaxStringBuilder;
import ch.njol.skript.lang.VerboseAssert;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.registrations.Classes;
import ch.njol.skript.util.LiteralUtils;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.comparator.Comparators;
import org.skriptlang.skript.lang.comparator.Relation;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.lang.properties.Property;
import org.skriptlang.skript.lang.properties.PropertyBaseSyntax;
import org.skriptlang.skript.lang.properties.PropertyMap;
import org.skriptlang.skript.lang.properties.handlers.ContainsHandler;

import java.util.Arrays;
import java.util.Map;
import java.util.StringJoiner;

public class PropCondContains extends Condition implements PropertyBaseSyntax<ContainsHandler<?, ?>>, VerboseAssert {

	static {
		Skript.registerCondition(PropCondContains.class,
				"%objects% contain[1:s] %objects%",
				"%objects% (1:doesn't|1:does not|do not|don't) contain %objects%",
				"contents of %objects% contain %objects%",
				"contents of %objects% (do not|don't) contain %objects%"
		);
	}

	private Expression<?> haystack;
	private Expression<?> needles;
	private PropertyMap<ContainsHandler<?, ?>> properties;

	boolean allowContainmentCheck = false;
	boolean allowDirectCheck = false;

	int matchedPattern;

	@Override
	public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		this.haystack = LiteralUtils.defendExpression(expressions[0]);
		this.needles = LiteralUtils.defendExpression(expressions[1]);
		this.matchedPattern = matchedPattern;
		if (!(LiteralUtils.canInitSafely(haystack) && LiteralUtils.canInitSafely(needles)))
			return false;
		// In upstream, mark=1 means "contains" (singular) vs "contain" (plural).
		// Without mark support, default to allowing containment when singular or always.
		allowContainmentCheck = haystack.isSingle() || matchedPattern >= 2;
		allowDirectCheck = matchedPattern < 2;
		setNegated(matchedPattern % 2 == 1);

		if (allowContainmentCheck) {
			var tempHaystack = PropertyBaseSyntax.asProperty(Property.CONTAINS, expressions[0]);
			if (tempHaystack == null) {
				return fallback(getBadTypesErrorMessage(expressions[0]));
			}
			properties = PropertyBaseSyntax.getPossiblePropertyInfos(Property.CONTAINS, tempHaystack);
			if (properties.isEmpty()) {
				return fallback(getBadTypesErrorMessage(tempHaystack));
			}

			Class<?>[][] elementTypes = getElementTypes(properties);
			Class<?>[] elementTypeSet = Arrays.stream(elementTypes)
					.flatMap(Arrays::stream)
					.distinct()
					.toArray(Class[]::new);
			for (Class<?> type : elementTypeSet) {
				if (type == Object.class) {
					elementTypeSet = new Class[]{Object.class};
					break;
				}
			}

			//noinspection unchecked,rawtypes
			var convertedNeedles = needles.getConvertedExpression((Class[]) elementTypeSet);
			if (convertedNeedles == null) {
				return fallback("'" + tempHaystack + "' cannot contain " + Classes.toString(Arrays.stream(needles.possibleReturnTypes()).map(Classes::getSuperClassInfo).toArray(), false));
			}
			needles = convertedNeedles;
			return LiteralUtils.canInitSafely(haystack) && LiteralUtils.canInitSafely(needles);
		} else {
			return initDirect(null);
		}
	}

	private boolean fallback(@Nullable String error) {
		if (allowDirectCheck)
			return initDirect(error);
		if (error != null)
			Skript.error(error);
		return false;
	}

	private boolean initDirect(@Nullable String error) {
		boolean validType = false;
		nextType:
		for (Class<?> haystackType : haystack.possibleReturnTypes()) {
			for (Class<?> needleType : needles.possibleReturnTypes()) {
				if (haystackType == Object.class || needleType == Object.class || Comparators.comparatorExists(haystackType, needleType)) {
					validType = true;
					break nextType;
				}
			}
		}
		if (!validType) {
			Skript.error(error != null ? error : "'" + haystack.toString() + "' cannot contain " + Classes.toString(needles.possibleReturnTypes(), false));
			return false;
		}
		allowContainmentCheck = false;
		return LiteralUtils.canInitSafely(haystack) && LiteralUtils.canInitSafely(needles);
	}

	private Class<?>[][] getElementTypes(PropertyMap<ContainsHandler<?, ?>> properties) {
		return properties.values().stream()
				.map((propertyInfo) -> propertyInfo.handler().elementTypes())
				.toArray(Class<?>[][]::new);
	}

	@Override
	public boolean check(SkriptEvent event) {
		Object[] haystacks = haystack.getAll(event);
		boolean haystackAnd = haystack.getAnd();
		Object[] needles = this.needles.getAll(event);
		boolean needlesAnd = this.needles.getAnd();
		if (haystacks.length == 0) {
			return isNegated();
		}

		if (allowContainmentCheck) {
			return checkContainment(haystacks, haystackAnd, needles, needlesAnd);
		} else {
			return checkDirect(haystacks, needles, needlesAnd);
		}
	}

	private boolean checkDirect(Object[] haystacks, Object[] needles, boolean needlesAnd) {
		return SimpleExpression.check(needles, o1 -> {
			for (Object o2 : haystacks) {
				if (Comparators.compare(o2, o1) == Relation.EQUAL)
					return true;
			}
			return false;
		}, isNegated(), needlesAnd);
	}

	private @Nullable Object convert(@Nullable Object input, Class<?>... targets) {
		if (input == null)
			return null;
		Class<?> type = input.getClass();
		if (properties.getHandler(type) != null)
			return input;
		return Converters.convert(input, targets);
	}

	private boolean checkContainment(Object[] haystacks, boolean haystackAnd, Object[] needles, boolean needlesAnd) {
		boolean allHaveProperty = true;
		Class<?>[] targetTypes = properties.entrySet().stream()
				.filter(entry -> entry.getValue() != null)
				.map(Map.Entry::getKey)
				.toArray(Class[]::new);
		var convertedHaystacks = new Object[haystacks.length];
		for (int i = 0; i < haystacks.length; i++) {
			convertedHaystacks[i] = convert(haystacks[i], targetTypes);
			if (convertedHaystacks[i] == null) {
				allHaveProperty = false;
				break;
			}
		}

		if (!allHaveProperty) {
			if (allowDirectCheck)
				return checkDirect(haystacks, needles, needlesAnd);
			return isNegated();
		}

		return SimpleExpression.check(convertedHaystacks, (haystack) -> {
			//noinspection unchecked
			var handler = (ContainsHandler<Object, Object>) properties.getHandler(haystack.getClass());
			if (handler == null) {
				return false;
			}
			return SimpleExpression.check(needles, (needle) ->
							needle != null && handler.canContain(needle.getClass())
									&& handler.contains(haystack, needle),
					false, needlesAnd);
		}, isNegated(), haystackAnd);
	}

	@Override
	public @NotNull Property<ContainsHandler<?, ?>> getProperty() {
		return Property.CONTAINS;
	}

	@Override
	public String getExpectedMessage(SkriptEvent event) {
		StringJoiner joiner = new StringJoiner(" ");
		joiner.add("to");
		if (isNegated()) {
			joiner.add("not");
		}
		joiner.add("find %s".formatted(VerboseAssert.getExpressionValue(needles, event)));
		return joiner.toString();
	}

	@Override
	public String getReceivedMessage(SkriptEvent event) {
		StringJoiner joiner = new StringJoiner(" ");
		if (!isNegated()) {
			joiner.add("no");
		} else {
			joiner.add("a");
		}
		joiner.add("match in %s".formatted(VerboseAssert.getExpressionValue(haystack, event)));
		return joiner.toString();
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		var builder = new SyntaxStringBuilder(event, debug);
		switch (matchedPattern) {
			case 0, 1 -> {
				builder.append(haystack);
				if (isNegated())
					builder.append(allowContainmentCheck ? "don't" : "doesn't");
				builder.append(allowContainmentCheck ? "contain" : "contains")
						.append(needles);
			}
			case 2, 3 -> {
				builder.append("contents of", haystack);
				if (isNegated())
					builder.append("don't");
				builder.append("contain", needles);
			}
		}
		return builder.toString();
	}

}
