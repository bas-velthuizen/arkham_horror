# AGENTS.md

Guidance for AI coding agents (OpenCode, Claude Code, and others) working in this
repository. This is the single source of truth — `CLAUDE.md` just imports it.

## What this is

A multiplayer web implementation of the **Arkham Horror 2nd Edition** board game
(Fantasy Flight, 2005 core set — no expansions). Cooperative, 1–8 players,
server-authoritative.

The project is early: **module scaffolding is in place, no rules are implemented
yet**. Read the design docs before doing anything else:

- `docs/01-rules-and-entities.md` — the distilled AH2e ruleset and the domain
  model we will implement.
- `docs/02-architecture.md` — the technical architecture, module layout, and the
  milestone-1 build order.

## Working process (the user's chosen sequence)

1. Rules & entities  →  2. Architecture  →  3. Code + tests.

Do not jump ahead. The architecture doc is still under revision at the user's
request; confirm its state before writing code. Design decisions are settled via
short, explicit questions to the user, and the answers are recorded in the docs.

## Stack

- **Backend:** Kotlin + Spring Boot (4.1.x), Java 21, Gradle multi-project
  (Kotlin DSL). PostgreSQL.
- **Frontend:** Vue 3 (`<script setup>`, Composition API) + TypeScript + Vite +
  Pinia + Vue Router.
- **Real-time:** STOMP over WebSocket; REST for lobby/auth.

Default to this stack (Kotlin/Spring Boot backend, Vue/TypeScript frontend) when
scaffolding, adding features, or proposing architecture, unless the user says
otherwise for a specific task.

## Architecture in brief (see `docs/02-architecture.md` for detail)

Four Gradle modules:

- **`engine`** — pure Kotlin, *no framework dependencies*. The rulebook as code:
  `(GameState, Command) → (List<Event>, GameState)`. Event-sourced. The
  **seeded RNG lives inside `GameState`**, so a game is fully reproducible from
  its `seed` plus the command list — this is the basis of the scenario tests.
  Static game content (investigators, monsters, cards, board graph, Ancient Ones)
  is loaded from JSON resources into an immutable, per-game-versioned registry,
  never from the database.
- **`app`** — Spring Boot. One **`GameSession` actor per game** serializes all
  command processing (no in-game races). Persists an event log + periodic
  snapshots in PostgreSQL. Redacts hidden information (deck/monster-cup order →
  counts only) before broadcasting; everything else in Arkham Horror is open.
- **`contracts`** — shared DTOs; generates the frontend's TypeScript types.
- **`frontend`** — **prompt-driven UI**: the game snapshot carries an `awaiting`
  field (which seat must act, and the legal option space); the client renders the
  matching affordance/dialog only when the local player is the one to decide.

Central concepts: **Command** (a player intent, tagged with `seat`), **Event**
(an immutable fact carrying already-resolved dice), **PendingPrompt** (what input
the engine is blocked on). Engine loop: `run()` auto-advances via `step()` until
a prompt is required or the game ends; `apply(command)` validates against
`awaiting`, emits events, then `run()`s to the next decision point.

## Milestone 1 scope (confirmed with the user)

- Ancient One: **Yig** (schema supports the rest).
- **2** pre-selected investigators: Kate Winthrop and Joe Diamond.
- Card content: model the full **schema**, hand-author a **small playable
  subset** now; bulk transcription of the ~230 base-set cards is a later data
  task.
- **Real** final battle (pooled-successes rounds), not a placeholder.
- Full 9-neighborhood board, all 5 turn phases, gates/monsters/combat, all
  victory + awaken conditions.

Engine build-order steps 1–8 in `docs/02-architecture.md` are all pure `engine`
work (no Spring) and are where coding starts.

## Build & test commands

Backend — Gradle multi-project (Kotlin DSL), wrapper committed. Java 25 toolchain
is **auto-provisioned** by the `foojay-resolver-convention` plugin, so any recent
local JDK can launch the build. Kotlin 2.3 tops out at JVM target 25 — keep the
Java and Kotlin targets equal or the JVM-target-consistency check fails.

```bash
./gradlew build                                              # compile + test everything
./gradlew :engine:test                                       # one module
./gradlew :engine:test --tests 'org.klavertje4.arkham.engine.FooTest'   # one test
./gradlew :app:bootRun                                       # run the app (needs PostgreSQL)
```

Frontend (from `frontend/`): `npm install`, then `npm run dev` / `npm run build`
(type-checks with vue-tsc) / `npm run test` (Vitest) / `npm run lint`.

The `*SmokeTest` / `*.smoke.spec.ts` files exist only to prove the test stacks
are wired — delete them as real tests land.

## Conventions

- Base package `org.klavertje4.arkham`; version catalog in `gradle/libs.versions.toml`.
- Shared subproject config (toolchain, JUnit Platform, Kotest) is in the root
  `build.gradle.kts` `subprojects {}` block; module build files only declare
  their own plugins and dependencies.
