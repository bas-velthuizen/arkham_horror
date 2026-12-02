# Arkham Horror — Architecture

Phase 2. Builds on `01-rules-and-entities.md`. Locks in the technical design
before we write code.

**Milestone-1 decisions (confirmed):** Ancient One = **Yig**; **2** pre-selected
investigators (Kate Winthrop, Joe Diamond); card content = **schema + small
playable subset** now, bulk transcription later; **real** final battle.

---

## 1. Guiding principles

1. **Server-authoritative.** Clients render state and send *intents*. The server
   is the only place rules are enforced and randomness happens.
2. **The rules engine is a pure function.** `(GameState, Command) → (List<Event>,
   GameState)`. No Spring, no I/O, no wall-clock, no `Random.nextInt()` outside a
   seeded generator that lives *in* the state. This is what makes the ruleset
   testable and games replayable.
3. **Event-sourced games.** The event log is the source of truth; state is a
   fold over events. Enables resume, replay, audit, and time-travel debugging.
4. **Static content is data, not code.** Investigators, monsters, cards, the
   board graph, Ancient Ones — all loaded from resource files into an immutable
   registry, referenced by string id.
5. **One game processes commands serially.** Per-game single-threaded execution
   removes all in-game race conditions.

---

## 2. Module layout

Gradle multi-project build (Kotlin DSL):

```
arkhamhorror/
├── engine/          Pure Kotlin. No framework deps. The rulebook, as code.
│   ├── model/           GameState, Investigator, Monster, Gate, Board, …
│   ├── content/         Content registry + resource loaders (JSON)
│   ├── command/         Command sealed hierarchy (player intents)
│   ├── event/           Event sealed hierarchy (what happened)
│   ├── rules/           Phase handlers, skill checks, combat, movement, …
│   ├── prompt/          PendingPrompt hierarchy (what input is awaited)
│   └── Engine.kt        step() / apply(command) entry points
│
├── app/             Spring Boot 4.1. Wiring, transport, persistence, lobby.
│   ├── lobby/           Game creation, join, seat/ready, start
│   ├── game/            GameSession actor, command intake, snapshot push
│   ├── ws/              STOMP config, subscriptions, per-player redaction
│   ├── rest/            REST controllers (lobby, game list, auth)
│   ├── persistence/     JPA entities, event/snapshot repositories
│   └── security/        Lightweight token-based player identity
│
├── contracts/       Shared DTO definitions + generated TypeScript types.
│
├── frontend/        Vue 3 + TS + Vite. Pinia store, STOMP client, board UI.
│   ├── src/api/         REST + STOMP clients
│   ├── src/stores/      Pinia: session, lobby, game
│   ├── src/views/       LobbyView, GameView
│   └── src/components/  BoardMap, InvestigatorPanel, PhaseTracker,
│                        EncounterDialog, CombatDialog, CheckDialog, LogPanel
│
└── docs/
```

`engine` has **zero** dependencies beyond the Kotlin stdlib and a JSON library
(kotlinx.serialization). `app` depends on `engine` and `contracts`. `frontend`
consumes `contracts`' generated types.

---

## 3. The engine

### 3.1 State shape

```kotlin
data class GameState(
    val id: GameId,
    val seed: Long,
    val rng: RngState,                 // seeded, advances deterministically
    val content: ContentRef,           // id of the loaded content set (version)
    val phase: Phase,                  // UPKEEP | MOVEMENT | ARKHAM_ENCOUNTERS |
                                       // OTHER_WORLD_ENCOUNTERS | MYTHOS |
                                       // FINAL_BATTLE | GAME_OVER
    val turn: Int,
    val firstPlayerSeat: Int,
    val activeSeat: Int,               // whose sub-turn within the phase
    val phaseProgress: PhaseProgress,  // per-phase bookkeeping (seats done, …)
    val investigators: List<InvestigatorState>,   // indexed by seat
    val stack: List<Frame>,            // resolution stack, top = last (§3.6)
    val board: BoardState,             // gates, monsters, clues, markers per area
    val doomTrack: DoomTrack,
    val terrorLevel: Int,
    val outskirts: List<MonsterId>,
    val sky: List<MonsterId>,
    val monsterCup: List<MonsterId>,   // order hidden from clients
    val gateStack: List<GateMarkerId>, // order hidden
    val decks: Decks,                  // draw/discard piles; order hidden
    val activeEnvironment: MythosCardId?,
    val activeRumor: RumorState?,
    val awaiting: PendingPrompt?,       // null ⇒ engine can auto-advance
    val outcome: Outcome?,             // null until GAME_OVER
)
```

Everything is an immutable `data class`. A "reducer" copies with changes.

### 3.2 Command / Event / Prompt

- **Command** — a player intent, always tagged with the acting `seat`. Examples:
  `SetSliders`, `MoveTo`, `EndMovement`, `ChooseArea`, `EnterGate`,
  `ChooseFightOrEvade`, `DeclareCombatItems`, `SpendClue`,
  `StopSpendingClues`, `AttemptCloseGate`, `SealWithClues`, `SealWithElderSign`,
  `EndPhaseAction`, `CastSpell`, `TradeItems`, `FinalBattleAttack`.
- **Event** — an immutable fact. `GateOpened`, `DoomAdvanced`, `MonsterSpawned`,
  `MonsterMoved`, `CheckRolled(dice, successes)`, `ClueSpentOnCheck(die)`,
  `CheckResolved(passed)`, `SanityLost`, `GateClosed`,
  `TerrorRose`, `InvestigatorDevoured`, `PhaseAdvanced`, `AncientOneAwakened`,
  `GameEnded`. Events carry *resolved* values (dice already rolled) so replay is
  deterministic without re-rolling.
- **PendingPrompt** — describes required input: the `seat`, a discriminated
  `type`, and the legal option space (e.g. `MovementPrompt(seat, pointsLeft,
  reachable: Set<AreaId>)`, `FightOrEvadePrompt(seat, monsterId, canFlee)`,
  `SpendCluePrompt(seat, kind, dice, successes, difficulty, cluesAvailable)`,
  `SliderPrompt(seat, current, maxStops)`, `ChooseAreaPrompt(seat, reason,
  choices)`).

### 3.3 The loop

```kotlin
class Engine(val content: Content) {   // bound to the game's content set
    fun newGame(id: GameId, seed: Long, investigators: List<InvestigatorId>): Pair<GameState, List<Event>>

    /** Advance until input is required or the game ends. */
    tailrec fun run(s: GameState, sink: MutableList<Event>): GameState =
        if (s.awaiting != null || s.phase == Phase.GAME_OVER) s
        else run(step(s, sink), sink)

    /** Exactly one automatic transition (spawn a monster, move to next seat,
        roll the Mythos card, …). */
    fun step(s: GameState, sink: MutableList<Event>): GameState

    /** Validate a player command against s.awaiting, apply it, then run(). */
    fun apply(s: GameState, cmd: Command): Result<Pair<GameState, List<Event>>>
}
```

`Engine` is a class bound to one immutable `Content`, because rules need the
board graph and investigator sheets; the `GameSession` holds the engine for its
game's content version. Rules reach the content through a `RuleContext`
(content + event sink) passed to every frame call.

`apply` rejects a command that doesn't match `awaiting` (wrong seat, illegal
option, stale). On success it emits events, clears/replaces `awaiting`, and calls
`run` to fast-forward through all automatic steps until the next decision point.

### 3.4 Randomness

`RngState` wraps a splittable PRNG (e.g. a small xoshiro/`SplittableRandom`-style
implementation kept in-tree so it's identical on replay). Every draw/roll pulls
from `state.rng` and stores the advanced state back. Given `seed` + the command
list, the entire game is reproducible — the backbone of scenario tests.

### 3.5 Content registry

```
engine/src/main/resources/content/base/
├── board.json           areas, edges (with black/white arrows), neighborhoods,
│                         Other Worlds (+ encounter symbols), city-limits
├── investigators.json    stats, sliders, focus, home, fixed/random possessions
├── monsters.json         both marker sides + abilities
├── ancient-ones.json     Yig (+ schema for the rest)
├── gate-markers.json     16 markers: Other World + close modifier + dimension
├── mythos.json           subset now; schema supports full deck
├── locations/*.json      9 neighborhood decks (subset now)
├── gate-encounters.json  (subset now)
├── location-abilities.json  St. Mary's and Arkham Asylum (step 5)
└── cards/*.json          common/unique/spell/skill/ally (subset now)
```

Loaded once at startup, validated against schema, exposed as an immutable
`Content` object. A `contentVersion` string is stored on the game so an
in-progress game keeps its content even if files change.

Card **effects** that can't be pure data (branching encounters, "a gate
appears") are expressed as a small interpreted effect DSL, or — for the initial
subset — registered Kotlin handlers keyed by card id. The DSL can come later; the
handler map is enough for milestone 1.

**Decision (step 5):** encounter cards and location abilities use a small
**data vocabulary** of effects in JSON (see step 5 below), so transcribing the
full decks later is pure data entry. Kotlin handlers keyed by card id remain the
fallback for cards the vocabulary can't express; Mythos abilities stay handlers
(`MythosAbilities`).

### 3.6 The resolution stack

**Decision (step 2):** rules that resolve over several steps or prompts run as
**frames** on a resolution stack, `GameState.stack` (top = last), rather than as
a single pending check tagged with its purpose. Arkham Horror nests routinely
(an encounter starts a combat, a spell cast in combat is a Lore check, and the
encounter text continues afterwards), so a stack is cheaper than encoding the
parent's context into every purpose.

```kotlin
interface Frame {
    fun step(s: GameState, ctx: RuleContext): GameState                // one automatic transition
    fun apply(s: GameState, cmd: Command, ctx: RuleContext): GameState // answer to s.awaiting
    fun onChildResult(s: GameState, r: FrameResult, ctx: RuleContext): GameState
}
```

- While the stack is non-empty, `Engine.step` delegates to the top frame and
  `Engine.apply` routes the awaited command to it.
- **Phases are frames too (step 3).** Entering a phase pushes a
  `SeatOrderFrame`, which runs that phase's per-investigator frame for each seat
  clockwise from the First Player. So an **empty stack means the current phase
  is over**, and `step` enters the next one. Phases without rules yet push
  nothing and pass straight through.
- A frame records its progress by replacing itself on top, starts a sub-rule by
  pushing a child frame, and finishes by popping with a typed `FrameResult`
  (e.g. `CheckResult`), which is handed to the frame below it.
- `Frame` is a plain interface, not sealed, so frames live beside the rules that
  own them and tests can define their own. Persisting snapshots (step 9) will
  need the frame types registered for polymorphic serialization.

**Skill checks (`CheckFrame`)** follow `01-rules-and-entities.md` §4–5. Roll
`max(0, skill + modifier)` dice, then prompt with `SpendCluePrompt` **only while
spending can help**: the investigator has clues *and* the check is still
failing. A check where extra successes count (the final battle) sets
`offerCluesWhenPassed` to keep offering clues after it passes.

**Investigator state** holds a copy of the sheet's slider tracks plus the
slider positions, and derives the six skills from them. It also holds Focus,
Sanity/Stamina, money, clues, position, delayed / explored markers, the sheet's
ability, and a single `Blessing` (NONE / BLESSED / CURSED, so blessed and cursed
can't both be set). Possessions arrive with the card decks.

**Setup, Upkeep and Movement (step 3):**

- **Setup** is its own phase (`Phase.SETUP`) before turn 1. `Engine.newGame`
  places each investigator at home with the sheet's resources and puts a clue
  token on every unstable location (except one a sheet excludes, such as Kate
  Winthrop's Science Building). Then each seat places sliders freely.
- **Upkeep** runs in seat order, one prompt at a time (a single seat is ever
  awaited). An investigator whose Lost-in-Time-and-Space turn is over picks any
  Arkham area to return to, then everyone moves sliders up to Focus stops.
  Submitting the current positions keeps them.
- **Arkham movement is one step at a time:** `MoveTo(adjacentArea)` costs one
  point, `EndMovement` stops, and running out of points stops automatically.
  Monster evade/fight (step 6) then slots in between steps. Clue tokens are
  picked up automatically where movement ends; leaving an area loses the
  explored marker. A delayed investigator stands up instead of moving.
- **Other World movement** is automatic: area 1 → area 2 → back through an open
  gate to that world (choosing if there are several; an explored marker is
  taken), or Lost in Time and Space (delayed) if there is none.
- **Investigators:** Kate Winthrop and Joe Diamond, transcribed from photos of
  their sheets (`docs/*-front.jpg`). Joe's Hunches (two dice per clue spent) is
  implemented in `CheckFrame`; Kate's Science! in step 4.

**Mythos (step 4):**

- **State.** `BoardState` holds clues, open gates (location → gate marker),
  monsters (marker → area, including the Sky and the Outskirts), elder signs
  and closed locations. `GameState` adds the Ancient One, doom, terror, the
  monster cup, the gate-marker stack and the Mythos deck (`MythosState`: draw
  pile, discards, the Environment and Rumor in play). Monster *kinds* are
  content (`MonsterId`); the cup and board hold *markers* (`cultist-3`).
- **Setup** shuffles the gate markers and the Mythos deck and fills the cup
  (mask monsters only for an Ancient One that uses them). After the sliders,
  the first Mythos card resolves like any other, except Rumors are discarded
  and redrawn (without reshuffling them back in: if only Rumors are left, no
  first card resolves).
- **The phase** is a `MythosFrame`: draw → gate → clue → move monsters →
  ability. A gate opening adds doom, draws a marker, discards the clues there
  and draws investigators through (delayed); then a monster appears (two from
  5 players). An open gate there means a **surge** (`SurgeFrame`); the first
  player places monsters that don't split evenly. An elder sign, or Kate
  Winthrop standing there (Science!), stops the gate. The clue token is
  optional (`ChooseInvestigatorPrompt` with `mayDecline`): a lone
  investigator on the clue location decides for themselves; with several, the
  first player picks who takes it, or leaves it.
- **Monster limit / Outskirts / terror** follow `01-rules-and-entities.md` §4.
  Shop closures are content (`closesAtTerror` on the location in `board.json`).
  Returning an Ally at each terror step waits for the Ally deck.
- **Monster movement** (`MonsterMovementFrame`): normal, fast, stationary and
  flying per the rulebook; unique monsters by handler (`UniqueMovement`:
  Chthonian, Hound of Tindalos). Ties (flying Sneak ties, equally near Hound
  targets) are the first player's choice.
- **Card abilities** are Kotlin handlers keyed by card id (`MythosAbilities`).
  Implemented: Big Storm Sweeps Arkham!, Feds Raid Arkham!, Icy Conditions.
  Other cards only open their gate, place their clue and move monsters. A new
  Environment replaces the one in play; a Rumor drawn while one is in play is
  discarded. Rumor pass/fail conditions come later.
- **Awakening.** Step 4 detects every awaken condition it can trigger: doom
  track full, too many gates, no gate markers, empty cup, and terror 10 with
  twice the normal monster limit. Awakening fills the doom track, clears the
  resolution stack and enters `Phase.FINAL_BATTLE`, where `Engine.run` stops
  until step 8 implements the battle. `awaken` never returns: it throws
  `AncientOneAwoke` carrying the awakened state, which `Engine` catches around
  every frame call, so no rule can carry on after the Ancient One wakes.
- **Deferred to step 6:** monsters interrupting investigator movement. (The
  fate of an investigator a Chthonian drops to 0 Stamina arrived in step 5.)
- **Content** (`monsters.json`, `gate-markers.json`, `ancient-ones.json`,
  `mythos.json`) was first transcribed from memory and was **verified** against
  the physical components on 2026-10-08. Rumors name the street of their
  activity (`activityAt`) and have no clue location.
- Test fixtures with an empty Mythos deck and discard pile skip the phase.

**Encounters (step 5):**

- **Decisions (confirmed):** effects are a data vocabulary plus Kotlin
  handlers for odd cards; the card subset avoids items, spells, allies,
  skills and monsters (they arrive with steps 6 and 11); the fates at 0 Sanity
  or Stamina are implemented now; of the location abilities, only the healing
  ones (St. Mary's Hospital, Arkham Asylum) are in; a devoured investigator is
  replaced by their player.
- **Effect vocabulary** (`content.Effect`, JSON tagged by `"type"`): `check`
  (skill, modifier, difficulty, then `pass` / `fail` effects), `choose` (options
  with an optional money/clue `cost`; only affordable ones are offered, a single
  one is taken without asking), `gain` / `lose` (money, clues, Sanity, Stamina;
  a `lose` happens all at once), `restore` (Sanity and/or Stamina to maximum),
  `delayed`, `lostInTimeAndSpace`, `blessed`, `cursed` (the two cancel),
  `returnToArkham` (Other World only), and `gateAppears` / `moveToStreet`
  (Arkham only). The loader rejects an effect used where it can't work.
- **Content.** `locations/<deck>.json` holds each neighborhood's cards, one
  entry per location; `gate-encounters.json` the gate deck (a colour, entries
  for named Other Worlds, and an "Other" entry); `location-abilities.json` the
  abilities. Every Other World must match some gate card's colour. The step-5
  cards are **unverified placeholders** shaped like base-set cards, to be
  replaced by real cards that fit the vocabulary.
- **Arkham Encounters** (`ArkhamEncounterFrame`): only investigators on a
  location. An open gate draws them through to its first area (not delayed)
  unless they hold an explored marker (then closing the gate is step 7). With
  no gate, the neighborhood's deck is shuffled and a card drawn — so location
  decks need no state — and its entry resolves in an `EffectFrame`. At a
  location with an ability, a `ChooseOptionPrompt` offers the encounter first,
  then the affordable ability options.
- **Other World Encounters** (`OtherWorldEncounterFrame`): gate cards are
  drawn from `GameState.gateDeck` (shuffled at setup) until one's colour
  matches the world; every drawn card goes to the bottom. Its entry for the
  world, or its "Other" entry, resolves in an `EffectFrame`. Returning to Arkham
  (by movement or an encounter) is `ReturnToArkhamFrame`.
- **Fates** (`InvestigatorRules.meetFate`), checked whenever Sanity or Stamina
  is lost: both at 0 → **devoured**; otherwise outside Arkham → **lost in time
  and space** (delayed, at least 1 of each); 0 Sanity → **insane** (Arkham
  Asylum, 1 Sanity); 0 Stamina → **unconscious** (St. Mary's, 1 Stamina). Half
  the clue tokens (rounded down) are discarded; items wait for the decks. A
  fate, or a gate appearing on the investigator, ends the encounter.
- **Devoured** investigators keep their seat but sit out (skipped by every
  phase, ignored by monsters and gates) until the next Upkeep, where the player
  picks a replacement from the investigators neither in play nor devoured
  (`ChooseNewInvestigatorPrompt`): set up at home as at the start, placing
  sliders freely. With none left the seat is out; if every seat is devoured
  and none is left, the investigators **lose** (`endInDefeat`, which interrupts
  like awakening).

**Combat (step 6) — decisions:**

- **Prompt:** a dedicated `FightOrEvadePrompt(seat, monster, inCombat,
  canFlee)`, answered by `Fight` or `Evade`, so the client knows which monster
  it faces; used both when meeting a monster during movement (`inCombat`
  false) and inside combat (`Evade` flees).
- **Frames:** `MeetMonstersFrame` deals with each monster in an area once
  (in marker order), when the investigator leaves it or ends movement there;
  `CombatFrame` runs Horror check → fight/flee. Any combat ends movement;
  evading every monster lets them move on. A delayed investigator doesn't move,
  so meets no monsters. Defeated monsters become `monsterTrophies` (Endless
  ones go back to the cup).
- **Monster abilities:** only the keywords — Ambush, Endless, Nightmarish X,
  Overwhelming X. Monsters' own rules text (Dimensional Shambler, Nightgaunt,
  Maniac, …) is deferred; the mask monsters never enter Yig's cup.
- **Weapons and spells** move to step 12 with possessions. Until then
  Resistance/Immunity and Undead have no effect.
- **No `monsterAppears` encounter effect yet** (no current card needs it).

**Close and seal (step 7) — decisions:**

- **Frame:** `CloseGateFrame`, in the Arkham Encounter of an investigator with
  an explored marker on an open gate. `CloseGatePrompt` is answered by
  `AttemptCloseGate(Lore or Fight)`, `SealGatePrompt` (offered with 5+ clues
  after closing) by `SealWithClues`; both are declined with `EndPhaseAction`.
- **Closing** takes the gate marker as a gate trophy, returns same-symbol
  monsters to the cup and discards explored markers there.
- **Victory** A (no open gates, gate trophies ≥ seats) and B (6 elder signs)
  are checked after the seal decision.
- **Elder Sign item** sealing moves to step 12 with possessions; until then
  nothing lowers doom.
- **Devoured investigators' gate trophies** pass to the replacement and count
  toward victory A (also when the seat has no replacement).
  **To revisit after step 13:** check this against the rulebook;
  `01-rules-and-entities.md` only says a devoured investigator discards
  everything except unspent trophies.

**Final battle (step 8) — decisions:**

- **Frame:** `awaken` leaves a `FinalBattleFrame` on the stack: entry, then
  rounds of refresh (sliders, First Player passes), attack and Yig's attack. It
  uses the existing slider and clue prompts; no new commands.
- **Pooled successes:** every full set (one per seat, eliminated ones
  included) removes a doom token, so one roll can remove several; the
  remainder carries over, also between rounds.
- **A devoured seat not yet replaced** when Yig wakes is out.
- **Attacking is not optional:** every survivor rolls.
- **Yig's sleeping rules** are in (`Yig.kt`): a doom token when a Cultist is
  defeated or an investigator is lost in time and space; Cultists have combat
  rating +0 and 4 combat damage.

---

## 4. The app layer

### 4.1 GameSession — the per-game actor

Each active game is owned by one `GameSession` that serializes all mutation:

```
incoming Command ─▶ [ bounded channel ] ─▶ single consumer coroutine
                                              │  Engine.apply(state, cmd)
                                              │  persist events (+ snapshot every N)
                                              ▼
                                     redact & broadcast snapshot
```

Implemented with a Kotlin coroutine + `Channel`, or a single-thread executor.
Sessions live in an in-memory `GameSessionRegistry`; an idle session is
evicted and rehydrated from the event log on next access.

### 4.2 Persistence (PostgreSQL)

| table | purpose |
|-------|---------|
| `game` | id, status, seed, content_version, ancient_one, created/updated |
| `game_player` | game_id, seat, user_id, investigator_id, connected |
| `game_event` | game_id, seq (PK with game_id), type, payload `jsonb`, at |
| `game_snapshot` | game_id, thru_seq, state `jsonb` — periodic fold cache |
| `app_user` | id, display_name, token_hash |

Rehydration: load latest snapshot ≤ target seq, fold remaining events. Snapshot
every ~25 events and on graceful shutdown.

### 4.3 Transport

- **REST** (`/api`): register/login (name + token), create game, list/join
  games, lobby seat/ready/investigator selection, start game, fetch a full
  snapshot (reconnect).
- **STOMP over WebSocket** (`/ws`, SockJS fallback):
  - subscribe `/topic/game/{id}` → receives redacted `GameSnapshot` + `Event[]`
    deltas.
  - send `/app/game/{id}/command` → a `Command` envelope.
  - subscribe `/user/queue/errors` → command rejections.
  - lobby updates on `/topic/lobby` and `/topic/game/{id}/lobby`.

### 4.4 Redaction

Arkham Horror is open-information *except* the order of face-down decks and the
monster cup. The redactor projects `GameState` → `GameSnapshot` by replacing
`monsterCup`, `gateStack`, `gateDeck`, and each deck's draw pile with **counts
only**, and by dropping `seed` and `rng`: from those a client could replay the
generator and predict every future roll, draw and shuffle. Everything else (all investigators' items, clues, positions) is sent to everyone.

### 4.5 Identity

Milestone 1: a player POSTs a display name, gets an opaque token (stored
client-side), which maps to an `app_user`. Token in the STOMP `CONNECT` header.
No passwords/OAuth yet; the seam is there to add Spring Security later.

### 4.6 Worked example — the Mythos phase

The Mythos phase is **entirely engine-controlled**. The `GameSession` never
"runs" the phase; it just pumps `run()` and relays whatever `run()` blocks on.
Every draw and roll comes from the seeded RNG inside `GameState`, so the whole
phase replays identically from the event log. The engine only pauses where the
rulebook hands a decision to a player — a `PendingPrompt` targeted at a specific
seat (usually the first player).

Prompt points that can arise during Mythos:

- **Monster surge** placement when the number to place exceeds the monster limit
  ("players decide", else first player).
- **Clue token** on a location holding more than one investigator (they decide
  who takes it, else first player).
- **Timing conflicts** between simultaneous effects (first player decides).
- **Card effects** (some Headlines / Rumors) that require a target or choice.

If none of these apply, the phase resolves in a single unbroken `run()` and
flows straight into the next turn's Upkeep.

```mermaid
sequenceDiagram
    autonumber
    participant C1 as First player (client)
    participant CN as Other clients
    participant GS as GameSession (per-game actor)
    participant ENG as Engine (pure fn)
    participant DB as Event log / snapshots

    Note over GS,ENG: Phase IV done → step() sets phase = MYTHOS, awaiting = null

    GS->>ENG: run(state)
    activate ENG
    ENG->>ENG: step: draw Mythos card from state.rng → MythosCardDrawn
    ENG->>ENG: step: target location has no gate & no elder sign
    ENG->>ENG: DoomAdvanced (open gates)
    alt doom track now full
        ENG->>ENG: AncientOneAwakened → phase = FINAL_BATTLE (Mythos aborts)
    end
    ENG->>ENG: GateOpened (gate marker drawn: clue tokens here discarded)
    ENG->>ENG: MonsterSpawned from cup — routed to Outskirts if over monster limit
    alt Outskirts over its cap
        ENG->>ENG: OutskirtsPurged + TerrorRose
    end
    ENG->>ENG: step: place clue token on the card's clue location
    Note right of ENG: two investigators stand there → decision required
    ENG-->>GS: state (awaiting = ClaimCluePrompt, seat set)
    deactivate ENG

    GS->>DB: append events (MythosCardDrawn … CluePlaced)
    GS->>DB: write snapshot if seq % N == 0
    GS-->>C1: redacted GameSnapshot + event deltas
    GS-->>CN: redacted GameSnapshot + event deltas

    C1->>GS: Command ClaimClue(seat)
    GS->>ENG: apply(state, ClaimClue)
    activate ENG
    ENG->>ENG: validate vs state.awaiting → ClueClaimed
    ENG->>ENG: run() → step: move monsters (card's black/white boxes + board graph)
    loop each listed monster
        ENG->>ENG: MonsterMoved (normal · fast ×2 · flying → Sky · unique · stationary skipped)
    end
    ENG->>ENG: step: activate card effect (Headline | Environment | Rumor)
    alt effect needs a choice
        ENG-->>GS: state (awaiting = effect-specific prompt)
    else no choice
        ENG->>ENG: PhaseAdvanced → turn++, First Player marker passes, phase = UPKEEP
        ENG-->>GS: state (awaiting = first Upkeep prompt)
    end
    deactivate ENG

    GS->>DB: append events
    GS-->>C1: redacted GameSnapshot + event deltas
    GS-->>CN: redacted GameSnapshot + event deltas
```

---

## 5. Frontend

- **Vue 3** (`<script setup>`, Composition API), **TypeScript**, **Vite**,
  **Pinia**, **Vue Router**.
- **Stores**: `session` (token, user), `lobby` (open games, current lobby),
  `game` (current `GameSnapshot`, event feed, derived helpers like
  `isMyPrompt`).
- **STOMP client** (`@stomp/stompjs`) wraps subscribe/reconnect; on reconnect it
  refetches a full snapshot via REST then resumes the topic.
- **Rendering**: the board is an SVG scene positioned from `board.json`
  coordinates — areas are hit-targets, with gate/monster/clue/marker glyphs
  layered on top. No board image needed initially; a schematic map is fine.
- **Interaction**: the UI is **prompt-driven** — it reads `snapshot.awaiting`,
  and if it targets the local seat it renders the matching dialog/affordance
  (movement highlights, `CombatDialog`, `CheckDialog` with a "spend clue?" step).
  When nothing is awaited from this client, it shows a read-only "waiting on
  {player} / phase resolving" state.
- **Types**: `contracts` emits `.d.ts` from the Kotlin DTOs (kotlinx-serialization
  schema → TS) so the wire format can't drift.

---

## 6. Testing strategy

| layer | tools | what |
|-------|-------|------|
| **engine** | JUnit 5 + Kotest assertions | Unit tests per rule (skill-check math, evade/horror/combat, slider/focus limits, monster movement per type, monster limit → Outskirts → terror, doom/awaken thresholds, close/seal, victory A/B/C). |
| **engine scenarios** | JUnit 5, fixed seed | Scripted full games: a list of `Command`s + seed, asserting the event stream and final `Outcome`. E.g. "2 investigators close 6 gates → win B", "doom fills → final battle → pooled successes → win C", "all devoured → loss". |
| **engine properties** | Kotest property | Dice distribution sanity; "no sequence of legal commands leaves `awaiting` and `phase` inconsistent"; event fold is total. |
| **app** | `@SpringBootTest`, Testcontainers PG | Persistence round-trip (event log → rehydrate → identical state), snapshot cache correctness, REST lobby flow, one STOMP integration test (join → command → broadcast), redaction (no hidden deck order on the wire). |
| **frontend** | Vitest + Vue Testing Library | Store reducers, `isMyPrompt` logic, dialog rendering per prompt type, STOMP client reconnect→refetch. |
| **e2e** | Playwright (1 happy path) | Two browser contexts: create + join a game, take a turn each, see synchronized state. |

CI: `./gradlew check` (engine + app) and `npm run test` + `npm run build`
(frontend) on every push.

---

## 7. Milestone-1 build order (feeds Phase 3)

1. **`engine` skeleton** — `GameState`, `Phase`, RNG, content loader, `board.json`
   for the full map, `Engine.step/apply/run` plumbing with an empty rule set.
2. **Skill-check core** + `CheckDialog` contract — the most reused mechanic.
3. **Setup + Upkeep + Movement** phases (Arkham + Other World movement, delayed,
   sliders/focus, clue pickup).
4. **Mythos phase** — gate open, doom advance, monster spawn, monster limit /
   Outskirts / terror, monster movement (all 5 types), surge.
5. **Encounters** — Arkham (location decks, subset) + Other World (gate deck,
   subset); draw-through, explore, return.
6. **Combat & evade** — horror → fight/flee → damage, monster trophies,
   keyword abilities (status fates already landed in step 5).
7. **Close / seal gates**, dimension-symbol cleanup, **victory A & B**.
8. **Awaken conditions** + **final battle** + **victory C / defeat**.
9. **`app`** — persistence, `GameSession`, REST lobby, STOMP, redaction.
10. **`frontend`** — session/lobby, board render, prompt-driven game view.
11. **Choose-monster prompt** — the player picks the order in which to meet the
    monsters in an area (`MeetMonstersFrame` now uses marker order).
12. **Yig + 2 investigators + playable card subset** as `content/base`, with
    possessions: weapons/spells in combat (hands, Spell check, exhaust),
    Physical/Magical Resistance/Immunity, Undead, and item discards on fates.
13. **e2e happy path**, CI.

Steps 1–8 are pure `engine` with tests and need no framework — that's where we
start writing code.

---

## 8. Deferred (post-milestone-1)

Interpreted effect DSL for cards; full deck transcription; remaining Ancient Ones
& their powers/battles; expansions; richer auth (OAuth/Spring Security);
spectator mode; reconnect-time animation of missed events; board artwork;
per-player undo/redo of *pending* (uncommitted) sub-choices.
