# Action logs

The API writes one JSON line per user action, whether it arrives by REST, by WebSocket or through `POST /logs/actions`.

```json
{"level":30,"time":"2027-01-01T19:48:44.984Z","reqId":"39c9fe2f-…","action":"playback.pause","result":"success","statusCode":204,"durationMs":8,"userId":"d0000000-…","platform":"android","device":"Google Pixel 8","appVersion":"1.0","msg":"user action"}
```

| Field | Meaning |
| --- | --- |
| `time` | Server time, ISO 8601 UTC |
| `reqId` | UUID of the request. Every message of a WebSocket has the `reqId` of its connection |
| `action` | `POST /spaces/:id/proposals` (route, without its values), `realtime.connect`, `realtime.subscribe`, `realtime.unsubscribe`, `realtime.invalid_message`, `realtime.disconnect`, or a local action |
| `result` | `success`, `refused` (4xx), `error` (5xx), or `aborted` when the client left before the answer (the action may still have been applied) |
| `statusCode` | HTTP status, REST only |
| `errorCode` | API error code, WebSocket messages only. A refused connection appears as `GET /realtime` with its `statusCode` |
| `durationMs` | Processing time. For `realtime.disconnect`, how long the connection lasted. `null` when aborted |
| `userId` | User of the session, `null` if there is none yet (login, sign-up, refused token) |
| `platform`, `device`, `appVersion` | From the client headers, `null` if missing or invalid |
| `spaceId`, `trackId`, `screen` | Space of a subscription, track or screen of a local action |

## Client headers

The app sends these headers with every request, including the WebSocket upgrade.

| Header | Format |
| --- | --- |
| `X-Client-Platform` | `android` or `ios` |
| `X-Client-Device` | 1 to 100 printable ASCII characters, such as `Google Pixel 8` |
| `X-App-Version` | Such as `1.0` or `1.2.3-beta`, 32 characters at most |

A missing or invalid header never blocks an action: the field is logged as `null`. Only `POST /logs/actions` requires all three.

## `POST /logs/actions`

For gestures that call no other route. Do not send actions that already call the API: their own route logs them.

```
POST /logs/actions
Authorization: Bearer <accessToken>
X-Client-Platform: android
X-Client-Device: Google Pixel 8
X-App-Version: 1.0

{ "type": "playback.pause", "trackId": "<uuid>" }
```

- `type`: `navigation.open`, `playback.pause`, `playback.resume`, `playback.seek` or `playback.stop`. To add one, extend `LOCAL_ACTION_TYPES` in `backend/src/schemas/log.schema.ts`.
- `trackId` and `screen` (1 to 40 letters, without arguments) are optional. Any other field is refused: the user comes from the session and the time from the server.
- One action per request, 1 KiB at most, 60 requests per minute per user. This quota is separate from the general one.
- Answers: `204`, `400 VALIDATION_ERROR`, `401`, `413 PAYLOAD_TOO_LARGE`, `429 RATE_LIMITED` with `Retry-After`.

### What the Android app sends

| Gesture | `type` | Extra field |
| --- | --- | --- |
| A screen is opened, or shown again with Back | `navigation.open` | `screen`, such as `SpaceDetail` |
| Pause, resume | `playback.pause`, `playback.resume` | `trackId` |
| Move inside the track, once the finger is lifted | `playback.seek` | `trackId` |
| Close the player | `playback.stop` | `trackId` |

Starting a track, retrying, searching, voting or logging out are not sent: their REST route already logs them. Screens shown before login are not logged, because the route needs a session.

Sending never blocks the app. Actions wait in a memory queue of 50 and leave one at a time; a failed one is dropped, not retried.

## What is never logged

Only the fields above are written. Bodies, headers, query strings, real URLs and IP addresses are not, so passwords, tokens, emails, signed URLs and GPS positions stay out.

Unexpected errors get a second line with the same `reqId`. It keeps the error type, code and stack frames, but replaces the message with `[redacted]`, because a message can quote user input or a URL. When adding a log, pass errors as `err` with a fixed message, and never log a body or a URL.

## Rotation and retention

Logs go to the terminal and to `backend/logs/api.<date>.<n>.log`, which Git ignores.

- A new file starts every day, and earlier if the current one reaches 100 MB.
- About 14 files are kept, so 14 days in normal use and 1.4 GB at most.
- Files older than 14 days are also deleted when the API starts.
