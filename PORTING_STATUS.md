# Skript-Fabric Porting Status

Last updated: 2026-03-06

## Goal
- Port `Skript` (Paper plugin) to a Fabric `1.21.8` server-side mod (Java 21, Mojang mappings).
- Keep behavior and package structure as close as possible to upstream Skript.
- Prioritize upstream language module porting first:
  - `src/main/java/org/skriptlang/skript/lang`

## Non-negotiable constraints
- Server-side only runtime.
- Client-side logic must stay inactive (`isClient` guard).
- Event integration target remains `Stimuli` for Fabric-side hooks.
- Bukkit plugin-hook compatibility is not a target.

## Current repository state
- Upstream language module imported:
  - `org.skriptlang.skript.lang` (61 files copied from upstream tree)
- Bukkit event type usage in language module replaced with server-side neutral context:
  - Added `org.skriptlang.skript.lang.event.SkriptEvent`
  - Removed direct `org.bukkit.event.Event` imports from language property/condition paths.
- Added compatibility shims required to compile `org.skriptlang.skript.lang` in this repo:
  - `ch.njol.*` minimal compatibility layer (parser/config/classinfo/log/pattern/utility stubs)
  - `org.skriptlang.skript.util.*` minimal utility/registry/event abstractions
  - `org.skriptlang.skript.registration.*` minimal syntax registry/info scaffolding
  - placeholder classes for `org.skriptlang.skript.common.*` and `org.skriptlang.skript.bukkit.base.types.*` references used by language module
- Main sources now compile successfully.
- Legacy tests tied to removed `org.skriptlang.skript.core.*` were removed.
- New language-focused test added:
  - `org.skriptlang.skript.lang.experiment.ExperimentDataTest`
- Latest verification:
  - `./gradlew build` passed.

## Important notes
- Current compatibility classes are intentionally minimal to unblock module-level compilation.
- They are not feature-complete replacements of upstream runtime semantics yet.
- Remaining port work is now mainly behavior fidelity work (not basic compile plumbing).

## Immediate next milestones
1. Replace compatibility stubs with real implementations package-by-package, starting from:
   - `ch.njol.skript.lang` parser/expression/runtime contracts
   - config node model used by `Entry*` and `Structure`
2. Introduce Fabric/NMS-backed event execution path and wire `SkriptEvent` context from server events.
3. Reintroduce incremental tests for language runtime behavior (parser/entry/structure/property) before event-layer work.

## Notes for next session
- Session rules remain in:
  - `AGENTS.md`
  - `RULES.md`
- Continue from language-module-first strategy; do not reintroduce Bukkit API dependencies.
- Keep Mojang mappings (`loom.officialMojangMappings()`).
