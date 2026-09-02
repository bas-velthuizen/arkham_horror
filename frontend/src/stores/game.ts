import { ref } from 'vue'
import { defineStore } from 'pinia'

/** Placeholder. Current redacted game snapshot + event feed; prompt-driven UI reads from here. */
export const useGameStore = defineStore('game', () => {
  const snapshot = ref<unknown | null>(null)
  const events = ref<unknown[]>([])
  return { snapshot, events }
})
