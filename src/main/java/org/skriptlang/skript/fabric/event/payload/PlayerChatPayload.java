package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import org.skriptlang.skript.core.event.CoreMessageSink;

public record PlayerChatPayload(ServerPlayer player, PlayerChatMessage message, ChatType.Bound messageType) implements CoreMessageSink {
    @Override
    public void sendMessage(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
