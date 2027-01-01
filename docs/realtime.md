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
| `queue.updated`        | `{ "items": [...] }` with the same ordered items as `GET /spaces/:id/queue` | The ranked queue changed, including after a participant deleted their account |
| `space.deleted`        | `null`                                                                     | The owner deleted the space. The subscription ends                                                                                     |
| `space.access_revoked` | `null`                                                                     | I can no longer open the space (made private, invitation removed, friendship removed). The subscription ends                           |
| `error`                | `{ "code": "...", "message": "..." }`                                      | The last client message was rejected: `VALIDATION_ERROR` (malformed message), `SPACE_NOT_FOUND`, `TOO_MANY_SUBSCRIPTIONS`, `INTERNAL_ERROR`. `version` is `null` |

`queue.updated` replaces the event queue. Items are ordered by descending vote count, then by proposal date and ID ascending. Each subscriber receives their own `hasVoted` for each item. Each successful change increments the space version in the same transaction as the write. Retrying an existing vote, removing an absent vote, or proposing a track already queued produces no update.

The queue and its version come from the same committed snapshot. When several users vote at once, more than one notification can contain the same latest version.

## Versions

Each space has a `version` (also returned by the REST routes of the space) that increases with every change to its shared state. For an event of a space whose local copy has version `known`:

- `version < known`: stale event, ignore it.
- `version == known` or `version == known + 1`: apply it. `space.updated` carries the whole space and replaces the local copy.
- `version > known + 1`: events were missed. Reload the space with REST, including `GET /spaces/:id/queue` for an open event queue. The queue response contains `{ version, items }`.

## Limits

| Limit | Default | When it is exceeded | What the client does |
| --- | --- | --- | --- |
| Open connections per account | 10 | The upgrade is refused with HTTP `429`, code `TOO_MANY_CONNECTIONS` and `Retry-After` | Close another connection, or retry after the delay |
| Subscriptions per connection | 50 | `error` message with code `TOO_MANY_SUBSCRIPTIONS`. The connection and its other subscriptions stay | Send `unsubscribe` for another space, then `subscribe` again |
| Messages per minute per account, all connections together | 120 | The connection that sent the extra message is closed with code **`4429`**, reason `RATE_LIMITED` | Wait up to 60 s, then reconnect |
| Size of a client message | 4 KiB | The connection is closed with code `1009` | Fix the message before reconnecting |
| Data waiting for a slow client | 1 MiB | The connection is cut without a close frame (`1006` on the client side) | Reconnect and reload, as after a network loss |

- The first three are set with `API_REALTIME_MAX_CONNECTIONS_PER_USER`, `API_REALTIME_MAX_SUBSCRIPTIONS_PER_CONNECTION` and `API_REALTIME_MESSAGES_PER_MINUTE`.
- Closing a connection frees its place and its subscriptions. A connection lost without closing (network change) is freed by the ping within 60 s.
- Reconnecting does not reset the message quota.
- Opening a connection also counts as one request of the general API quota, which answers `429 RATE_LIMITED`.
- Cutting a slow client does not affect the other subscribers.

## Keep-alive and reconnection

- The server sends a WebSocket ping every 30 s. Clients answer with a pong automatically (OkHttp does). A connection that missed one pong is closed.
- At the same time the server checks the session. When the access token has expired or the user logged out, it closes the socket with code **`4401`** and reason `TOKEN_EXPIRED` or `TOKEN_INVALID`. Refresh the token with `/auth/refresh` and reconnect.
- After any disconnection (network loss, `4401`, `4429`, server restart):
  1. reconnect with a valid token;
  2. reload each open space with `GET /spaces/:id` and each open event queue with `GET /spaces/:id/queue`;
  3. send `subscribe` again for each of them;
  4. if the `version` of `subscribed` is greater than the one loaded, reload once more.

The server registers the subscription while holding the event version stable. A concurrent vote is reflected in the acknowledgement version or delivered to the registered subscriber. Space IDs in server messages use lowercase UUIDs.

## Example

```text
→ {"type":"subscribe","spaceId":"6d1f…"}
← {"type":"subscribed","spaceId":"6d1f…","version":3,"data":null}
   (the owner renames the playlist with PATCH /spaces/6d1f…)
← {"type":"space.updated","spaceId":"6d1f…","version":4,"data":{"id":"6d1f…","name":"Road trip","myRole":"invited","canAct":true,"version":4,…}}
   (the owner removes my invitation from a private playlist)
← {"type":"space.access_revoked","spaceId":"6d1f…","version":4,"data":null}
```
