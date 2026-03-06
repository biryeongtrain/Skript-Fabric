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
import org.skriptlang.skript.core.event.CoreEventKey;
import org.skriptlang.skript.core.event.CoreEventResult;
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

    public static final String EVENT_BLOCK_BREAK = "fabric:block_break";
    public static final String EVENT_BLOCK_PLACE_BEFORE = "fabric:block_place_before";
    public static final String EVENT_BLOCK_PLACE_AFTER = "fabric:block_place_after";
    public static final String EVENT_BLOCK_USE = "fabric:block_use";
    public static final String EVENT_PLAYER_COMMAND = "fabric:player_command";
    public static final String EVENT_PLAYER_CHAT = "fabric:player_chat";
    public static final String EVENT_PLAYER_DAMAGE = "fabric:player_damage";
    public static final String EVENT_PLAYER_DEATH = "fabric:player_death";

    private final SkriptCoreRuntime coreRuntime;
    private final CoreEventKey blockBreakKey;
    private final CoreEventKey blockPlaceBeforeKey;
    private final CoreEventKey blockPlaceAfterKey;
    private final CoreEventKey blockUseKey;
    private final CoreEventKey playerCommandKey;
    private final CoreEventKey playerChatKey;
    private final CoreEventKey playerDamageKey;
    private final CoreEventKey playerDeathKey;

    public SkriptEventDispatcher(SkriptCoreRuntime coreRuntime) {
        this.coreRuntime = coreRuntime;
        this.blockBreakKey = requireEventKey(coreRuntime, EVENT_BLOCK_BREAK);
        this.blockPlaceBeforeKey = requireEventKey(coreRuntime, EVENT_BLOCK_PLACE_BEFORE);
        this.blockPlaceAfterKey = requireEventKey(coreRuntime, EVENT_BLOCK_PLACE_AFTER);
        this.blockUseKey = requireEventKey(coreRuntime, EVENT_BLOCK_USE);
        this.playerCommandKey = requireEventKey(coreRuntime, EVENT_PLAYER_COMMAND);
        this.playerChatKey = requireEventKey(coreRuntime, EVENT_PLAYER_CHAT);
        this.playerDamageKey = requireEventKey(coreRuntime, EVENT_PLAYER_DAMAGE);
        this.playerDeathKey = requireEventKey(coreRuntime, EVENT_PLAYER_DEATH);
    }

    private CoreEventKey requireEventKey(SkriptCoreRuntime runtime, String eventId) {
        CoreEventKey key = runtime.eventKey(eventId);
        if (key == null) {
            throw new IllegalStateException("Missing event registration for '" + eventId + "'");
        }
        return key;
    }

    private SkriptEventResult dispatch(CoreEventKey eventKey, Object payload) {
        CoreEvent event = new CoreEvent(eventKey, payload);
        CoreEventResult result = coreRuntime.dispatch(event);
        return switch (result) {
            case ALLOW -> SkriptEventResult.ALLOW;
            case DENY -> SkriptEventResult.DENY;
            case PASS -> SkriptEventResult.PASS;
        };
    }

    SkriptEventResult onBlockBreak(ServerPlayer player, ServerLevel world, BlockPos pos) {
        return dispatch(blockBreakKey, new BlockBreakPayload(player, world, pos));
    }

    SkriptEventResult onBlockPlaceBefore(
            ServerPlayer player,
            ServerLevel world,
            BlockPos pos,
            BlockState state,
            UseOnContext context
    ) {
        return dispatch(blockPlaceBeforeKey, new BlockPlaceBeforePayload(player, world, pos, state, context));
    }

    void onBlockPlaceAfter(ServerPlayer player, ServerLevel world, BlockPos pos, BlockState state) {
        dispatch(blockPlaceAfterKey, new BlockPlaceAfterPayload(player, world, pos, state));
    }

    SkriptEventResult onBlockUse(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        return dispatch(blockUseKey, new BlockUsePayload(player, hand, hitResult));
    }

    SkriptEventResult onPlayerCommand(ServerPlayer player, String command) {
        return dispatch(playerCommandKey, new PlayerCommandPayload(player, command));
    }

    SkriptEventResult onPlayerChat(ServerPlayer player, PlayerChatMessage message, ChatType.Bound messageType) {
        return dispatch(playerChatKey, new PlayerChatPayload(player, message, messageType));
    }

    SkriptEventResult onPlayerDamage(ServerPlayer player, DamageSource source, float amount) {
        return dispatch(playerDamageKey, new PlayerDamagePayload(player, source, amount));
    }

    SkriptEventResult onPlayerDeath(ServerPlayer player, DamageSource source) {
        return dispatch(playerDeathKey, new PlayerDeathPayload(player, source));
    }
}
