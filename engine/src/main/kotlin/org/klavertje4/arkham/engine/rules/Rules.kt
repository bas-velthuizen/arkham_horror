/**
 * Phase handlers and rule resolution — skill checks, movement, encounters,
 * combat, the Mythos phase, closing/sealing gates, and the final battle.
 *
 * Empty in milestone-1 step 1. Each subsequent build-order step
 * (`docs/02-architecture.md` §7, steps 2–8) drops its rules in here, invoked
 * from `Engine.step` / `Engine.apply`:
 *
 * - step 2 — skill-check core (the most reused mechanic)
 * - step 3 — Setup / Upkeep / Movement
 * - step 4 — Mythos (gate open, doom, monster spawn + movement, surge)
 * - step 5 — Arkham & Other World encounters
 * - step 6 — combat & evade
 * - step 7 — close / seal gates, victory A & B
 * - step 8 — awaken conditions, final battle, victory C / defeat
 */
package org.klavertje4.arkham.engine.rules
