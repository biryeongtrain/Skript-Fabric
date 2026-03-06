package org.skriptlang.skript.fabric.event;

import net.minecraft.world.InteractionResult;
import xyz.nucleoid.stimuli.event.EventResult;

enum SkriptEventResult {
    PASS,
    ALLOW,
    DENY;

    EventResult toStimuliEventResult() {
        return switch (this) {
            case PASS -> EventResult.PASS;
            case ALLOW -> EventResult.ALLOW;
            case DENY -> EventResult.DENY;
        };
    }

    InteractionResult toActionResult() {
        return switch (this) {
            case PASS -> InteractionResult.PASS;
            case ALLOW -> InteractionResult.SUCCESS;
            case DENY -> InteractionResult.FAIL;
        };
    }
}
