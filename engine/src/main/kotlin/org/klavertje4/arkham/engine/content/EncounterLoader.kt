package org.klavertje4.arkham.engine.content

import org.klavertje4.arkham.engine.content.dto.AmountsJson
import org.klavertje4.arkham.engine.content.dto.EffectJson
import org.klavertje4.arkham.engine.content.dto.EffectOptionJson
import org.klavertje4.arkham.engine.content.dto.EncounterJson
import org.klavertje4.arkham.engine.content.dto.GateCardJson
import org.klavertje4.arkham.engine.content.dto.LocationAbilityJson
import org.klavertje4.arkham.engine.content.dto.LocationCardJson
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.CheckKind
import org.klavertje4.arkham.engine.model.GateCardId
import org.klavertje4.arkham.engine.model.LocationCardId
import org.klavertje4.arkham.engine.model.OtherWorldId

/**
 * Maps encounter content — location decks, the gate deck and location
 * abilities — onto the [Effect] vocabulary for [ContentLoader], adding every
 * problem to [errors]. A result built while errors were reported may be
 * incomplete; the loader then rejects the whole set.
 */
internal class EncounterLoader(
    private val board: Board,
    private val errors: MutableList<String>,
) {

    /** Where an effect resolves, which decides the effects it may use. */
    private enum class Site { ARKHAM, OTHER_WORLD }

    fun locationCard(neighborhood: Neighborhood, src: LocationCardJson): LocationCard {
        val where = "location card '${src.id}'"
        val expected = neighborhood.locations.map { it.value }.toSet()
        if (src.encounters.keys != expected) {
            errors += "$where must have an encounter for each of ${expected.sorted()}, has ${src.encounters.keys.sorted()}"
        }
        return LocationCard(
            id = LocationCardId(src.id),
            neighborhood = neighborhood.id,
            encounters = src.encounters.entries.associate { (location, encounter) ->
                AreaId(location) to encounter(encounter, Site.ARKHAM, "$where at '$location'")
            },
        )
    }

    fun gateCard(src: GateCardJson): GateCard? {
        val where = "gate card '${src.id}'"
        val color = enumOrNull<EncounterSymbol>(src.color) ?: run {
            errors += "$where color has invalid value '${src.color}'"
            null
        }
        val worlds = board.otherWorlds.map { it.id.value }.toSet()
        for (world in src.encounters.keys - worlds) errors += "$where has an encounter for unknown Other World '$world'"
        return GateCard(
            id = GateCardId(src.id),
            color = color ?: return null,
            encounters = src.encounters.entries.associate { (world, encounter) ->
                OtherWorldId(world) to encounter(encounter, Site.OTHER_WORLD, "$where in '$world'")
            },
            other = encounter(src.other, Site.OTHER_WORLD, "$where 'other'"),
        )
    }

    fun locationAbility(src: LocationAbilityJson): LocationAbility {
        val where = "location ability '${src.name}'"
        if (board.areaOrNull(AreaId(src.location))?.kind != AreaKind.LOCATION) {
            errors += "$where location '${src.location}' is not a location"
        }
        if (src.options.isEmpty()) errors += "$where has no options"
        return LocationAbility(
            location = AreaId(src.location),
            name = src.name,
            text = src.text,
            options = src.options.mapIndexed { i, option -> option(option, Site.ARKHAM, "$where option ${i + 1}") },
        )
    }

    private fun encounter(src: EncounterJson, site: Site, where: String): Encounter =
        Encounter(src.text, effects(src.effects, site, where))

    private fun effects(src: List<EffectJson>, site: Site, where: String): List<Effect> =
        src.mapNotNull { effect(it, site, where) }

    private fun effect(src: EffectJson, site: Site, where: String): Effect? {
        fun only(required: Site, name: String, effect: Effect): Effect? {
            if (site == required) return effect
            errors += "$where uses '$name', which only works ${if (required == Site.ARKHAM) "in Arkham" else "in an Other World"}"
            return null
        }
        return when (src) {
            is EffectJson.Check -> {
                val kind = enumOrNull<CheckKind>(src.skill)
                if (kind == null) errors += "$where check skill has invalid value '${src.skill}'"
                if (src.difficulty < 1) errors += "$where check needs a difficulty of at least 1"
                Effect.Check(
                    kind = kind ?: return null,
                    modifier = src.modifier,
                    difficulty = src.difficulty,
                    pass = effects(src.pass, site, "$where (pass)"),
                    fail = effects(src.fail, site, "$where (fail)"),
                )
            }
            is EffectJson.Choose -> {
                if (src.options.size < 2) errors += "$where choose needs at least two options"
                Effect.Choose(src.options.mapIndexed { i, option -> option(option, site, "$where option ${i + 1}") })
            }
            is EffectJson.Gain -> amounts(AmountsJson(src.money, src.clues, src.sanity, src.stamina), "$where gain")
                ?.let(Effect::Gain)
            is EffectJson.Lose -> amounts(AmountsJson(src.money, src.clues, src.sanity, src.stamina), "$where lose")
                ?.let(Effect::Lose)
            is EffectJson.Restore -> {
                if (!src.sanity && !src.stamina) errors += "$where restore restores nothing"
                Effect.Restore(src.sanity, src.stamina)
            }
            EffectJson.Delayed -> Effect.Delayed
            EffectJson.LostInTimeAndSpace -> Effect.LostInTimeAndSpace
            EffectJson.Blessed -> Effect.Blessed
            EffectJson.Cursed -> Effect.Cursed
            EffectJson.ReturnToArkham -> only(Site.OTHER_WORLD, "returnToArkham", Effect.ReturnToArkham)
            EffectJson.GateAppears -> only(Site.ARKHAM, "gateAppears", Effect.GateAppears)
            EffectJson.MoveToStreet -> only(Site.ARKHAM, "moveToStreet", Effect.MoveToStreet)
        }
    }

    private fun option(src: EffectOptionJson, site: Site, where: String): EffectOption {
        if (src.cost.sanity != 0 || src.cost.stamina != 0) errors += "$where can only cost money and clues"
        val cost = if (src.cost == AmountsJson()) Amounts.NONE else amounts(src.cost, "$where cost") ?: Amounts.NONE
        return EffectOption(src.label, cost, effects(src.effects, site, where))
    }

    /** Non-negative amounts, at least one of them positive. */
    private fun amounts(src: AmountsJson, where: String): Amounts? {
        val values = listOf(src.money, src.clues, src.sanity, src.stamina)
        if (values.any { it < 0 } || values.all { it == 0 }) {
            errors += "$where needs non-negative amounts, at least one positive"
            return null
        }
        return Amounts(src.money, src.clues, src.sanity, src.stamina)
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? =
        enumValues<E>().firstOrNull { it.name == name }
}
