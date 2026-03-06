package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public record BlockBreakPayload(ServerPlayer player, ServerLevel world, BlockPos pos) {
}
