# `content/base/` — base-set game content

Static content for the Arkham Horror 2nd Edition core set (no expansions),
loaded by `ContentLoader` into the immutable `Content` registry.

## Files

| File | Status |
|------|--------|
| `board.json` | **Needs board verification** — see below. Structure, location names, neighborhoods and Other Worlds are transcribed from the AH2e wiki and should be right. |

Investigators, monsters, gate markers, the Ancient One (Yig), and the card decks
are added here in later milestone-1 build-order steps.

## `board.json` — what still needs checking against the physical board

The board graph was assembled from the wiki plus reconstruction, because the
street layout and monster-movement arrows are only on the printed board. Before
build-order step 3 (movement) and step 4 (Mythos / monster movement), verify:

1. **Unstable locations.** The file marks 10 locations `UNSTABLE`; the base game
   has **11** red-diamond locations. Check every location against the
   green (stable) / red (unstable) diamond and fix the set — including finding
   the missing 11th.

2. **Street connections.** `streetConnections` is a best-effort reconstruction of
   which neighborhood street areas are joined by yellow movement lines. Verify
   each pair; add or remove as needed.

3. **Monster-movement arrows.** Every `arrowToStreet` (on locations) and
   `arrowsFromA` / `arrowsFromB` (on street connections) is currently empty.
   Each location and street area on the board has a black and/or white arrow
   leading out; transcribe them. A single arrow drawn half-black/half-white
   counts as *both* — list `["BLACK", "WHITE"]`.

The `review` array inside `board.json` carries the same list.
