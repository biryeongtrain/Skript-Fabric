package org.skriptlang.skript.fabric.compat;

import net.minecraft.server.level.ServerPlayer;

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
		private final ServerPlayer player;
		private String message;
		private String format; // "%1$s: %2$s" style - %1$s = player, %2$s = message
		private Set<ServerPlayer> recipients;
		private boolean cancelled;

		public Chat(ServerPlayer player, String message, String format, Set<ServerPlayer> recipients) {
			this.player = player;
			this.message = message;
			this.format = format;
			this.recipients = recipients;
			this.cancelled = false;
		}

		public ServerPlayer player() { return player; }
		public String message() { return message; }
		public void setMessage(String message) { this.message = message; }
		public String format() { return format; }
		public void setFormat(String format) { this.format = format; }
		public Set<ServerPlayer> recipients() { return recipients; }
		public void setRecipients(Set<ServerPlayer> recipients) { this.recipients = recipients; }
		public boolean isCancelled() { return cancelled; }
		public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
	}

}
