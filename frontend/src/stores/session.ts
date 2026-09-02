import { ref } from 'vue'
import { defineStore } from 'pinia'

/** Placeholder. Holds the player's token and identity. */
export const useSessionStore = defineStore('session', () => {
  const token = ref<string | null>(null)
  const displayName = ref<string | null>(null)
  return { token, displayName }
})
