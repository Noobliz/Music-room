# Security

What protects Music Room today, what it does not cover, and what could be added. Everything under "In place" was checked in the code or on the local API on 2027-01-01. "Possible" measures are not implemented.

The app talks only to the Fastify API. The API talks to Supabase (PostgreSQL, Auth, Storage). One exception: the app downloads audio, covers and avatars from Supabase Storage.

| Risk | Main protection | Main limit |
| --- | --- | --- |
| [Reading someone else's data](#data-isolation) | Access checked by the API on every request | The API bypasses the database policies |
| [Repeated attempts](#repeated-attempts) | Quotas per account or IP address | No lock on a targeted account |
| [Stolen session](#stolen-session) | One-hour token, tied to a session that can be ended | Nothing ties a session to a device |
| [Interception](#transport) | The release app refuses HTTP | TLS must be added in front of the API |
| [Fake position](#declared-gps-position) | Zone and time checked by the server | The position is declared by the phone |
| [Shared audio link](#signed-urls) | Link that expires within an hour | Works for anyone until then |
| [Personal data in logs](#log-privacy) | Only listed fields are written | Logs still contain the user ID |
| [Leaked secret](#secrets) | Secrets stay outside Git | No automatic scan |

## Data isolation

**In place**

- Every route requires a token, except login, sign-up, recovery, session refresh, `/health` and the API documentation (`/docs`). The user always comes from this token, never from the request body.
- A private space answers `404 SPACE_NOT_FOUND` to people who are not invited, as if it did not exist. This applies to its queue, playlist, history and WebSocket subscription.
- Votes, proposals and playlist edits check access again inside the transaction that writes, so an invitation removed at the same moment is respected. Realtime updates check access again before each one is sent.
- Email, real name and birth date are returned only to their owner; bio and music genres only to friends.
- Second barrier: row level security is enabled on every table and write privileges are removed, except for a user's own profile. It applies to anyone calling Supabase directly with a user token.

**Limits**

- The API connects as `postgres`, which bypasses row level security. A missing check in the API code would not be caught by the database.
- Calling Supabase directly, a member of an event can read who voted for what, while the API returns only counts. A user who knows two IDs can also ask whether a given user owns or belongs to a given space (`is_space_owner`, `is_space_member`).
- Avatars are in a public bucket. Their addresses are random but need no login, and the photo is stored as sent, including any location in its metadata.

**Possible**

- Connect the API with a dedicated role that row level security applies to.
- Restrict the two functions to the calling user, and the votes table to one's own votes.
- Remove the metadata of uploaded photos.

## Repeated attempts

**In place**

| Target | Quota per minute |
| --- | --- |
| Login with a password or Google | 20 per IP address and route |
| Sign-up, email links, password recovery | 10 per IP address and route |
| Session refresh | 30 per IP address |
| Proposals / votes / playback / playlist edits | 10 / 60 / 30 / 60 per user |
| Local actions | 60 per user |
| Everything else | 300 per user, or per IP address without a session |

- Beyond the quota: `429` with `Retry-After`. The WebSocket has its own limits, described in [realtime.md](realtime.md#limits).
- A wrong password and an unknown email give the same answer. Sign-up, resend and recovery do not tell whether an email has an account.
- Passwords are hashed by Supabase Auth. Email links work once and expire after one hour.

**Limits**

- No limit per targeted account: attempts spread over many IP addresses are not slowed down. Six-character passwords are accepted and not compared with known leaks.
- Counters are in memory. They restart with the API and are not shared between several instances.
- Behind a reverse proxy, every client would share the address of the proxy, because `trustProxy` is not set.
- Requests refused with `401` are not counted.
- Sign-up tells whether a username is taken. Usernames are public and searchable.
- Supabase Auth applies its own quotas, but sees only the address of the API. They must be raised on a hosted project, as `config.toml` does locally.

**Possible**

- Slow down by account after several failures, require longer passwords, and enable leaked-password protection in Supabase.
- Set `trustProxy` for the proxy used, store counters in Redis, and add a CAPTCHA on sign-up.

## Stolen session

**In place**

- The access token lasts one hour. Each request checks its signature and that its session still exists, so logging out blocks it immediately.
- A refresh token is replaced at each use. An old one is refused, after a 10-second tolerance for network retries.
- Resetting the password ends every session. Deleting the account does too.
- On Android, tokens are in encrypted storage whose key stays in the Android Keystore, and app backup is disabled.
- Tokens travel in a header, not a cookie, so another website cannot use them from a browser.

**Limits**

- A stolen token works from any device. Whoever holds the refresh token can renew the session with no time limit, until logout or password reset.
- If a thief refreshes first, the owner is logged out, but the session of the thief goes on. On the local version of Supabase, reusing an old token is refused without ending the session.
- After logout, Supabase called directly still accepts the access token until it expires, one hour at most, within the limits of row level security. An open WebSocket stops within 30 s.
- Email links open the app with the `musicroom://` scheme, which another installed app could also declare. It could then intercept a reset link.
- There is no list of open sessions, and no alert on a new login.

**Possible**

- Limit the total and idle duration of sessions in Supabase, and let users see and close their sessions.
- Replace `musicroom://` with verified App Links (`https://`).
- Ask for the password again before deleting the account or linking a login method.

## Transport

**In place**

- The release app blocks clear-text traffic, refuses an `http://` server address, and cannot be built without an `https://` one. The WebSocket then uses `wss://`.
- The API sends the usual security headers, including HSTS, and no CORS header: browsers do not let another website read its answers.

**Limits**

- The API itself serves HTTP. TLS must come from a proxy or host in front of it; nothing in this repository sets it up, and no HTTPS deployment has been tested.
- The debug app accepts HTTP. On a shared network, its passwords and tokens can be read: use test accounts only.
- The user can choose the server address. A malicious server would receive the password typed in the app.
- Audio links use the address in `SUPABASE_URL`. It must also be `https://`, or the release app cannot play them.

**Possible**

- Accept only HTTPS at the proxy, and do not expose the API port directly.
- Encrypt the connection to PostgreSQL if it is on another machine.
- Pin the certificate in the app, at the cost of an app update whenever the key changes.

## Declared GPS position

**In place**

- In an event limited to a place and time, the server computes the distance and uses its own clock in the time zone of the event. Changing the time of the phone has no effect.
- The check is done again for each vote, vote removal and proposal. The position is neither stored nor logged.

**Limits**

- The position is the one the client declares. A mock-location app or a direct API call can send any coordinates, and the zone is visible to anyone who can open the event. This check guides honest users; it does not prove presence.
- The owner is exempt from both checks.
- The Android app has no voting screen yet, so it does not send a position.

**Possible**

- Ask for a code displayed at the venue, and change it regularly. This is the most useful addition.
- Use Play Integrity and the Android mock-location flag to make cheating harder, and detect impossible moves between two votes.

## Signed URLs

**In place**

- Audio files are in a private bucket. `GET /tracks/:id/stream` requires a session and returns a link to a single file.
- The link lasts as long as the track plus 10 minutes, one hour at most. The API never logs it.

**Limits**

- Until it expires, the link works without login, for anyone who receives it, and even after its author logs out. It cannot be cancelled one by one.
- Any logged-in user can request every track of the catalog, and nothing prevents them from saving the file.

**Possible**

- Shorten the lifetime and ask for a new link during playback.
- Stream the audio through the API to check the session on each request, at the cost of its bandwidth.

## Log privacy

**In place**

- Only the fields listed in [logs.md](logs.md) are written. Bodies, headers, real URLs, IP addresses, emails, tokens and positions are not, and error messages are replaced with `[redacted]`.
- Files stay outside Git and are deleted after about 14 days.

**Limits**

- The user ID, device model and time of each action are personal data. They remain in the files for up to 14 days after an account is deleted.
- Files are not encrypted: anyone with access to the server can read them. Logs written to the terminal follow the retention of the host.
- Without the IP address, the source of an attack cannot be found in these logs.
- The device and version are declared by the app and can be false.

**Possible**

- Restrict access to the files and send them to a service with access control.
- Replace the user ID with a keyed hash, and have the proxy keep IP addresses for a short time.

## Secrets

| Value | Where it belongs | In Git |
| --- | --- | --- |
| Database password and `DATABASE_URL` | `.env`, or the variables of the host | Only the default of the local database |
| `SUPABASE_SECRET_KEY` | Read from local Supabase by `with-secret-key.sh` for the catalog import. The API does not need it | Never |
| `SUPABASE_PUBLISHABLE_KEY` | `.env` | The default local key, which is identical for every Supabase installation |
| Google client secret and refresh token (Bruno only) | `backend/bruno/.env` | Placeholders only |
| Google client ID | `.env`, copied to `backend/supabase/.env` | Placeholder only. It is public by design |
| Password of the seeded accounts | `seed.sql` and the Bruno environment | Yes, for local test accounts |

**In place**

- `.env`, `backend/supabase/.env`, `backend/bruno/.env` and the logs are ignored by Git.
- The release app contains the address of the API and the Google client ID, and no Supabase key.
- The whole Git history was searched on 2027-01-01 for Supabase, Google and GitHub keys, JWTs and private keys. Only the default local key was found.

**Limits**

- This search was done once, by pattern. Nothing stops a secret from being committed tomorrow, and the repository is public.
- The seeded accounts have a known password. Never load `seed.sql` into a hosted project.

**Possible**

- Enable secret scanning and push protection on GitHub, or run Gitleaks before each commit.

If a secret is committed, replace it at its provider first. Removing it from Git is not enough, because it may already have been copied.

## Before a production release

1. Serve the API and Supabase over HTTPS, and keep PostgreSQL private.
2. Replace every default password and key, and do not load `seed.sql`.
3. Set `trustProxy` to match the proxy, and check that two clients have separate quotas.
4. Adjust the Supabase Auth quotas and session duration.
5. Restrict access to the log files.

To report a vulnerability, contact the maintainers privately instead of opening a public issue.
