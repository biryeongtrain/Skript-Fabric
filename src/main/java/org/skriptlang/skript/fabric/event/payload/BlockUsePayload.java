package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;

public record BlockUsePayload(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) {
}
