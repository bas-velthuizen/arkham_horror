# `content/base/` — base-set game content

Static content for the Arkham Horror 2nd Edition core set (no expansions),
loaded by `ContentLoader` into the immutable `Content` registry.

## Files

| File | Status |
|------|--------|
| `board.json` | **Verified** against the physical board (2026-10-02) — see below. |
| `investigators.json` | Kate Winthrop and Joe Diamond, transcribed from photos of their sheets ([Kate](../../../../../../docs/kate-winthrop-front.jpg), [Joe](../../../../../../docs/joe-diamond-front.jpg)) and **reviewed** (2026-10-05). |
| `monsters.json` | All 60 base-set markers (29 kinds, 5 of them mask monsters). **Unverified**: transcribed from memory (2026-10-06). |
| `gate-markers.json` | The 16 gate markers. **Unverified**: transcribed from memory; the close modifiers and dimension symbols especially need checking. |
| `ancient-ones.json` | Yig. **Unverified**: transcribed from memory; only the doom track (10) is used so far. |
| `mythos.json` | A 10-card subset. **Unverified**: names and types are from memory; gate and clue locations, movement boxes and missing card texts are placeholders. |

The location, gate-encounter and investigator card decks are added here in
later milestone-1 build-order steps.

## Unverified content

The step-4 files above were written without the physical components to hand.
Check them against the monster markers, gate markers, Yig's sheet and the
Mythos cards, then mark them reviewed here and in each file's `review` array,
as was done for `board.json` and `investigators.json`.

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
