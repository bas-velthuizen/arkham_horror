package org.klavertje4.arkham.engine.model

/**
 * The Mythos deck and the Mythos cards in play.
 *
 * @property drawPile    face-down cards, top first; order hidden from clients
 * @property discard     discarded cards, reshuffled when the draw pile runs out
 * @property environment the Environment in play, if any
 * @property rumor       the Rumor in play, if any
 */
data class MythosState(
    val drawPile: List<MythosCardId> = emptyList(),
    val discard: List<MythosCardId> = emptyList(),
    val environment: MythosCardId? = null,
    val rumor: MythosCardId? = null,
)
