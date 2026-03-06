package org.skriptlang.skript.fabric.event.payload;

import net.minecraft.server.level.ServerPlayer;

public record PlayerCommandPayload(ServerPlayer player, String command) {
}
