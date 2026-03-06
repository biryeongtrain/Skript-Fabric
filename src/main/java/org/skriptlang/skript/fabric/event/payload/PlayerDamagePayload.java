package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.skriptlang.skript.core.event.CoreMessageSink;

public record PlayerDamagePayload(ServerPlayer player, DamageSource source, float amount) implements CoreMessageSink {
    @Override
    public void sendMessage(String message) {
        player.sendSystemMessage(Component.literal(message));
    }
}
