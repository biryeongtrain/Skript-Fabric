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
		return true;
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

		return new String[]{convertToFriendly(chat.format())};
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		if (delta == null) return;
		Object handle = event.handle();
		if (!(handle instanceof FabricPlayerEventHandles.Chat chat)) return;

		String format = null;
		if (mode == ChangeMode.SET) {
			String newFormat = (String) delta[0];
			if (newFormat == null) return;
			format = convertToNormal(newFormat);
		} else if (mode == ChangeMode.RESET) {
			format = "<%1$s> %2$s";
		}
		if (format == null) return;
		chat.setFormat(format);
	}

	private static String convertToNormal(String format) {
		return format.replaceAll("%", "%%")
				.replaceAll("(?i)\\[(player|sender)]", "%1\\$s")
				.replaceAll("(?i)\\[(message|msg)]", "%2\\$s");
	}

	private static String convertToFriendly(String format) {
		format = format.replaceAll("%%", "%")
				.replaceAll("%1\\$s", "[player]")
				.replaceAll("%2\\$s", "[message]");
		if (format.contains("%s")) {
			long count = format.chars().filter(ch -> ch == '%').count();
			// Simple handling: replace %s placeholders
			if (format.indexOf("%s") != format.lastIndexOf("%s")) {
				format = format.replaceFirst("%s", "[player]");
				format = format.replaceFirst("%s", "[message]");
			} else {
				format = format.replaceFirst("%s",
						(format.contains("[player]") || format.contains("%1$s")) ? "[message]" : "[player]");
			}
		}
		return format;
	}

}
