package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.skriptlang.skript.core.event.CoreMessageSink;

public record PlayerCommandPayload(ServerPlayer player, String command) implements CoreMessageSink {
    @Override
    public void sendMessage(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
