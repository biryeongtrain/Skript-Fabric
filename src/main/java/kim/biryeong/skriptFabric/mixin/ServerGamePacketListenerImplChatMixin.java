package kim.biryeong.skriptFabric.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplChatMixin {

	@Shadow
	public ServerPlayer player;

	/**
	 * Intercept chat message broadcasting to dispatch a chat event.
	 * This allows scripts to modify recipients and format before the message is sent.
	 */
	@Inject(method = "broadcastChatMessage", at = @At("HEAD"), cancellable = true)
	private void skriptFabric$onBroadcastChatMessage(PlayerChatMessage message, CallbackInfo ci) {
		String content = message.decoratedContent().getString();
		FabricPlayerEventHandles.Chat chatHandle = SkriptFabricEventBridge.dispatchChat(player, content);

		if (chatHandle.isCancelled()) {
			ci.cancel();
			return;
		}

		// If recipients or format were modified, we handle custom broadcasting
		var server = player.level().getServer();
		if (server != null && (!chatHandle.format().equals("<%1$s> %2$s")
				|| !chatHandle.message().equals(content)
				|| chatHandle.recipients().size() != server.getPlayerList().getPlayers().size()
				|| !chatHandle.recipients().containsAll(server.getPlayerList().getPlayers()))) {
			ci.cancel();
			String formatted = chatHandle.format()
					.replace("%1$s", player.getDisplayName().getString())
					.replace("%2$s", chatHandle.message());
			Component formattedComponent = Component.literal(formatted);
			for (ServerPlayer recipient : chatHandle.recipients()) {
				recipient.sendSystemMessage(formattedComponent);
			}
		}
	}

}
