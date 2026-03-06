package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;

public record PlayerChatPayload(ServerPlayer player, PlayerChatMessage message, ChatType.Bound messageType) {
}
