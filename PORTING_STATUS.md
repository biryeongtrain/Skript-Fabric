# Skript-Fabric Porting Status

Last updated: 2026-03-06

## Goal
- Port `Skript` (Paper plugin) to a Fabric `1.21.8` server-side mod (Java 21, Mojang mappings).
- Keep behavior as close as possible to upstream Skript.
- Do not port Bukkit plugin-hook integrations (Vault/WorldGuard/etc.).

## Non-negotiable constraints
- Server-side only runtime.
- Client-side logic must stay inactive (`isClient` guard).
- Event integration should be based on `Stimuli` (`xyz.nucleoid:stimuli`).

## Current repository state
- Fabric template project initialized with Loom and official Mojang mappings.
- Added Stimuli dependency and metadata dependency:
  - `xyz.nucleoid:stimuli:0.5.2+1.21.8`
- Added platform-independent core runtime boundary under `org.skriptlang.skript.core.*`:
  - `core.event` (`CoreEvent`, `CoreEventKey`, `CoreEventRegistry`, `CoreEventResult`)
  - `core.trigger` (`CoreTrigger`, `CoreTriggerRegistry`)
  - `core.runtime` (`SkriptCoreRuntime`)
  - `core.script` (`CoreScriptLoader`, `MinimalScriptParser`, `ParsedScriptTrigger`)
- Refactored package layout to upstream-aligned namespace:
  - `org.skriptlang.skript.fabric` (entrypoint)
  - `org.skriptlang.skript.fabric.bootstrap`
  - `org.skriptlang.skript.fabric.runtime`
  - `org.skriptlang.skript.fabric.event`
- Added bootstrap/runtime/event bridge skeleton:
  - `SkriptBootstrap`
  - `SkriptRuntime`
  - `StimuliEventBridge`
  - `SkriptEventDispatcher`
  - `SkriptEventResult`
- Wired lifecycle:
  - register runtime on `ServerLifecycleEvents.SERVER_STARTING`
  - unregister runtime on `ServerLifecycleEvents.SERVER_STOPPED`
- Wired initial Stimuli global listeners:
  - `BlockBreakEvent`
  - `BlockPlaceEvent.BEFORE / AFTER`
  - `BlockUseEvent`
  - `PlayerCommandEvent`
  - `PlayerChatEvent`
  - `PlayerDamageEvent`
  - `PlayerDeathEvent`
- Dispatcher now maps Stimuli events to core runtime dispatch with typed Fabric payload records.
- Replaced hard-coded event enum routing with dynamic event-key registry:
  - Event dispatch now keyed by `CoreEventKey` string ids (e.g. `fabric:block_break`)
  - Script parser resolves `on ...:` headers through runtime alias registry (`CoreEventRegistry`)
  - New event aliases can be registered without editing parser enum code
- Added external registration API for other mods:
  - `org.skriptlang.skript.fabric.api.SkriptFabricApi`
  - supports `registerEvent(...)`, `registerTrigger(...)`, `resolveEventAlias(...)`
- Runtime now loads `.sk` files from `config/skript-fabric/scripts` on server start and registers parsed triggers.
- Minimal parser currently supports `on ...:` headers for core MVP events and action lines:
  - `cancel event` -> `DENY`
  - `allow event` / `uncancel event` -> `ALLOW`
- Added minimal `send ...` effect support in parser/loader path:
  - `send "text"` (and unquoted fallback) is parsed and sent to the event player context.
- Added initial unit tests for core trigger dispatch ordering and pass-through behavior.
- Added parser unit tests for known/unknown header handling.
- Added parser test for dynamically registered custom event alias.

## Why this shape first
- Preserves a clean seam between:
  - platform event ingestion (`StimuliEventBridge`)
  - future Skript trigger execution engine (`SkriptEventDispatcher`)
- Allows incremental implementation of Skript semantics without rewriting event registration repeatedly.

## Immediate next milestones
1. Expand parser from minimal shell toward Skript-compatible block semantics and effects.
2. Start with MVP syntax parity:
   - core events: join/quit (non-Stimuli fallback if needed), block break/place/use, command/chat, death/damage
   - core effects: message/broadcast, variable set/delete, cancel event (partial: `send` + cancel/allow wired)
3. Add Fabric GameTest-based integration tests for the implemented events/effects.

## Notes for next session
- Upstream Skript reference repo: `https://github.com/SkriptLang/Skript`.
- Stimuli Maven metadata confirms `0.5.2+1.21.8` exists and matches target MC version.
- Keep Mojang mappings (`loom.officialMojangMappings()`), use mixins only where Fabric API/Stimuli cannot cover behavior.
- Important mapping note: in this repo (`officialMojangMappings`), Stimuli event signatures use Mojang names (e.g. `ServerPlayer`, `InteractionResult`) instead of Yarn names.
- Extensibility note: event matching is no longer enum-hardcoded; parser uses runtime alias resolution via `CoreEventRegistry`.
- Session persistence rules are now codified in:
  - `AGENTS.md`
  - `RULES.md`
- Latest verification:
  - `./gradlew build` (passed, includes JUnit tests)
