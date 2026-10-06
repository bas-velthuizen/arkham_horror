package org.klavertje4.arkham.engine

import org.klavertje4.arkham.engine.content.ContentRegistry
import org.klavertje4.arkham.engine.event.Event
import org.klavertje4.arkham.engine.model.AbilityId
import org.klavertje4.arkham.engine.model.AreaId
import org.klavertje4.arkham.engine.model.Blessing
import org.klavertje4.arkham.engine.model.BoardState
import org.klavertje4.arkham.engine.model.GameId
import org.klavertje4.arkham.engine.model.GameState
import org.klavertje4.arkham.engine.model.InvestigatorId
import org.klavertje4.arkham.engine.model.InvestigatorState
import org.klavertje4.arkham.engine.model.Phase
import org.klavertje4.arkham.engine.model.RngState
import org.klavertje4.arkham.engine.model.SkillSheet
import org.klavertje4.arkham.engine.model.SliderPositions
import org.klavertje4.arkham.engine.model.SliderTrack
import org.klavertje4.arkham.engine.command.Command

/** Test fixtures: the base-content engine, and states built without setup. */
object TestGames {

    val content = ContentRegistry.load()

    val engine = Engine(content)

    val KATE = InvestigatorId("kate-winthrop")
    val JOE = InvestigatorId("joe-diamond")

    /** A slider track whose every position gives [upper] / [lower]. */
    fun flatTrack(upper: Int, lower: Int = upper) = SliderTrack(List(SliderTrack.POSITIONS) { upper to lower })

    /** An investigator whose six skills are all [skill], wherever the sliders sit. */
    fun investigator(
        skill: Int = 3,
        clues: Int = 0,
        blessing: Blessing = Blessing.NONE,
        position: AreaId = AreaId("train-station"),
        focus: Int = 2,
        ability: AbilityId? = null,
    ) = InvestigatorState(
        id = InvestigatorId("test-investigator"),
        sheet = SkillSheet(flatTrack(skill), flatTrack(skill), flatTrack(skill)),
        sliders = SliderPositions(0, 0, 0),
        focus = focus,
        maxSanity = 5,
        maxStamina = 5,
        clues = clues,
        blessing = blessing,
        position = position,
        ability = ability,
    )

    /** A game state with an empty resolution stack, as if [phase] had just finished. */
    fun state(
        seed: Long = 1L,
        investigators: List<InvestigatorState> = List(3) { investigator() },
        phase: Phase = Phase.UPKEEP,
        board: BoardState = BoardState(),
    ) = GameState(
        id = GameId("test"),
        seed = seed,
        rng = RngState.seeded(seed),
        content = content.version,
        phase = phase,
        turn = 1,
        firstPlayerSeat = 0,
        activeSeat = 0,
        investigators = investigators,
        board = board,
        stack = emptyList(),
        awaiting = null,
        outcome = null,
    )

    /** Applies [cmd], failing the test if it is rejected. */
    fun GameState.play(cmd: Command): Pair<GameState, List<Event>> = engine.apply(this, cmd).getOrThrow()
}
