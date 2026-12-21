package org.skriptlang.skript.fabric.compat;

import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Event handle classes for player-related Fabric events.
 */
public final class FabricPlayerEventHandles {

	private FabricPlayerEventHandles() {}

	/**
	 * Chat event handle, replacing Bukkit's AsyncPlayerChatEvent.
	 * Mutable to allow scripts to modify format and recipients.
	 */
	public static final class Chat {
		public static final String DEFAULT_FORMAT = "<%1$s> %2$s";

		private final ServerPlayer player;
		private String message;
		private String format; // "%1$s: %2$s" style - %1$s = player, %2$s = message
		private Set<ServerPlayer> recipients;
		private boolean cancelled;

		public Chat(ServerPlayer player, String message, String format, Set<ServerPlayer> recipients) {
			this(player, message, format, (Collection<ServerPlayer>) recipients);
		}

		Chat(ServerPlayer player, String message, String format, Collection<ServerPlayer> recipients) {
			this.player = player;
			this.message = message;
			this.format = format;
			this.recipients = new HashSet<>(recipients);
			this.cancelled = false;
		}

		public String formatMessage(String displayName) {
			return render(displayName, message);
		}

		/** Substitutions are appended verbatim and never parsed as part of the format. */
		public String render(String displayName, String content) {
			StringBuilder result = new StringBuilder();
			for (int i = 0; i < format.length();) {
				if (format.startsWith("%%", i)) {
					result.append('%');
					i += 2;
				} else if (format.startsWith("%1$s", i)) {
					result.append(displayName);
					i += 4;
				} else if (format.startsWith("%2$s", i)) {
					result.append(content);
					i += 4;
				} else {
					result.append(format.charAt(i++));
				}
			}
			return result.toString();
		}

		public ServerPlayer player() { return player; }
		public String message() { return message; }
		public void setMessage(String message) { this.message = message; }
		public String format() { return format; }
		public void setFormat(String format) { this.format = format; }
		public Set<ServerPlayer> recipients() { return recipients; }
		public void setRecipients(Set<ServerPlayer> recipients) { this.recipients = new HashSet<>(recipients); }
		public boolean isCancelled() { return cancelled; }
		public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
	}

}
