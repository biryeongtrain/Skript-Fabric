package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

public record BlockPlaceAfterPayload(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
}
