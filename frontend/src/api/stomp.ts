import { Client } from '@stomp/stompjs'

/** Placeholder. Wraps STOMP subscribe/reconnect for /topic/game/{id}. */
export function createStompClient(token: string): Client {
  return new Client({
    brokerURL: `ws://${window.location.host}/ws`,
    connectHeaders: { token },
    reconnectDelay: 2000,
  })
}
