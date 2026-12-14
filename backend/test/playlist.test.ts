import { randomUUID } from 'node:crypto';
import { asc, eq, inArray } from 'drizzle-orm';
import { authUsers } from 'drizzle-orm/supabase';
import { type FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';

import { closeDatabaseConnection, db } from '../src/db/client.js';
import { playlistTracks, tracks } from '../src/db/schema.js';
import { createSupabaseAdminClient } from '../src/lib/supabase.js';
import { type ServerMessage } from '../src/schemas/realtime.schema.js';
import { buildServer } from '../src/server.js';

describe('Playlist Editor REST API', () => {
  let server: FastifyInstance;
  const trackIds = Array.from({ length: 4 }, () => randomUUID());
  const userIds: string[] = [];

  const createUser = async () => {
    const email = `playlist_${randomUUID()}@music-room.test`;
    const password = randomUUID();
    const { data, error } = await createSupabaseAdminClient().auth.admin.createUser({
      email,
      password,
      email_confirm: true,
    });
    if (error) throw error;
    userIds.push(data.user.id);
    const login = await server.inject({
      method: 'POST',
      url: '/auth/login',
      payload: { email, password },
    });
    return { authorization: `Bearer ${login.json().session.accessToken}` };
  };
  type Headers = Awaited<ReturnType<typeof createUser>>;

  const createPlaylist = async (headers: Headers, payload: object = {}) => {
    const res = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers,
      payload: { kind: 'playlist', name: 'Road trip', ...payload },
    });
    expect(res.statusCode).toBe(201);
    return res.json().id as string;
  };

  beforeAll(async () => {
    server = await buildServer();
    server.log.level = 'silent';
    await db.insert(tracks).values(
      trackIds.map((id) => ({
        id,
        title: 'Playlist fixture',
        artist: 'Artist',
        durationMs: 1000,
        audioPath: id,
        contentHash: id,
      })),
    );
  });
  afterAll(async () => {
    for (const id of userIds) await db.delete(authUsers).where(eq(authUsers.id, id));
    await db.delete(tracks).where(inArray(tracks.id, trackIds));
    await server.close();
    await closeDatabaseConnection();
  });

  it('applies concurrent moves of different tracks and keeps every track exactly once', async () => {
    const owner = await createUser();
    const guest = await createUser();
    const spaceId = await createPlaylist(owner);
    const url = `/spaces/${spaceId}/playlist`;
    const socket = await server.injectWS('/realtime', { headers: guest });
    const updates: ServerMessage[] = [];
    socket.on('message', (raw) => updates.push(JSON.parse(raw.toString())));
    socket.send(JSON.stringify({ type: 'subscribe', spaceId }));
    await expect.poll(() => updates.length).toBe(1);

    let version = 1;
    for (const trackId of trackIds) {
      const res = await server.inject({
        method: 'POST',
        url: url + '/tracks',
        headers: guest,
        payload: { trackId, version },
      });
      expect(res.statusCode).toBe(201);
      version = res.json().version;
    }
    const [a, b, c, d] = (await server.inject({ url, headers: owner }))
      .json()
      .items.map((item: { id: string }) => item.id) as string[];
    const move = (headers: Headers, id: string, afterId: string | null, known = version) =>
      server.inject({
        method: 'POST',
        url: `${url}/tracks/${id}/move`,
        headers,
        payload: { afterId, version: known },
      });

    const different = await Promise.all([move(owner, a!, d!), move(guest, c!, null)]);
    expect(different.map((r) => r.statusCode)).toEqual([200, 200]);
    const same = await Promise.all([move(owner, b!, null), move(guest, b!, a!)]);
    expect(same.map((r) => r.statusCode).sort()).toEqual([200, 409]);
    const conflict = same.find((r) => r.statusCode === 409)!.json();
    expect(conflict.error.code).toBe('PLAYLIST_CONFLICT');
    expect(conflict.playlist.items).toHaveLength(4);

    const removed = await server.inject({
      method: 'DELETE',
      url: `${url}/tracks/${d}?version=${version}`,
      headers: owner,
    });
    expect(removed.statusCode).toBe(200);
    const stale = await move(guest, b!, d!, removed.json().version);
    expect(stale.statusCode).toBe(409);

    const final = (await server.inject({ url, headers: guest })).json();
    expect(final.version).toBe(version + 4);
    expect(new Set(final.items.map((item: { id: string }) => item.id))).toEqual(new Set([a, b, c]));
    const positions = await db
      .select({ position: playlistTracks.position })
      .from(playlistTracks)
      .where(eq(playlistTracks.spaceId, spaceId))
      .orderBy(asc(playlistTracks.position));
    expect(positions.map(({ position }) => position)).toEqual([0, 1, 2]);
    await expect.poll(() => updates.at(-1)?.version).toBe(final.version);
    expect(updates.at(-1)).toEqual({
      type: 'playlist.updated',
      spaceId,
      version: final.version,
      data: { items: final.items },
    });
    socket.terminate();
  });

  it('applies the space rules and explains conflicts with the current playlist', async () => {
    const owner = await createUser();
    const guest = await createUser();
    const open = await createPlaylist(owner);
    const restricted = await createPlaylist(owner, { accessMode: 'invited_only' });
    const hidden = await createPlaylist(owner, { visibility: 'private' });
    const add = (spaceId: string, trackId: string, version = 1, headers = guest) =>
      server.inject({
        method: 'POST',
        url: `/spaces/${spaceId}/playlist/tracks`,
        headers,
        payload: { trackId, version },
      });
    expect((await server.inject({ url: `/spaces/${open}/playlist` })).statusCode).toBe(401);
    expect((await add(restricted, trackIds[0]!)).json().error.code).toBe('SPACE_ACTION_FORBIDDEN');
    expect((await add(hidden, trackIds[0]!)).statusCode).toBe(404);
    expect((await add(open, randomUUID())).json().error.code).toBe('TRACK_NOT_FOUND');
    expect((await add(open, trackIds[0]!, 2)).json().error.code).toBe('PLAYLIST_CONFLICT');
    expect((await add(open, trackIds[0]!)).statusCode).toBe(201);
    const duplicate = await add(open, trackIds[0]!, 2);
    expect(duplicate.statusCode).toBe(409);
    expect(duplicate.json()).toMatchObject({
      error: { code: 'TRACK_ALREADY_IN_PLAYLIST' },
      playlist: { version: 2, items: [{ track: { id: trackIds[0] } }] },
    });
  });
});
