package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.skriptlang.skript.core.event.CoreMessageSink;

public record BlockBreakPayload(ServerPlayer player, ServerLevel world, BlockPos pos) implements CoreMessageSink {
    @Override
    public void sendMessage(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
