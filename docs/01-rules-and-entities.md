# Arkham Horror (2nd Edition) — Rules & Entities
(Rules books can be foud at https://www.fantasyflightgames.com/more/product-document-archive/)

Phase 1 of the design. This document captures the **base-game rules** of Arkham
Horror 2nd Edition (2005/2006 core set, no expansions) and distills them into the
**domain entities** we will model. Source: the official FFG core rulebook.

The goal for the first milestone (agreed): **the core game loop with one
scenario** — a single Ancient One, a handful of investigators, all five turn
phases, gates/monsters/combat, and the win/lose conditions. Enough to play a
full game start to finish.

---

## 1. Game overview

1–8 players cooperate as *investigators* in 1926 Arkham, Massachusetts. Alien
*gates* to Other Worlds are opening across the city. Each open gate advances the
*doom track* of a sleeping *Ancient One*. The investigators must close/seal gates
before the doom track fills. If it fills, the Ancient One awakens and the players
must defeat it in a *final battle* or lose.

A game is a sequence of **turns**. Each turn has **five phases**, and in every
phase each player acts in clockwise order starting from the holder of the
**First Player marker** (which passes one seat left at end of turn).

### The core loop

```
        ┌─────────────────────────────────────────────────────────┐
        │  TURN                                                    │
        │                                                         │
        │  I.  Upkeep            refresh cards, upkeep actions,    │
        │                        adjust skill sliders (focus)     │
        │  II. Movement          Arkham move (Speed pts) OR        │
        │                        Other World move (1 area)        │
        │  III.Arkham Encounters  investigators on a location:     │
        │                        drawn through a gate, OR draw a   │
        │                        location-deck encounter          │
        │  IV. Other World Enc.   investigators in an Other World: │
        │                        draw gate-deck encounter         │
        │  V.  Mythos            first player draws 1 Mythos card: │
        │                        open gate + spawn monster +      │
        │                        advance doom, place clue,        │
        │                        move monsters, card effect       │
        │                                                         │
        │  end: pass First Player marker left                      │
        └─────────────────────────────────────────────────────────┘
```

---

## 2. Victory & loss conditions

### Investigators win (any one of):

| # | Condition |
|---|-----------|
| **A. Close the gates** | An investigator closes the **last open gate** (0 open gates remain on the board) **and** the players collectively hold **gate trophies ≥ number of players** (spent trophies don't count; the one just earned does). |
| **B. Seal the gates** | At any moment there are **≥ 6 elder-sign tokens** on the board (6 sealed gates). |
| **C. Banish the Ancient One** | The Ancient One awoke, but the investigators won the final battle. |

### Investigators lose:

- The Ancient One awakens **and** defeats all investigators in the final battle.
- (Some Ancient One powers cause an instant loss on awakening — out of scope for
  the first scenario; see §8.)

### The Ancient One awakens when any of:

1. **Doom track full** — a doom token is placed on the last space.
2. **Too many gates open at once** — threshold by player count:
   1–2 players → 8, 3–4 → 7, 5–6 → 6, 7–8 → 5.
3. **No gate markers left** when a new gate must open (16 gate markers total;
   spending gate trophies returns markers to the pile).
4. **Monster cup empty** when a monster must be drawn (60 monster markers total).
5. **Terror level 10 and monsters in play ≥ 2× normal monster limit.**

> On awakening, if the doom track isn't already full, fill it — its length is the
> Ancient One's "hit points" for the final battle.

---

## 3. Turn phases in detail

### Phase I — Upkeep
Each player, in order:
1. **Refresh exhausted cards** (flip face-up spells/abilities used last turn).
2. **Perform upkeep actions** listed on their cards (retainer pay + keep-roll,
   bank-loan interest, bless/curse dismissal roll, etc.). No upkeep roll on the
   first turn a card is held.
3. **Adjust skills** — move skill sliders a total of up to **Focus** stops across
   the three sliders. (During setup only, sliders may be placed freely.)

### Phase II — Movement
One of two actions depending on where the investigator is:

**Arkham movement** — investigator has **movement points = current Speed**. 1 MP
moves between connected areas (location↔street, street↔street). Rules:
- Ending or starting movement in an area with monsters ⇒ must **fight or evade
  each** monster to leave (and each monster on entry if ending there).
- Entering combat for any reason ends movement immediately.
- May pick up **clue tokens** only by *ending* movement on them.
- **Delayed** investigator: doesn't move; stand the marker up (delay ends), moves
  normally next turn.
- **Lost in Time and Space**: lose next turn in that area; then at the start of a
  later Upkeep may place the investigator on any Arkham area.

**Other World movement** — no movement points:
- In **area 1** of the Other World ⇒ move to **area 2**.
- In **area 2** ⇒ **return to Arkham**: place the marker on any location with an
  open gate to that Other World, and put an **explored marker** under it. If no
  such gate exists ⇒ **Lost in Time and Space**.

### Phase III — Arkham Encounters
Each investigator **on a location** (not a street, not an Other World):
- **Location has an open gate** and the investigator has **no explored marker** ⇒
  drawn through the gate to Other World area 1. **Not** delayed (delay only
  happens when a gate *opens onto* the investigator, or an encounter's
  "a gate appears" pulls them through).
- **Location has an open gate** and the investigator **has an explored marker** ⇒
  may attempt to **close** (or **seal**) the gate (see §6).
- **No gate** ⇒ shuffle the neighborhood's location deck, draw one card, resolve
  the entry for that specific location. May instead use the location's **special
  ability** (only if no open gate there).

### Phase IV — Other World Encounters
Each investigator in an Other World area draws **gate-deck** cards one at a time,
discarding non-matching colors to the bottom, until one matches an **encounter
symbol** of their current Other World. Resolve the specific entry for that world,
or the **"Other"** entry if none. Card is discarded to the bottom afterward.

### Phase V — Mythos
First player draws **one Mythos card** and resolves, in order:

1. **Open gate & spawn monster** — look at the card's target location:
   - *Has elder sign* ⇒ nothing happens.
   - *Has an open gate* ⇒ **monster surge**: spawn `max(open gates, players)`
     monsters, distributed as evenly as possible across all open gates.
   - *Neither* ⇒
     a. **Doom track advances** by one token (per open gate; may awaken the AO).
     b. **A gate opens**: draw a gate marker, place face-up, discard any clue
        tokens there. Investigators on the location are drawn through & delayed.
     c. **A monster appears** from the cup on that location (2 monsters if
        ≥ 5 players). Over the monster limit ⇒ goes to the **Outskirts**.
2. **Place clue token** — on the card's clue location, unless it has an open
   gate. An investigator there may immediately take it.
3. **Move monsters** — the card has a black and a white movement box, each
   listing dimension symbols. Monsters whose symbol is listed follow the black
   or white directional arrow out of their area. Movement specialties:
   - *Normal* (black border): 1 move.
   - *Stationary* (yellow): never moves.
   - *Fast* (red): moves twice; stops on reaching an investigator.
   - *Flying* (blue): moves toward nearest investigator in a street, else to the
     **Sky** (a holding street connected to all streets).
   - *Unique* (green): follows text on the combat side.
   - A monster already sharing an area with an investigator does **not** move.
4. **Activate card ability** by subtype:
   - *Headline* — resolve immediately, then discard.
   - *Environment* — stays in play; only one at a time (replaces prior).
   - *Rumor* — stays until its pass/fail condition; only one at a time.
   - Cards may also place **activity** / **closed** markers.

End of turn: pass the First Player marker left.

---

## 4. Core entities (domain model)

### Investigator
| Field | Notes |
|-------|-------|
| `name`, `occupation` | identity |
| `maxSanity`, `maxStamina` | caps; current values tracked separately, never exceed cap |
| `sanity`, `stamina` | current; 0 ⇒ insane / unconscious; both 0 or a cap reduced to 0 ⇒ **devoured** |
| `focus` | slider stops adjustable per Upkeep |
| skill sliders | three **pairs**, each a 4-stop track: **Speed/Sneak**, **Fight/Will**, **Lore/Luck** — raising one lowers its partner |
| derived skills | Speed, Sneak, Fight, Will, Lore, Luck (dice pools) |
| `home` | starting location |
| `money`, `clues` | resources |
| possessions | fixed + random starting cards |
| `uniqueAbility` | text/coded special |
| position | area on the board (Arkham location/street, Other World area, Sky, Outskirts N/A, Lost in Time & Space) |
| status | `delayed`, `blessed`/`cursed`, `arrested`, `lostInTimeAndSpace`, has `exploredMarker` |
| trophies | gate trophies, monster trophies (kept as cards; have toughness value for spending) |

### Skill check (central mechanic)
- Roll `N` d6 where `N` = (skill value + modifier), **clamped at 0** (0 dice ⇒
  auto-fail, but clue tokens may still be spent).
- A die is a **success** on 5–6 (**4–6 if Blessed**, **only 6 if Cursed**).
- Pass if successes ≥ **difficulty** (default 1).
- **Clue token**: spend one at a time after the roll (pass or fail) to roll one
  extra die; a success adds to the total. (The engine offers this only while the
  check is still failing, unless extra successes count; see
  `02-architecture.md` §3.6.)
- **Special checks** reuse a base skill: **Evade** (Sneak), **Horror** (Will),
  **Combat** (Fight), **Spell** (Lore). Bonuses to the base skill apply; bonuses
  to only the special check don't apply to the base skill.

### Board / geography
- **Arkham**: 9 **neighborhoods** — Northside, Downtown, Easttown, Rivertown,
  Merchant District, Miskatonic University, French Hill, Uptown, Southside. Each
  has 1 **street area** + 2–3 **locations**, and a 7-card **location deck** (one
  entry per location per card).
- Areas connect via named edges (the yellow lines); each edge carries a
  black and/or white **movement arrow** for monster movement.
- **Unstable locations** (red diamond, 11 of them): gates & monsters can appear;
  seeded with 1 clue token at setup. **Stable** (green): they can't.
- **Other Worlds**: circular spaces, each **2 areas** (area 1 → area 2 → back),
  each tagged with 1–2 **encounter symbols** (colors) used to match gate cards.
- **City Limits**: **Outskirts**, **The Sky**, **Lost in Time and Space**.
- **Closed** locations: neither investigators nor monsters may enter.

### Gate
| Field | Notes |
|-------|-------|
| `otherWorld` | which Other World it leads to (dimension) |
| `closeModifier` | printed number, applied to the Lore/Fight check to close |
| `location` | where it sits |
| `sealed` | elder-sign sealed ⇒ permanent, blocks future gates/monsters here |
| dimension symbol | shared with monsters; closing removes same-symbol monsters |

16 gate markers total. One doom token per gate opened.

### Monster
Two sides — **movement** and **combat**:

| Field | Side | Notes |
|-------|------|-------|
| `name` | both | |
| `awareness` | movement | modifier to the investigator's Evade check |
| `movementType` | movement | normal / fast / stationary / flying / unique (border color) |
| `dimensionSymbol` | movement | home dimension; matched by Mythos movement boxes & gate closing |
| `abilities` | combat | Ambush, Endless, Physical/Magical Resistance/Immunity, Nightmarish X, Overwhelming X, Undead, etc. |
| `horrorRating` | combat | modifier to the Horror (Will) check |
| `horrorDamage` | combat | Sanity lost on failed Horror check |
| `toughness` | combat | successes needed to defeat (Combat check difficulty); partial success does nothing if > 1 |
| `combatDamage` | combat | Stamina lost on failed Combat check |
| `combatRating` | combat | modifier to the Combat (Fight) check |

60 monster markers, drawn blind from the **monster cup**. Location holders:
board area, Outskirts, Sky, cup, or an investigator's trophy pile.

### Combat (with a monster)
1. **Horror check** — Will vs `horrorRating`, difficulty 1. Fail ⇒ lose
   `horrorDamage` Sanity. One Horror check per combat; skipped entirely if the
   investigator evaded successfully.
2. **Fight or Flee** (repeats until resolved):
   - *Flee* = an Evade check; success ends combat, fail ⇒ take `combatDamage`.
   - *Fight* = Combat check (Fight + weapon/spell bonuses) vs `combatRating`,
     difficulty = `toughness`. Success ⇒ monster defeated, taken as trophy.
     Fail ⇒ take `combatDamage` Stamina.
3. **Monster damage** applied on each failure; unconscious/insane ⇒ combat ends.

**Evade** (movement / fleeing): Sneak check modified by `awareness`, difficulty 1.
Fail ⇒ monster deals `combatDamage` and combat begins; movement ends on any
failed evade. May evade and remain in the area without fighting.

**Weapons/spells**: hand icons, max 2 hands combined. Weapons give **Physical
Combat** bonus (auto), spells give **Magical Combat** bonus (must pass a Spell
check to gain it). Resistance halves (round up), Immunity zeroes the bonus.

### Doom track
On the Ancient One sheet, length varies by Ancient One (~12–14). Gains a token
per gate opened (and some card/terror effects). Full ⇒ awaken. Elder-sign sealing
**removes** a token (lowers doom); clue-token sealing does not.

### Terror track (0–10, monotonic up)
- Every +1: return a random **Ally** to the box (until none left).
- **3** → General Store closes. **6** → Curiositie Shoppe closes.
  **9** → Ye Olde Magick Shoppe closes. **10** → monster limit removed; further
  increases add doom tokens instead.
- Raised by Outskirts overflow and some Mythos cards.

### Monster limit & Outskirts
- **Monster limit = players + 3** (counts board + Sky; not encounter monsters,
  not Outskirts). Excess spawns → Outskirts.
- **Outskirts max = 8 − players.** Exceed it ⇒ all Outskirts monsters back to
  cup, **terror +1**.

### Ancient One
| Field | Notes |
|-------|-------|
| `name` | |
| `doomTrackLength` | HP for final battle |
| `combatRating` | modifier to investigators' attacks in the final battle |
| `defenses` | e.g. Magical Immunity, "discard clues each round" |
| `worshippers` | grants abilities to some monster types all game |
| `power` | passive rule change while sleeping |
| `attack` | per-round attack in the final battle |
| `startOfBattle` | one-time on awakening |

### Final battle (rounds)
1. **Refresh** — as an Upkeep: refresh cards, adjust sliders, pass First Player
   marker, trade items freely. No money/retainers/loans from here on.
2. **Investigators attack** — each makes a Combat check vs the AO's
   `combatRating`. Successes are **pooled across all players**. Remove
   1 doom token per full set of **number of players** successes (including
   eliminated players); the remainder carries over. (The rulebook says "reset
   their cumulative successes to zero"; we count success by success, so none
   are lost.)
3. **Ancient One attacks** — its `attack` hits every investigator; reduced to 0
   Sanity or Stamina ⇒ **devoured & eliminated** (no replacement).
4. Repeat. All doom removed ⇒ **win**. All investigators devoured ⇒ **lose**.

### Cards & decks
- **Mythos deck** (67): Headline / Environment / Rumor; carries gate location,
  clue location, two monster-movement boxes, effect text.
- **Location decks** (9 × 7): one entry per location per card.
- **Gate deck** (49): color-keyed; per-Other-World entries + an "Other" entry.
- **Investigator card decks**: Common Item (44), Unique Item (39, incl. Elder
  Signs), Spell (40), Skill (20), Ally (11).
- **Special cards** (35): Retainer, Silver Twilight Membership, Bank Loan,
  Blessing/Curse, Deputy.

### Status effects & fates
- **Insane** (0 Sanity in Arkham): discard half items + half clues (round down)
  + all retainers; move to **Arkham Asylum**; restored to 1 Sanity; no more
  encounters this turn.
- **Unconscious** (0 Stamina in Arkham): as above but **St. Mary's Hospital**,
  restored to 1 Stamina.
- **0 Sanity/Stamina in an Other World** ⇒ discard half items/clues, restore
  both to min 1, move to **Lost in Time and Space**, delayed.
- **Devoured** (both 0 at once, or a max reduced to 0): discard everything except
  unspent trophies, draw a **new investigator** (set up fresh). During the final
  battle instead ⇒ eliminated.
- **Delayed**: skip next movement; monsters in your area must still be evaded or
  fought.
- **Arrested**: to the **jail cell**, lose half money, skip the entire next turn.

---

## 5. Skill-check resolution (reference pseudocode)

```
fun check(pool: Int, modifier: Int, difficulty: Int = 1,
          blessed: Boolean, cursed: Boolean, clues: Int): CheckResult {
    val dice = max(0, pool + modifier)
    val successThreshold = if (blessed) 4 else if (cursed) 6 else 5
    var successes = roll(dice).count { it >= successThreshold }
    // caller decides, per clue, whether to keep spending:
    while (playerSpendsClue() && clues-- > 0)
        if (rollOne() >= successThreshold) successes++
    return CheckResult(passed = successes >= difficulty, successes)
}
```

---

## 6. Closing & sealing gates

**Precondition**: investigator is *on* the gate's location, has explored the
Other World and returned (**explored marker** present), during Phase III.

- **Close**: choose a **Lore** or **Fight** check, modifier = gate's
  `closeModifier`, difficulty 1. Success ⇒ gate closes, taken as a **gate
  trophy**; all board/Sky/Outskirts monsters sharing the gate's **dimension
  symbol** return to the cup. Fail ⇒ gate stays; may retry next turn while
  remaining on the location.
- **Seal with 5 clue tokens**: after a successful close, spend 5 clues ⇒ place an
  elder-sign token (from the unused pile) on the location. Permanent: no gates or
  monsters there again. Does **not** lower the doom track.
- **Seal with an Elder Sign (Unique Item)**: no check needed; pay 1 Sanity + 1
  Stamina; take the gate trophy; move a doom token from the doom track to its
  elder-sign side on the location (**lowers doom by 1**); the Elder Sign card
  leaves the game.

---

## 7. Suggested first-scenario scope

**In:**
- Full 9-neighborhood Arkham board + the 8 Other Worlds + City Limits.
- All 5 turn phases, First Player rotation.
- Skill sliders + focus, all six skills, skill/evade/horror/combat/spell checks,
  clue-token rerolls, blessed/cursed.
- Gates: open, draw-through, explore, return, close, seal (both methods).
- Monsters: spawn, monster limit + Outskirts, all 5 movement types, combat,
  trophies, dimension-symbol cleanup.
- Doom track, terror track, monster surge.
- Victory A/B/C and all awaken conditions; a minimal final battle.
- One Ancient One (proposal: **Azathoth** is simplest mechanically for a *sleeps*
  game but its power = instant loss on awakening, so pick one with a normal
  final battle — proposal: **Yig** (short game) or a neutral custom one).
- ~4 pre-selected investigators (proposal: Gloria Goldberg, Joe Diamond,
  "Ashcan" Pete, Kate Winthrop — a spread of skill profiles).
- Enough card content to be playable: the full Mythos deck, the 9 location decks,
  the gate deck, and the item/spell/skill/ally decks — this is mostly **data
  entry**, so we will model the card *schema* now and stub a small playable
  subset, then bulk-load the rest.

**Deferred:**
- Multiple Ancient Ones and their unique powers/battles.
- Expansions (Dunwich, Kingsport, herald/guardian decks, etc.).
- Full special-card economy (Silver Twilight, Deputy, bank loans) beyond a stub.
- Blessing/Curse deck depth, allies depth.
- AI / solo automation beyond the standard 1-player rules.

---

## 8. Open questions for confirmation

1. **Which Ancient One** for scenario 1 — Yig (fast game, straightforward),
   or a neutral/custom one, or accept Azathoth's instant-loss power?
2. **Which investigators** and how many (4 proposed)?
3. **Card content**: model the schema + hand-author a **small playable subset**
   now, and treat full deck transcription as a separate data task? (recommended)
4. **Final battle**: implement the real pooled-successes battle now, or a
   simplified placeholder for milestone 1?
5. **House rules / variants**: any (e.g., no monster surge, reduced doom track)
   to make automated tests shorter?
