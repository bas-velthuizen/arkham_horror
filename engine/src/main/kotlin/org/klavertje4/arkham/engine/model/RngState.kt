package org.klavertje4.arkham.engine.model

/**
 * The game's random number generator, as an **immutable value**.
 *
 * Arkham Horror games must be fully reproducible from their `seed` plus the
 * command list (see `docs/02-architecture.md` §3.4) — every die roll, shuffle
 * and cup draw pulls from the [RngState] carried inside [GameState] and stores
 * the advanced state straight back. Nothing in the engine may call
 * `kotlin.random.Random` or `java.util.Random`.
 *
 * The algorithm is **SplitMix64** — the same fast, well-distributed mixing
 * function `java.util.SplittableRandom` uses internally. It is a single 64-bit
 * word of state advanced by a fixed odd increment (the golden-ratio constant),
 * which makes an immutable representation trivial: [nextLong] returns the output
 * together with the successor state.
 *
 * Every accessor returns `value to advancedState`; callers thread the state:
 * ```
 * val (roll, rng2) = state.rng.rollDie()
 * return state.copy(rng = rng2, ...)
 * ```
 */
@JvmInline
value class RngState(val state: Long) {

    /** Draws a uniformly distributed 64-bit value and the successor state. */
    fun nextLong(): Pair<Long, RngState> {
        val next = state + GOLDEN_GAMMA
        var z = next
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
        z = z xor (z ushr 31)
        return z to RngState(next)
    }

    /**
     * Draws a uniformly distributed `Int` in `[0, boundExclusive)` using
     * rejection sampling (no modulo bias).
     */
    fun nextInt(boundExclusive: Int): Pair<Int, RngState> {
        require(boundExclusive > 0) { "bound must be positive, was $boundExclusive" }
        var rng = this
        while (true) {
            val (raw, next) = rng.nextLong()
            val bits = raw ushr 1 // 63 non-negative bits
            val value = bits % boundExclusive
            // reject the short tail that would bias the distribution
            if (bits - value + (boundExclusive - 1) >= 0) {
                return value.toInt() to next
            }
            rng = next
        }
    }

    /** Draws a uniformly distributed `Int` in `[minInclusive, maxInclusive]`. */
    fun nextIntInRange(minInclusive: Int, maxInclusive: Int): Pair<Int, RngState> {
        require(maxInclusive >= minInclusive) {
            "empty range $minInclusive..$maxInclusive"
        }
        val (offset, next) = nextInt(maxInclusive - minInclusive + 1)
        return (minInclusive + offset) to next
    }

    /**
     * Splits off an independent stream. Returns `(branch, continuation)` — use
     * `branch` for a self-contained sub-computation (e.g. seeding a per-Other-
     * World deck) and keep threading `continuation` on the main line.
     */
    fun split(): Pair<RngState, RngState> {
        val (branchSeed, next) = nextLong()
        val (mixedGamma, next2) = next.nextLong()
        // mix the branch seed once more so sibling branches diverge immediately
        return RngState(branchSeed xor mixedGamma) to next2
    }

    companion object {
        /** Odd increment: 2^64 / golden ratio (0x9E3779B97F4A7C15), as in `SplittableRandom`. */
        private val GOLDEN_GAMMA: Long = 0x9E3779B97F4A7C15uL.toLong()

        /** Builds an [RngState] from a game seed. */
        fun seeded(seed: Long): RngState {
            // Run the seed through one mix so nearby seeds start far apart.
            val (mixed, _) = RngState(seed).nextLong()
            return RngState(mixed)
        }
    }
}

/** Rolls a single six-sided die (1..6). */
fun RngState.rollDie(): Pair<Int, RngState> = nextIntInRange(1, 6)

/** Rolls [n] six-sided dice; `n == 0` yields an empty list and an unchanged state. */
fun RngState.rollDice(n: Int): Pair<List<Int>, RngState> {
    require(n >= 0) { "cannot roll $n dice" }
    val dice = ArrayList<Int>(n)
    var rng = this
    repeat(n) {
        val (die, next) = rng.rollDie()
        dice += die
        rng = next
    }
    return dice to rng
}

/** Returns a new list with [items] in a uniformly random order (Fisher–Yates). */
fun <T> RngState.shuffled(items: List<T>): Pair<List<T>, RngState> {
    val out = items.toMutableList()
    var rng = this
    for (i in out.indices.reversed()) {
        val (j, next) = rng.nextInt(i + 1)
        rng = next
        val tmp = out[i]
        out[i] = out[j]
        out[j] = tmp
    }
    return out.toList() to rng
}

/** Picks one element of [items] uniformly at random. */
fun <T> RngState.choice(items: List<T>): Pair<T, RngState> {
    require(items.isNotEmpty()) { "cannot choose from an empty list" }
    val (i, next) = nextInt(items.size)
    return items[i] to next
}
