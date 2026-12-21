package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.skript.util.Utils;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnknownNullability;
import org.skriptlang.skript.fabric.compat.FabricMetadataStore;
import org.skriptlang.skript.lang.arithmetic.Arithmetics;
import org.skriptlang.skript.lang.arithmetic.Operator;
import org.skriptlang.skript.lang.converter.Converters;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

public class ExprMetadata<T> extends SimpleExpression<T> {

	static {
		//noinspection unchecked
		Skript.registerExpression(ExprMetadata.class, Object.class, ExpressionType.PROPERTY,
				"metadata [(value|tag)[s]] %strings% of %objects%",
				"%objects%'[s] metadata [(value|tag)[s]] %strings%"
		);
	}

	private final ExprMetadata<?> source;
	private final Class<? extends T>[] types;
	private final Class<T> superType;

	private @UnknownNullability Expression<?> keys;
	private @UnknownNullability Expression<?> holders;

	public ExprMetadata() {
		//noinspection unchecked
		this(null, (Class<? extends T>) Object.class);
	}

	@SafeVarargs
	private ExprMetadata(ExprMetadata<?> source, Class<? extends T>... types) {
		this.source = source;
		if (source != null) {
			this.keys = source.keys;
			this.holders = source.holders;
		}
		this.types = types;
		//noinspection unchecked
		this.superType = (Class<T>) Utils.getSuperType(types);
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		holders = exprs[matchedPattern ^ 1];
		keys = exprs[matchedPattern];
		return true;
	}

	@Override
	protected T @Nullable [] get(SkriptEvent event) {
		List<Object> values = new ArrayList<>();
		Object[] keys = this.keys.getArray(event);
		for (Object holder : holders.getArray(event)) {
			if (holder == null) continue;
			for (Object candidate : keys) {
				if (!(candidate instanceof String key)) continue;
				Object value = FabricMetadataStore.get(holder, key);
				if (value != null)
					values.add(value);
			}
		}
		try {
			return Converters.convert(values.toArray(), types, superType);
		} catch (ClassCastException exception) {
			//noinspection unchecked
			return (T[]) Array.newInstance(superType, 0);
		}
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		return switch (mode) {
			case SET, ADD, REMOVE, DELETE -> new Class[]{Object.class};
			default -> null;
		};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (mode != ChangeMode.DELETE && (delta == null || delta.length == 0 || delta[0] == null)) return;
		Object[] names = keys.getArray(event);
		for (Object holder : holders.getArray(event)) {
			if (holder == null) continue;
			for (Object name : names) {
				if (!(name instanceof String key)) continue;
				switch (mode) {
					case SET -> FabricMetadataStore.set(holder, key, delta[0]);
					case ADD, REMOVE -> {
						Operator op = mode == ChangeMode.ADD ? Operator.ADDITION : Operator.SUBTRACTION;
						FabricMetadataStore.update(holder, key, old -> calculate(op, old, delta[0]));
					}
					case DELETE -> FabricMetadataStore.remove(holder, key);
				}
			}
		}
	}

	private static @Nullable Object calculate(Operator op, @Nullable Object old, Object delta) {
		Object left = old;
		if (left == null) {
			var info = Arithmetics.getOperationInfo(op, delta.getClass(), delta.getClass());
			if (info == null) return null;
			left = Arithmetics.getDefaultValue(info.left());
			if (left == null) return null;
		}
		Object result = Arithmetics.calculateUnsafe(op, left, delta);
		return result == null ? old : result;
	}

	@Override
	public <R> void changeInPlace(SkriptEvent event, Function<T, R> changeFunction, boolean getAll) {
		Object[] names = getAll ? keys.getAll(event) : keys.getArray(event);
		for (Object holder : getAll ? holders.getAll(event) : holders.getArray(event)) {
			if (holder == null) continue;
			for (Object name : names) {
				if (!(name instanceof String key)) continue;
				T value = Converters.convert(FabricMetadataStore.get(holder, key), types);
				if (value == null) continue;
				R replacement = changeFunction.apply(value);
				if (replacement != null) FabricMetadataStore.set(holder, key, replacement);
			}
		}
	}

	@Override
	public boolean isSingle() {
		return holders.isSingle() && keys.isSingle();
	}

	@Override
	public Class<? extends T> getReturnType() {
		return superType;
	}

	@Override
	public Class<? extends T>[] possibleReturnTypes() {
		return Arrays.copyOf(types, types.length);
	}

	@Override
	@SafeVarargs
	public final <R> Expression<? extends R> getConvertedExpression(Class<R>... to) {
		return new ExprMetadata<>(this, to);
	}

	@Override
	public Expression<?> getSource() {
		return source == null ? this : source;
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "metadata values " + keys.toString(event, debug) + " of " + holders.toString(event, debug);
	}

}
