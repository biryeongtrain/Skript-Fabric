# RULES

## Session Start Checklist
1. Read [PORTING_STATUS.md](/Users/qf/IdeaProjects/Skript-Fabric/PORTING_STATUS.md) first.
2. Continue from the latest "Immediate next milestones" item.
3. Preserve previous decisions unless explicitly changed by the user.

## Work Unit Discipline
1. Work in small, reviewable units.
2. After each unit:
   - run `./gradlew build` (or stronger relevant tests),
   - update [PORTING_STATUS.md](/Users/qf/IdeaProjects/Skript-Fabric/PORTING_STATUS.md),
   - commit that unit.
3. Do not batch unrelated changes into one commit.

## Package Strategy (Aligned to Upstream Skript)
1. Keep Fabric adapter/runtime code under `org.skriptlang.skript.fabric.*`.
2. Reserve `org.skriptlang.skript.*` for modern upstream-aligned abstractions/modules.
3. Reserve `ch.njol.skript.*` for legacy/core compatibility layers mirrored from upstream.
4. When adding classes, choose package by responsibility first:
   - platform bootstrap/runtime
   - event bridge/adapter
   - core parser/runtime/variables
   - compatibility shims
