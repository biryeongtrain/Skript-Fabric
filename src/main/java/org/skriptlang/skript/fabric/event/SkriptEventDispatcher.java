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
import org.skriptlang.skript.core.event.CoreEvent;
import org.skriptlang.skript.core.event.CoreEventResult;
import org.skriptlang.skript.core.event.CoreEventType;
import org.skriptlang.skript.core.runtime.SkriptCoreRuntime;
import org.skriptlang.skript.fabric.event.payload.BlockBreakPayload;
import org.skriptlang.skript.fabric.event.payload.BlockPlaceAfterPayload;
import org.skriptlang.skript.fabric.event.payload.BlockPlaceBeforePayload;
import org.skriptlang.skript.fabric.event.payload.BlockUsePayload;
import org.skriptlang.skript.fabric.event.payload.PlayerChatPayload;
import org.skriptlang.skript.fabric.event.payload.PlayerCommandPayload;
import org.skriptlang.skript.fabric.event.payload.PlayerDamagePayload;
import org.skriptlang.skript.fabric.event.payload.PlayerDeathPayload;

public final class SkriptEventDispatcher {

    private final SkriptCoreRuntime coreRuntime;

    public SkriptEventDispatcher(SkriptCoreRuntime coreRuntime) {
        this.coreRuntime = coreRuntime;
    }

    private SkriptEventResult dispatch(CoreEventType type, Object payload) {
        CoreEvent event = new CoreEvent(type, payload);
        CoreEventResult result = coreRuntime.dispatch(event);
        return switch (result) {
            case ALLOW -> SkriptEventResult.ALLOW;
            case DENY -> SkriptEventResult.DENY;
            case PASS -> SkriptEventResult.PASS;
        };
    }

    SkriptEventResult onBlockBreak(ServerPlayer player, ServerLevel world, BlockPos pos) {
        return dispatch(CoreEventType.BLOCK_BREAK, new BlockBreakPayload(player, world, pos));
    }

    SkriptEventResult onBlockPlaceBefore(
            ServerPlayer player,
            ServerLevel world,
            BlockPos pos,
            BlockState state,
            UseOnContext context
    ) {
        return dispatch(CoreEventType.BLOCK_PLACE_BEFORE, new BlockPlaceBeforePayload(player, world, pos, state, context));
    }

    void onBlockPlaceAfter(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        dispatch(CoreEventType.BLOCK_PLACE_AFTER, new BlockPlaceAfterPayload(player, world, pos, state));
    }

    SkriptEventResult onBlockUse(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        return dispatch(CoreEventType.BLOCK_USE, new BlockUsePayload(player, hand, hitResult));
    }

    SkriptEventResult onPlayerCommand(ServerPlayer player, String command) {
        return dispatch(CoreEventType.PLAYER_COMMAND, new PlayerCommandPayload(player, command));
    }

    SkriptEventResult onPlayerChat(ServerPlayer player, PlayerChatMessage message, ChatType.Bound messageType) {
        return dispatch(CoreEventType.PLAYER_CHAT, new PlayerChatPayload(player, message, messageType));
    }

    SkriptEventResult onPlayerDamage(ServerPlayer player, DamageSource source, float amount) {
        return dispatch(CoreEventType.PLAYER_DAMAGE, new PlayerDamagePayload(player, source, amount));
    }

    SkriptEventResult onPlayerDeath(ServerPlayer player, DamageSource source) {
        return dispatch(CoreEventType.PLAYER_DEATH, new PlayerDeathPayload(player, source));
    }
}
