package org.klavertje4.arkham.engine.model

/** Why the Ancient One awoke (`docs/01-rules-and-entities.md` §2). */
enum class AwakenReason {
    /** A doom token was placed on the last space of the doom track. */
    DOOM_TRACK_FULL,

    /** Too many gates were open at once for the number of players. */
    TOO_MANY_GATES,

    /** A gate had to open but no gate markers were left. */
    NO_GATE_MARKERS,

    /** A monster had to be drawn but the cup was empty. */
    MONSTER_CUP_EMPTY,

    /** At terror 10, twice the normal monster limit were in Arkham. */
    TOO_MANY_MONSTERS,
}
