package ch.njol.skript.expressions;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles;
import org.skriptlang.skript.fabric.events.FabricScriptEvent;
import org.skriptlang.skript.lang.event.SkriptEvent;

import java.util.HashSet;
import java.util.Set;

public class ExprChatRecipients extends SimpleExpression<ServerPlayer> {

	static {
		Skript.registerExpression(ExprChatRecipients.class, ServerPlayer.class, ExpressionType.SIMPLE,
				"[chat][( |-)]recipients");
	}

	@Override
	public boolean isSingle() {
		return false;
	}

	@Override
	public Class<ServerPlayer> getReturnType() {
		return ServerPlayer.class;
	}

	@Override
	public Class<?> @Nullable [] acceptChange(ChangeMode mode) {
		return new Class[]{ServerPlayer[].class};
	}

	@Override
	public boolean init(Expression<?>[] exprs, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
		return FabricScriptEvent.accepts(getParser(), FabricPlayerEventHandles.Chat.class);
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return "chat recipients";
	}

	@Override
	protected ServerPlayer @Nullable [] get(SkriptEvent event) {
		Object handle = event.handle();
		if (!(handle instanceof FabricPlayerEventHandles.Chat chat))
			return null;

		Set<ServerPlayer> players = chat.recipients();
		return players.toArray(new ServerPlayer[0]);
	}

	@Override
	public void change(SkriptEvent event, Object @Nullable [] delta, ChangeMode mode) {
		Object handle = event.handle();
		if (!(handle instanceof FabricPlayerEventHandles.Chat chat))
			return;

		if (mode == ChangeMode.RESET || mode == ChangeMode.DELETE) {
			chat.recipients().clear();
			return;
		}
		if (delta == null || delta.length == 0) return;
		Set<ServerPlayer> recipients = new HashSet<>();
		for (Object value : delta) {
			if (value instanceof ServerPlayer player) recipients.add(player);
		}
		if (recipients.isEmpty()) return;
		switch (mode) {
			case REMOVE -> chat.recipients().removeAll(recipients);
			case ADD -> chat.recipients().addAll(recipients);
			case SET -> chat.setRecipients(recipients);
		}
	}
}
