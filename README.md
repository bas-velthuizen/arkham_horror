# Arkham Horror (web)

A multiplayer web implementation of the **Arkham Horror 2nd Edition** board game
(Fantasy Flight, 2005 core set). Cooperative, 1–8 players, server-authoritative.

**Status:** scaffolding. See [`docs/`](docs/) for the design:
[rules & entities](docs/01-rules-and-entities.md) ·
[architecture](docs/02-architecture.md).

## Layout

| Module | Stack | Purpose |
|--------|-------|---------|
| `engine/` | Kotlin, no framework | The rules engine — a pure `(GameState, Command) → (Events, GameState)` function. Event-sourced, seeded RNG in-state. |
| `contracts/` | Kotlin | Wire-format DTOs shared by `app` and `frontend`. |
| `app/` | Kotlin + Spring Boot | Lobby, per-game session actor, PostgreSQL persistence, STOMP/WebSocket + REST transport. |
| `frontend/` | Vue 3 + TypeScript + Vite | Prompt-driven game client. |

## Prerequisites

- JDK 25 — the Gradle build auto-provisions a matching toolchain, so any recent
  JDK can *launch* it.
- Node.js 22+ (24+ recommended).
- PostgreSQL 16+ for running `app` (not needed to build/test).

## Common commands

### Backend (from repo root)

```bash
./gradlew build                 # compile + test all modules
./gradlew :engine:test          # test one module
./gradlew :engine:test --tests 'org.klavertje4.arkham.engine.SomeTest'   # one test
./gradlew :app:bootRun          # run the Spring Boot app (needs PostgreSQL)
```

### Frontend (from `frontend/`)

```bash
npm install
npm run dev          # Vite dev server on :5173, proxies /api and /ws to :8080
npm run build        # type-check (vue-tsc) + production build
npm run test         # Vitest
npm run lint         # ESLint (--fix)
```
