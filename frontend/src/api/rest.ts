/** Placeholder. REST client for lobby, auth, and snapshot fetch (reconnect). */

export const API_BASE = '/api'

export async function ping(): Promise<Response> {
  return fetch(`${API_BASE}/health`)
}
