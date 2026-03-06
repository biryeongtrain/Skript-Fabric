package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

public record PlayerDamagePayload(ServerPlayer player, DamageSource source, float amount) {
}
