package org.klavertje4.arkham.engine.rules

import org.klavertje4.arkham.engine.content.Content
import org.klavertje4.arkham.engine.event.Event

/**
 * What a rule needs besides the [org.klavertje4.arkham.engine.model.GameState]:
 * the game's static [content] (board graph, investigator sheets, …) and the
 * sink collecting the events emitted during one `Engine.run` / `Engine.apply`.
 */
class RuleContext(
    val content: Content,
    private val events: MutableList<Event>,
) {
    fun emit(event: Event) {
        events += event
    }
}
