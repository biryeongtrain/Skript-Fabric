package org.skriptlang.skript.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class SkriptEventDispatcher {

    SkriptEventResult onBlockBreak(ServerPlayer player, ServerLevel world, BlockPos pos) {
        return SkriptEventResult.PASS;
    }

    SkriptEventResult onBlockPlaceBefore(
            ServerPlayer player,
            ServerLevel world,
            BlockPos pos,
            BlockState state,
            UseOnContext context
    ) {
        return SkriptEventResult.PASS;
    }

    void onBlockPlaceAfter(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
    }

    SkriptEventResult onBlockUse(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        return SkriptEventResult.PASS;
    }

    SkriptEventResult onPlayerCommand(ServerPlayer player, String command) {
        return SkriptEventResult.PASS;
    }

    SkriptEventResult onPlayerChat(ServerPlayer player, PlayerChatMessage message, ChatType.Bound messageType) {
        return SkriptEventResult.PASS;
    }

    SkriptEventResult onPlayerDamage(ServerPlayer player, DamageSource source, float amount) {
        return SkriptEventResult.PASS;
    }

    SkriptEventResult onPlayerDeath(ServerPlayer player, DamageSource source) {
        return SkriptEventResult.PASS;
    }
}
