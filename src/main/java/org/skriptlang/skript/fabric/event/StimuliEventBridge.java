package org.skriptlang.skript.fabric.event;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.InteractionResult;
import xyz.nucleoid.stimuli.Stimuli;
import xyz.nucleoid.stimuli.event.block.BlockBreakEvent;
import xyz.nucleoid.stimuli.event.block.BlockPlaceEvent;
import xyz.nucleoid.stimuli.event.block.BlockUseEvent;
import xyz.nucleoid.stimuli.event.player.PlayerChatEvent;
import xyz.nucleoid.stimuli.event.player.PlayerCommandEvent;
import xyz.nucleoid.stimuli.event.player.PlayerDamageEvent;
import xyz.nucleoid.stimuli.event.player.PlayerDeathEvent;

public final class StimuliEventBridge {

    private final SkriptEventDispatcher dispatcher;
    private final AtomicBoolean registered = new AtomicBoolean(false);

    private final BlockBreakEvent blockBreakListener;

    private final BlockPlaceEvent.Before blockPlaceBeforeListener;

    private final BlockPlaceEvent.After blockPlaceAfterListener;

    private final BlockUseEvent blockUseListener;

    private final PlayerCommandEvent playerCommandListener;

    private final PlayerChatEvent playerChatListener;

    private final PlayerDamageEvent playerDamageListener;

    private final PlayerDeathEvent playerDeathListener;

    public StimuliEventBridge(SkriptEventDispatcher dispatcher) {
        this.dispatcher = dispatcher;

        this.blockBreakListener = (player, world, pos) ->
                dispatcher.onBlockBreak(player, world, pos).toStimuliEventResult();

        this.blockPlaceBeforeListener = (player, world, pos, state, context) ->
                dispatcher.onBlockPlaceBefore(player, world, pos, state, context).toStimuliEventResult();

        this.blockPlaceAfterListener = dispatcher::onBlockPlaceAfter;

        this.blockUseListener = (player, hand, hitResult) -> {
            InteractionResult result = dispatcher.onBlockUse(player, hand, hitResult).toActionResult();
            return result;
        };

        this.playerCommandListener = (player, command) ->
                dispatcher.onPlayerCommand(player, command).toStimuliEventResult();

        this.playerChatListener = (player, message, messageType) ->
                dispatcher.onPlayerChat(player, message, messageType).toStimuliEventResult();

        this.playerDamageListener = (player, source, amount) ->
                dispatcher.onPlayerDamage(player, source, amount).toStimuliEventResult();

        this.playerDeathListener = (player, source) ->
                dispatcher.onPlayerDeath(player, source).toStimuliEventResult();
    }

    public void register() {
        if (!registered.compareAndSet(false, true)) {
            return;
        }

        Stimuli.global().listen(BlockBreakEvent.EVENT, blockBreakListener);
        Stimuli.global().listen(BlockPlaceEvent.BEFORE, blockPlaceBeforeListener);
        Stimuli.global().listen(BlockPlaceEvent.AFTER, blockPlaceAfterListener);
        Stimuli.global().listen(BlockUseEvent.EVENT, blockUseListener);
        Stimuli.global().listen(PlayerCommandEvent.EVENT, playerCommandListener);
        Stimuli.global().listen(PlayerChatEvent.EVENT, playerChatListener);
        Stimuli.global().listen(PlayerDamageEvent.EVENT, playerDamageListener);
        Stimuli.global().listen(PlayerDeathEvent.EVENT, playerDeathListener);
    }

    public void unregister() {
        if (!registered.compareAndSet(true, false)) {
            return;
        }

        Stimuli.global().unlisten(BlockBreakEvent.EVENT, blockBreakListener);
        Stimuli.global().unlisten(BlockPlaceEvent.BEFORE, blockPlaceBeforeListener);
        Stimuli.global().unlisten(BlockPlaceEvent.AFTER, blockPlaceAfterListener);
        Stimuli.global().unlisten(BlockUseEvent.EVENT, blockUseListener);
        Stimuli.global().unlisten(PlayerCommandEvent.EVENT, playerCommandListener);
        Stimuli.global().unlisten(PlayerChatEvent.EVENT, playerChatListener);
        Stimuli.global().unlisten(PlayerDamageEvent.EVENT, playerDamageListener);
        Stimuli.global().unlisten(PlayerDeathEvent.EVENT, playerDeathListener);
    }
}
