# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

A multiplayer web implementation of the **Arkham Horror 2nd Edition** board game
(Fantasy Flight, 2005 core set — no expansions). Cooperative, 1–8 players,
server-authoritative.

The project is in the **design stage**. There is no code yet — only the design
documents in `docs/`. Read them before doing anything else:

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
- **2** pre-selected investigators.
- Card content: model the full **schema**, hand-author a **small playable
  subset** now; bulk transcription of the ~230 base-set cards is a later data
  task.
- **Real** final battle (pooled-successes rounds), not a placeholder.
- Full 9-neighborhood board, all 5 turn phases, gates/monsters/combat, all
  victory + awaken conditions.

Engine build-order steps 1–8 in `docs/02-architecture.md` are all pure `engine`
work (no Spring) and are where coding starts.

## Build & test commands

None yet — no build tooling has been scaffolded. When it is:

- Backend: `./gradlew check` runs engine + app tests; a single test via
  `./gradlew :engine:test --tests 'FullyQualifiedTestName'`.
- Frontend: `npm run test` (Vitest), `npm run build` (Vite).

Update this section once the build files exist.
