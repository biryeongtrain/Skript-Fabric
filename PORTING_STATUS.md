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
- Added first-pass upstream-aligned `ch.njol.skript.lang` core implementations:
  - Expanded `ch.njol.skript.lang.Expression` from stub to richer contract
  - Added `Loopable`, `Simplifiable`, and `ConvertedExpression`
  - Added `SkriptEvent` + `SkriptEventInfo` compatibility layer
  - Added `Statement` + `TriggerItem` minimal execution chain scaffolding
  - Added parser/runtime support APIs used by the above (`ParserInstance` current-event context, `Trigger` debug metadata, `SyntaxRegistry.EVENT`)
- Added second-pass execution-chain alignment work in `ch.njol.skript.lang`:
  - Added `ExecutionIntent`, `TriggerSection`, and `Effect` types (upstream-compatible class boundaries)
  - Updated `Trigger` to use legacy `ch.njol.skript.lang.SkriptEvent` as trigger owner/event descriptor
  - Updated `Condition` to extend `Statement` and execute via `run(...) -> check(...)`
  - Added parser section-stack compatibility in `ParserInstance` (`getCurrentSections`/`setCurrentSections`)
  - Reworked `ScriptLoader.loadItems(...)` to produce `List<TriggerItem>` through `Statement.parse(...)`
  - Ported `SimpleEvent` to a real `SkriptEvent` subclass
- Added section-oriented language scaffolding:
  - Added `Section`, `SectionSkriptEvent`, `EffectSection`, `EffectSectionEffect`
  - Added section-claim parser context (`Section.SectionContext`) and effect-section context toggle
  - Added return-flow compatibility types (`ReturnHandler`, `ReturnableTrigger`, `SectionExitHandler`)
  - `Effect.parse(...)` now resolves `EffectSection` and wraps it with `EffectSectionEffect`
- Main sources now compile successfully.
- Legacy tests tied to removed `org.skriptlang.skript.core.*` were removed.
- New language-focused test added:
  - `org.skriptlang.skript.lang.experiment.ExperimentDataTest`
- Latest verification:
  - `./gradlew build` passed (2026-03-06, after execution-chain refactor unit).

## Important notes
- Current compatibility classes are intentionally minimal to unblock module-level compilation.
- They are not feature-complete replacements of upstream runtime semantics yet.
- Remaining port work is now mainly behavior fidelity work (not basic compile plumbing).

## Immediate next milestones
1. Second-pass `ch.njol.skript.lang` port:
   - `SkriptParser`를 점진적으로 실제 파서 로직으로 대체
   - `ScriptLoader.loadItems(...)`를 실제 라인/노드 파싱 로직으로 확장 (현재는 minimal dispatch)
   - `ReturnHandler` stack과 section-trigger 실행 semantics를 upstream 수준으로 보강
2. Wire Fabric/Stimuli runtime to `ch.njol.skript.lang.SkriptEvent` trigger execution path.
3. Add regression tests for converted expressions, in-place changes, and event loading/dispatch behavior.

## Notes for next session
- Session rules remain in:
  - `AGENTS.md`
  - `RULES.md`
- Continue from language-module-first strategy; do not reintroduce Bukkit API dependencies.
- Keep Mojang mappings (`loom.officialMojangMappings()`).
