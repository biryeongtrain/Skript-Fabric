package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import org.skriptlang.skript.core.event.CoreMessageSink;

public record BlockUsePayload(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) implements CoreMessageSink {
    @Override
    public void sendMessage(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
