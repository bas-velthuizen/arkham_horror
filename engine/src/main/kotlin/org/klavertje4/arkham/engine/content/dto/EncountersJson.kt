package org.klavertje4.arkham.engine.content.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** JSON shape of `content/<set>/locations/<deck>.json`: one neighborhood's location deck. */
@Serializable
data class LocationDeckJson(
    val cards: List<LocationCardJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class LocationCardJson(
    val id: String,
    /** One entry per location of the neighborhood, keyed by location id. */
    val encounters: Map<String, EncounterJson>,
)

/** JSON shape of `content/<set>/gate-encounters.json`: the gate deck. */
@Serializable
data class GateEncountersJson(
    val cards: List<GateCardJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class GateCardJson(
    val id: String,
    /** An `EncounterSymbol` name. */
    val color: String,
    /** Entries for named Other Worlds, keyed by Other World id. */
    val encounters: Map<String, EncounterJson> = emptyMap(),
    /** The "Other" entry, read in any other matching world. */
    val other: EncounterJson,
)

/** JSON shape of `content/<set>/location-abilities.json`. */
@Serializable
data class LocationAbilitiesJson(
    val abilities: List<LocationAbilityJson>,
    val review: List<String> = emptyList(),
)

@Serializable
data class LocationAbilityJson(
    val location: String,
    val name: String,
    val text: String,
    val options: List<EffectOptionJson>,
)

@Serializable
data class EncounterJson(
    val text: String,
    val effects: List<EffectJson> = emptyList(),
)

@Serializable
data class EffectOptionJson(
    val label: String,
    /** Only money and clues can be a cost. */
    val cost: AmountsJson = AmountsJson(),
    val effects: List<EffectJson> = emptyList(),
)

@Serializable
data class AmountsJson(
    val money: Int = 0,
    val clues: Int = 0,
    val sanity: Int = 0,
    val stamina: Int = 0,
)

/** An encounter effect, tagged by `"type"`; see `content.Effect`. */
@Serializable
sealed interface EffectJson {

    @Serializable
    @SerialName("check")
    data class Check(
        /** A `CheckKind` name. */
        val skill: String,
        val modifier: Int = 0,
        val difficulty: Int = 1,
        val pass: List<EffectJson> = emptyList(),
        val fail: List<EffectJson> = emptyList(),
    ) : EffectJson

    @Serializable
    @SerialName("choose")
    data class Choose(val options: List<EffectOptionJson>) : EffectJson

    @Serializable
    @SerialName("gain")
    data class Gain(
        val money: Int = 0,
        val clues: Int = 0,
        val sanity: Int = 0,
        val stamina: Int = 0,
    ) : EffectJson

    @Serializable
    @SerialName("lose")
    data class Lose(
        val money: Int = 0,
        val clues: Int = 0,
        val sanity: Int = 0,
        val stamina: Int = 0,
    ) : EffectJson

    @Serializable
    @SerialName("restore")
    data class Restore(val sanity: Boolean = false, val stamina: Boolean = false) : EffectJson

    @Serializable
    @SerialName("delayed")
    data object Delayed : EffectJson

    @Serializable
    @SerialName("lostInTimeAndSpace")
    data object LostInTimeAndSpace : EffectJson

    @Serializable
    @SerialName("returnToArkham")
    data object ReturnToArkham : EffectJson

    @Serializable
    @SerialName("gateAppears")
    data object GateAppears : EffectJson

    @Serializable
    @SerialName("moveToStreet")
    data object MoveToStreet : EffectJson

    @Serializable
    @SerialName("blessed")
    data object Blessed : EffectJson

    @Serializable
    @SerialName("cursed")
    data object Cursed : EffectJson
}
