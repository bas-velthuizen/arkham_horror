# `content/base/` — base-set game content

Static content for the Arkham Horror 2nd Edition core set (no expansions),
loaded by `ContentLoader` into the immutable `Content` registry.

## Files

| File | Status |
|------|--------|
| `board.json` | **Verified** against the physical board (2026-10-02) — see below. |
| `investigators.json` | Kate Winthrop and Joe Diamond, transcribed from photos of their sheets ([Kate](../../../../../../docs/kate-winthrop-front.jpg), [Joe](../../../../../../docs/joe-diamond-front.jpg)) and **reviewed** (2026-10-05). |
| `monsters.json` | All 60 base-set markers (29 kinds, 5 of them mask monsters). **Verified** against the physical markers (2026-10-08). |
| `gate-markers.json` | The 16 gate markers. **Verified** against the physical markers (2026-10-08). |
| `ancient-ones.json` | Yig. **Reviewed** (2026-10-08). |
| `mythos.json` | A 10-card subset. **Verified** against the physical cards (2026-10-08). Rumors name the street of their activity (`activityAt`). |
| `locations/*.json` | One deck per neighborhood, two cards each. **Unverified placeholders** (step 5): modelled on base-set cards, not transcriptions. |
| `gate-encounters.json` | Four gate cards, one per colour. **Unverified placeholders** (step 5). |
| `location-abilities.json` | St. Mary's Hospital and Arkham Asylum healing. **Unverified**: texts from memory. |

The investigator card decks (items, spells, skills, allies) are added here in
later milestone-1 build-order steps.

## Unverified content

The step-5 encounter files were written without the physical cards to hand.
The location and gate cards are placeholders: replace each with a real card
whose effects fit the step-5 effect vocabulary (`docs/02-architecture.md`,
"Encounters (step 5)") — no items, spells, allies, skills or monsters yet.
Check the location abilities against the board. Then mark them reviewed here
and in each file's `review` array.

## `board.json` — verification

Structure, location names, neighborhoods and Other Worlds were first transcribed
from the AH2e wiki. On 2026-10-02 the whole file was checked against a
[photo of the physical board](../../../../../../docs/board-photo-20261002.jpg),
and everything matches: the stability diamonds (11
unstable), the street connections, the black/white monster-movement arrows, and
the Other World encounter colours.

Notes for anyone editing the arrows:

- Every location's arrow to its street is drawn half-black/half-white, which
  counts as *both* colours, so it is listed as `["BLACK", "WHITE"]`.
- Each street area has exactly one black and one white exit arrow.
- Three street connections have no arrows: Downtown–Merchant District,
  Merchant District–Rivertown, and Miskatonic U.–French Hill.

The `review` array inside `board.json` carries the same notes.
