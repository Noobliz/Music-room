# Music Room

## Prerequisites

- [Docker](https://www.docker.com/) (for Supabase)
- [pnpm](https://pnpm.io/) (backend)
- [JDK 11+](https://adoptium.net/) (mobile — Android Studio installs one)

## Environment

Copy the local environment file and fill in the placeholder ports:

```bash
cp .env.example .env
```

The `.env.example` uses `YOUR_*` placeholders. Replace them with actual port numbers (suggested defaults below):

| Variable | Description | Default |
|---|---|---|
| `API_HOST` | Fastify listen address | `0.0.0.0` |
| `API_PORT` | Fastify listen port | `3000` |
| `SUPABASE_API_PORT` | Supabase REST / Auth API | `54321` |
| `SUPABASE_DB_PORT` | PostgreSQL main port | `54322` |
| `SUPABASE_DB_SHADOW_PORT` | Shadow database (migrations) | `54320` |
| `SUPABASE_DB_POOLER_PORT` | PgBouncer connection pooler | `54329` |
| `SUPABASE_STUDIO_PORT` | Supabase Studio UI | `54333` |
| `SUPABASE_INBUCKET_PORT` | Mailpit email testing (`make backend mail`) | `54324` |
| `SUPABASE_ANALYTICS_PORT` | Logflare analytics | `54327` |
| `POSTGRES_HOST` | PostgreSQL hostname | `127.0.0.1` |
| `POSTGRES_PORT` | PostgreSQL port (same as `SUPABASE_DB_PORT`) | `54322` |
| `POSTGRES_DB` | Database name | `postgres` |
| `POSTGRES_USER` | Database user | `postgres` |
| `POSTGRES_PASSWORD` | Database password | `postgres` |
| `DATABASE_URL` | Full connection string | `postgres://postgres:postgres@127.0.0.1:54322/postgres` |
| `SUPABASE_URL` | Supabase API base URL (uses `SUPABASE_API_PORT`) | `http://127.0.0.1:54321` |
| `SUPABASE_PUBLISHABLE_KEY` | Supabase publishable key (`PUBLISHABLE_KEY` in `pnpm db:status`) | `sb_publishable_ACJWlzQHlZjBrEguHvfOxg_3BJgxAaH` (local CLI default) |
| `API_RATE_LIMIT_PER_MINUTE` | General API quota per minute, per user when authenticated, otherwise per IP (optional) | `300` |
| `API_REALTIME_MAX_CONNECTIONS_PER_USER` | WebSocket connections open at the same time for one account (optional) | `10` |
| `API_REALTIME_MAX_SUBSCRIPTIONS_PER_CONNECTION` | Spaces one WebSocket can follow at the same time (optional) | `50` |
| `API_REALTIME_MESSAGES_PER_MINUTE` | WebSocket messages accepted per minute for one account, all its connections together (optional) | `120` |
| `APP_DEEP_LINK_URL` | Mobile app deep link base that `GET /auth/redirect` sends email links to (optional) | `musicroom://auth` |
| `SUPABASE_AUTH_EXTERNAL_GOOGLE_CLIENT_ID` | Google OAuth Web client ID whose ID tokens Supabase Auth accepts, copied to `backend/supabase/.env` by `make env sync` (optional) | `1234-abc.apps.googleusercontent.com` |

Adjust the ports if they conflict with other services on your machine. Make sure `POSTGRES_PORT` and `SUPABASE_DB_PORT` stay in sync, that `DATABASE_URL` reflects the chosen port, and that `SUPABASE_URL` uses `SUPABASE_API_PORT`.

If no `.env` file exists, `make` creates one automatically with the defaults above.

## Makefile

| Command | Description |
|---|---|
| `make install` | Install all dependencies (backend + mobile) |
| `make backend` | Install, start Supabase, then run the Fastify API |
| `make mobile` | Build the mobile app (debug APK) |
| `make clean` | Remove build artifacts (keeps dependencies) |
| `make fclean` | Remove everything: deps, builds, and Supabase Docker assets |
| `make re` | Full clean then reinstall and start the backend |

### Backend sub-commands

| Command | Description |
|---|---|
| `make backend start` | Start Supabase and the API without reinstalling |
| `make backend stop` | Stop the API process and Supabase |
| `make backend reset` | Reset Supabase database, then run the API |
| `make backend studio` | Open Supabase Studio in the browser |
| `make backend mail` | Open Mailpit (local confirmation and reset emails) in the browser |

### Mobile sub-commands

| Command | Description |
|---|---|
| `make mobile start` | Install and launch on a connected device/emulator |
| `make mobile stop` | Stop the app on the device |
| `make mobile reset` | Clean, rebuild, and launch on device |

### Misc

| Command | Description |
|---|---|
| `make env sync` | Sync `.env` into Supabase and Bruno configs |
| `make doc` | Open the API documentation (Swagger UI) in the browser. The API must be running |

### Equivalent manual commands

```bash
# Backend
cd backend
pnpm install
pnpm db:start
pnpm dev

# Mobile
cd mobile
./gradlew assembleDebug
```

### Check the API

```bash
curl http://localhost:3000/health
```

Expected response:

```json
{
  "status": "ok"
}
```

### Read the documentation

| Document | Content |
|---|---|
| `make doc`, or `/docs` on the API | REST contract: inputs, outputs, authentication, mobile headers, quotas and errors. JSON version on `/docs/json` |
| [docs/realtime.md](docs/realtime.md) | WebSocket messages, versions, limits and reconnection |
| [docs/logs.md](docs/logs.md) | Action logs and mobile headers |
| [docs/security.md](docs/security.md) | Protections in place, their limits and possible improvements |

### Read the action logs

The API writes one JSON line per user action to the terminal and to `backend/logs/`. Fields, privacy rules, retention and the `POST /logs/actions` contract are in [docs/logs.md](docs/logs.md).

### Run the Track Vote scenario in Bruno

With the local backend running, open `backend/bruno` as a collection and select the `local` environment. Enable **Developer Mode** for the collection so the scenario can open its WebSocket. Right-click **track-vote-scenario** and run the entire folder in order.

The runner signs in both seeded accounts, picks a catalog track, and creates its own event. It checks simultaneous votes over REST and WebSocket, duplicate proposals, repeat votes, vote removal, and voting permissions. The last request deletes the event.

With the Bruno CLI installed, the equivalent command from `backend/bruno` is:

```bash
bru run track-vote-scenario --env local --sandbox developer
```

### Run the vote zone scenario in Bruno

Right-click **vote-zone-scenario** and run the entire folder in order, with the `local` environment. It needs neither Developer Mode nor a WebSocket.

The runner creates an event whose votes are limited to a 200 m zone and to a time slot around the current time. It checks that a proposal is refused without a position or from too far away, and accepted on site. It also checks that the owner votes from anywhere, and that votes are refused once the owner moves the slot to the past or the future. The last request deletes the event.

```bash
bru run vote-zone-scenario --env local
```

### Run the Playlist Editor scenario in Bruno

Right-click **playlist-scenario** and run the entire folder in order, with the `local` environment and **Developer Mode** enabled for the WebSocket. It needs three catalog tracks.

The runner creates a public playlist and adds three tracks from both seeded accounts. Both users then move different tracks at the same time. The runner checks that both moves are applied and that the friend receives the final order on the WebSocket. It also checks that a move based on an outdated version is refused with the current playlist, that removing a track closes the gap, and that editing is refused once the playlist is restricted to invitees. The last request deletes the playlist.

```bash
bru run playlist-scenario --env local --sandbox developer
```

## CI

The GitHub Actions CI checks ESLint with zero warnings and Prettier on non-draft pull requests. It exits successfully right away when no `backend/` files changed. Declarative branch protection lives in `.github/settings.yml` and requires the `backend-quality` check before merge through the Probot Settings app.

Configurable ports are declared in `.env` at the repository root. The `pnpm db:start` command copies them into the Supabase and Bruno configuration files because those tools read their own files.
