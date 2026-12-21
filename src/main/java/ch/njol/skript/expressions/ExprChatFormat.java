package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

public class ExprChatFormat extends SimpleExpression<String> {

	static {
		Skript.registerExpression(ExprChatFormat.class, String.class, ExpressionType.SIMPLE,
				"[the] (message|chat) format[ting]");
	}

	@Override
	public boolean isSingle() {
		return true;
	}

	@Override
	public Class<? extends String> getReturnType() {
		return String.class;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		if (mode == ChangeMode.SET || mode == ChangeMode.RESET) {
			return new Class[]{String.class};
		}
		return null;
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricPlayerEventHandles.Chat.class);
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "chat format";
	}

	@Override
	protected String @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (!(handle instanceof FabricPlayerEventHandles.Chat chat))
			return null;

		return new String[]{chat.render("[player]", "[message]")};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (!(event.handle() instanceof FabricPlayerEventHandles.Chat chat)) return;
		if (mode == ChangeMode.RESET) {
			chat.setFormat(FabricPlayerEventHandles.Chat.DEFAULT_FORMAT);
			return;
		}
		if (mode != ChangeMode.SET || delta == null || delta.length == 0 || !(delta[0] instanceof String format)) return;
		chat.setFormat(convertToNormal(format));
	}

	private static String convertToNormal(String format) {
		return format.replaceAll("%", "%%")
				.replaceAll("(?i)\\[(player|sender)]", "%1\\$s")
				.replaceAll("(?i)\\[(message|msg)]", "%2\\$s");
	}

}
