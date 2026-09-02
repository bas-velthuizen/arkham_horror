import { ref } from 'vue'
import { defineStore } from 'pinia'

/** Placeholder. Open games list and the current lobby the player has joined. */
export const useLobbyStore = defineStore('lobby', () => {
  const openGames = ref<unknown[]>([])
  const currentLobby = ref<unknown | null>(null)
  return { openGames, currentLobby }
})
