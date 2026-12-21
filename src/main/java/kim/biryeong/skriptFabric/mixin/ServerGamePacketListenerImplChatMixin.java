package kim.biryeong.skriptFabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.ChatTypeDecoration;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.time.Instant;
import java.util.List;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplChatMixin {

	// Wrap just the broadcast. Returning here still lets vanilla run detectChatRateSpam().
	@WrapOperation(method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastChatMessage("
					+ "Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;"
					+ "Lnet/minecraft/network/chat/ChatType$Bound;)V"))
	private void skript$broadcast(PlayerList players, PlayerChatMessage message, ServerPlayer sender,
			ChatType.Bound type, Operation<Void> broadcast) {
		String content = message.decoratedContent().getString();
		var chat = SkriptFabricEventBridge.dispatchChat(sender, content);
		if (chat.isCancelled()) return;

		if (!FabricPlayerEventHandles.Chat.DEFAULT_FORMAT.equals(chat.format())) {
			String rendered = chat.formatMessage(sender.getDisplayName().getString());
			message = message.withUnsignedContent(Component.literal(rendered));
			// The rendered line already includes the sender. Avoid a second vanilla <sender> prefix.
			var plain = new ChatTypeDecoration("%s", List.of(ChatTypeDecoration.Parameter.CONTENT), Style.EMPTY);
			type = new ChatType.Bound(Holder.direct(new ChatType(plain, plain)), type.name(), type.targetName());
		} else if (!content.equals(chat.message())) {
			message = message.withUnsignedContent(Component.literal(chat.message()));
		}

		if (chat.recipients().size() == players.getPlayers().size() && chat.recipients().containsAll(players.getPlayers())) {
			broadcast.call(players, message, sender, type);
			return;
		}

		boolean trusted = message.hasSignature() && !message.hasExpiredServer(Instant.now());
		sender.level().getServer().logChatMessage(message.decoratedContent(), type, trusted ? null : "Not Secure");
		OutgoingChatMessage outgoing = OutgoingChatMessage.create(message);
		boolean fullyFiltered = false;
		for (ServerPlayer recipient : players.getPlayers()) {
			if (!chat.recipients().contains(recipient)) continue;
			boolean filtered = sender.shouldFilterMessageTo(recipient);
			recipient.sendChatMessage(outgoing, filtered, type);
			fullyFiltered |= filtered && message.isFullyFiltered();
		}
		// Only the vanilla filtering notice is a system message.
		if (fullyFiltered) sender.sendSystemMessage(PlayerList.CHAT_FILTERED_FULL);
	}
}
