package org.skriptlang.skript.fabric.events;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Literal;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.parser.ParserInstance;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.registration.SyntaxRegistry;
import org.skriptlang.skript.util.event.EventRegistry;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** One syntax entry per bridge channel, with a listener owned by each loaded section. */
public final class FabricScriptEvent extends ch.njol.skript.lang.SkriptEvent {
	private record Channel(String pattern, Class<?> handle, EventRegistry<SkriptEvent> registry) {}

	private static final List<Channel> CHANNELS = List.of(
			new Channel("on enchant prepare", FabricEventCompatHandles.EnchantPrepare.class, SkriptFabricEventBridge.ENCHANT_PREPARE),
			new Channel("on enchant", FabricEventCompatHandles.EnchantApply.class, SkriptFabricEventBridge.ENCHANT_APPLY),
			new Channel("on mending", FabricEventCompatHandles.Mending.class, SkriptFabricEventBridge.MENDING),
			new Channel("on inventory move", FabricEventCompatHandles.InventoryMove.class, SkriptFabricEventBridge.INVENTORY_MOVE),
			new Channel("on chat", FabricPlayerEventHandles.Chat.class, SkriptFabricEventBridge.CHAT)
	);

	private Channel channel;
	private @Nullable Consumer<SkriptEvent> listener;

	public static void register() {
		for (var syntax : Skript.instance().syntaxRegistry().syntaxes(SyntaxRegistry.EVENT)) {
			if (syntax.type() == FabricScriptEvent.class) return;
		}
		Skript.registerEvent(FabricScriptEvent.class, CHANNELS.stream().map(Channel::pattern).toArray(String[]::new));
	}

	public static boolean accepts(ParserInstance parser, Class<?>... handles) {
		Class<?>[] current = parser.getCurrentEventClasses();
		// isCurrentEvent also accepts Object.class, the fallback for unrelated event types.
		return current.length == 0 || (parser.isCurrentEvent(handles)
				&& Arrays.stream(current).anyMatch(List.of(handles)::contains));
	}

	@Override
	public boolean init(Literal<?>[] args, int matchedPattern, ParseResult parseResult) {
		channel = CHANNELS.get(matchedPattern);
		return true;
	}

	@Override
	public Class<?>[] getEventClasses() {
		return new Class<?>[]{channel.handle()};
	}

	@Override
	public boolean check(SkriptEvent event) {
		return channel.handle().isInstance(event.handle());
	}

	@Override
	public boolean load() {
		unload();
		if (!super.load()) return false;
		listener = event -> {
			if (check(event)) trigger.execute(event);
		};
		channel.registry().register(listener);
		return true;
	}

	@Override
	public void unload() {
		if (listener != null) {
			channel.registry().unregister(listener);
			listener = null;
		}
	}

	@Override
	public String toString(@Nullable SkriptEvent event, boolean debug) {
		return channel.pattern();
	}
}
