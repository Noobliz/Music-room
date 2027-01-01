# Realtime protocol

The API pushes the changes of events and playlists (spaces) over one WebSocket per client. The client only **receives** through it: every write still goes through the REST routes described in Swagger (`/docs`).

## Connection

```
GET /realtime
Authorization: Bearer <accessToken>
Upgrade: websocket
```

- The access token is the one returned by `/auth/login` or `/auth/refresh`, checked like on every HTTP route (signature, expiry, active session).
- Without a valid token the upgrade is refused with HTTP `401` and the usual error body (`TOKEN_MISSING`, `TOKEN_INVALID` or `TOKEN_EXPIRED`).
- Messages are JSON text frames.
- Connections, subscriptions and messages are limited, see [Limits](#limits).

## Client → server

```json
{ "type": "subscribe", "spaceId": "<uuid>" }
{ "type": "unsubscribe", "spaceId": "<uuid>" }
```

- `subscribe` applies the same rule as `GET /spaces/:id`: a public space, or a private one I own or am invited to. Otherwise the server answers with an `error` message with code `SPACE_NOT_FOUND`.
- Subscribing twice to the same space is harmless and counts once. `unsubscribe` gets no answer.
- One connection can subscribe to several spaces.
- The messages of one connection are handled one by one, in the order they were sent.

## Server → client

Every message has the same four fields:

| Field     | Type              | Meaning                               |
| --------- | ----------------- | ------------------------------------- |
| `type`    | string            | Event type, see below                 |
| `spaceId` | uuid or `null`    | Space concerned                       |
| `version` | integer or `null` | Version of the space after the change |
| `data`    | object or `null`  | Payload of the event                  |

| `type`                 | `data`                                                                     | When                                                                                                                                   |
| ---------------------- | -------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `subscribed`           | `null`                                                                     | Answer to `subscribe`. `version` is the current version of the space                                                                   |
| `space.updated`        | the space, same shape as `GET /spaces/:id` (with my `myRole` and `canAct`) | The owner changed the space, or my role in it changed (invited, invitation removed)                                                    |
| `queue.updated`        | `{ "nowPlaying": {...} or null, "items": [...] }`, same content as `GET /spaces/:id/queue` | A track was proposed, votes changed, or the owner started the next track, including after a participant deleted their account |
| `playlist.updated`     | `{ "items": [...] }` with the same ordered items as `GET /spaces/:id/playlist` | A track was added, moved or removed, including after a contributor deleted their account |
| `space.deleted`        | `null`                                                                     | The owner deleted the space or their account. The subscription ends                                                                                     |
| `space.access_revoked` | `null`                                                                     | I can no longer open the space (made private, invitation removed, friendship removed). The subscription ends                           |
| `error`                | `{ "code": "...", "message": "..." }`                                      | The last client message was rejected: `VALIDATION_ERROR` (malformed message), `SPACE_NOT_FOUND`, `TOO_MANY_SUBSCRIPTIONS`, `INTERNAL_ERROR`. `version` is `null` |

`queue.updated` replaces the event queue and the track playing now. `nowPlaying` is `null` before the event starts and once the queue runs out. Otherwise it contains `id` (the proposal), `track`, `proposedBy` and `startedAt`. The playing track is no longer in `items`, and votes on it are refused. Items are ordered by descending vote count, then by proposal date and ID ascending. Each subscriber receives their own `hasVoted` for each item. Each successful change increments the space version in the same transaction as the write. Retrying an existing vote, removing an absent vote, or proposing a track already queued produces no update.

The queue and its version come from the same committed snapshot. When several users vote at once, more than one notification can contain the same latest version.

`playlist.updated` replaces the tracks of the playlist and is the same for every subscriber. A move to the same place or the removal of an absent track produces no update.

## Versions

Each space has a `version` (also returned by the REST routes of the space) that increases with every change to its shared state. For an event of a space whose local copy has version `known`:

- `version < known`: stale event, ignore it.
- `version == known` or `version == known + 1`: apply it. `space.updated` carries the whole space and replaces the local copy.
- `version > known + 1`: events were missed. Reload the space with REST, including `GET /spaces/:id/queue` for an open event queue and `GET /spaces/:id/playlist` for an open playlist. The first returns `{ version, nowPlaying, items }`, the second `{ version, items }`.

## Limits

| Limit | Default | When it is exceeded | What the client does |
| --- | --- | --- | --- |
| Open connections per account | 10 | The upgrade is refused with HTTP `429`, code `TOO_MANY_CONNECTIONS` and `Retry-After` | Close another connection, or retry after the delay |
| Subscriptions per connection | 50 | `error` message with code `TOO_MANY_SUBSCRIPTIONS`. The connection and its other subscriptions stay | Send `unsubscribe` for another space, then `subscribe` again |
| Messages per minute per account, all connections together | 120 | The connection that sent the extra message is closed with code **`4429`**, reason `RATE_LIMITED` | Wait up to 60 s, then reconnect and reload |
| Size of a client message | 4 KiB | The connection is closed with code `1009` | Fix the message before reconnecting |
| Data waiting for a slow client | 1 MiB | The connection is cut without a close frame (`1006` on the client side) | Reconnect and reload, as after a network loss |

- The first three are set with `API_REALTIME_MAX_CONNECTIONS_PER_USER`, `API_REALTIME_MAX_SUBSCRIPTIONS_PER_CONNECTION` and `API_REALTIME_MESSAGES_PER_MINUTE`.
- Closing a connection frees its place and its subscriptions. A connection lost without closing (network change) is freed by the ping within 60 s.
- Reconnecting does not reset the message quota.
- Opening a connection also counts as one request of the general API quota, which answers `429 RATE_LIMITED`.
- Cutting a slow client does not affect the other subscribers.

## Keep-alive and reconnection

- The server sends a WebSocket ping every 30 s. Clients answer with a pong automatically (OkHttp does). A connection that missed one pong is closed.
- At the same time the server checks the session. When the access token has expired or the user logged out, it closes the socket with code **`4401`** and reason `TOKEN_EXPIRED` or `TOKEN_INVALID`. Refresh the token with `/auth/refresh` and reconnect. If the refresh is refused, log in again. Until this check, at most 30 s later, a closed session can still receive updates.
- After any disconnection (network loss, `4401`, `4429`, server restart):
  1. reconnect with a valid token;
  2. reload each open space with `GET /spaces/:id`, each open event queue with `GET /spaces/:id/queue` and each open playlist with `GET /spaces/:id/playlist`;
  3. send `subscribe` again for each of them;
  4. if the `version` of `subscribed` is greater than the one loaded, reload once more.
- Wait longer after each failed attempt (the Android app waits 1 s, then doubles up to 30 s). When the upgrade is refused with `429`, follow `Retry-After`.

| Close code | Meaning | Before reconnecting |
| --- | --- | --- |
| `4401` | Access token expired or session ended | Refresh the token, or log in again |
| `4429` | Message quota exceeded | Wait up to 60 s |
| `1009` | Message larger than 4 KiB | Fix the message |
| `1006` | Connection lost: network, server stopped, slow client or missed ping | Nothing, apply the delay above |

The server registers the subscription while holding the event version stable. A concurrent vote is reflected in the acknowledgement version or delivered to the registered subscriber. Space IDs in server messages use lowercase UUIDs.

## Examples

Recorded on the local API. IDs are shortened and `…` replaces the other fields.

A playlist, seen by a user who is not invited:

```text
→ {"type":"subscribe","spaceId":"b56d60db-…"}
← {"type":"subscribed","spaceId":"b56d60db-…","version":1,"data":null}
   (someone adds a track)
← {"type":"playlist.updated","spaceId":"b56d60db-…","version":2,"data":{"items":[{"id":"26c2f4bc-…","track":{"id":"ab9ed0ea-…","title":"Close Your Eyes And Fly - Variation #10","durationMs":153051,…},"addedBy":"d0000000-…","addedAt":"2027-01-01T20:31:33.080Z"}]}}
   (the owner renames the playlist)
← {"type":"space.updated","spaceId":"b56d60db-…","version":3,"data":{"id":"b56d60db-…","kind":"playlist","name":"Road trip 2027","myRole":"none","canAct":true,"version":3,…}}
   (the owner makes the playlist private)
← {"type":"space.access_revoked","spaceId":"b56d60db-…","version":4,"data":null}
```

An event whose owner starts the first track:

```text
   (someone proposes a track)
← {"type":"queue.updated","spaceId":"f03b0b95-…","version":2,"data":{"nowPlaying":null,"items":[{"id":"c2aff40f-…","proposedBy":"d0000000-…","voteCount":0,"track":{"id":"e6abda87-…",…},"createdAt":"2027-01-01T20:31:32.233Z","hasVoted":false}]}}
   (the owner calls POST /spaces/:id/playback/next)
← {"type":"queue.updated","spaceId":"f03b0b95-…","version":3,"data":{"nowPlaying":{"id":"c2aff40f-…","track":{"id":"e6abda87-…",…},"proposedBy":"d0000000-…","startedAt":"2027-01-01T20:31:32.656Z"},"items":[]}}
   (the owner deletes the event)
← {"type":"space.deleted","spaceId":"f03b0b95-…","version":4,"data":null}
```

A malformed message:

```text
→ {"type":"vote"}
← {"type":"error","spaceId":null,"version":null,"data":{"code":"VALIDATION_ERROR","message":"Expected {\"type\":\"subscribe\"|\"unsubscribe\",\"spaceId\":\"<uuid>\"}"}}
```
