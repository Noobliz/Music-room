import { randomUUID } from 'node:crypto';
import { eq, inArray } from 'drizzle-orm';
import { authUsers } from 'drizzle-orm/supabase';
import { type FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';

import { db, closeDatabaseConnection } from '../src/db/client.js';
import { eventTrackProposals, tracks } from '../src/db/schema.js';
import { createSupabaseAdminClient } from '../src/lib/supabase.js';
import { buildServer } from '../src/server.js';

describe('Track Vote REST API', () => {
  let server: FastifyInstance;
  const trackId = randomUUID();
  const secondTrackId = randomUUID();
  const userIds: string[] = [];
  const createParticipant = async () => {
    const email = `vote_${randomUUID()}@music-room.test`;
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
    expect(login.statusCode).toBe(200);
    return { authorization: `Bearer ${login.json().session.accessToken}` };
  };

  beforeAll(async () => {
    server = await buildServer();
    server.log.level = 'silent';
    await db.insert(tracks).values(
      [trackId, secondTrackId].map((id) => ({
        id,
        title: 'Track Vote fixture',
        artist: 'Artist',
        durationMs: 1000,
        audioPath: id,
        contentHash: id,
      })),
    );
  });
  afterAll(async () => {
    for (const id of userIds) await db.delete(authUsers).where(eq(authUsers.id, id));
    await db.delete(tracks).where(inArray(tracks.id, [trackId, secondTrackId]));
    await server.close();
    await closeDatabaseConnection();
  });

  it('accepts one competing proposal and counts every distinct concurrent voter once', async () => {
    const voters = await Promise.all(Array.from({ length: 4 }, createParticipant));
    const owner = voters[0]!;
    const event = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers: owner,
      payload: { kind: 'event', name: 'Concurrent votes' },
    });
    expect(event.statusCode).toBe(201);
    const url = `/spaces/${event.json().id}`;
    const proposals = await Promise.all(
      voters.map((headers) =>
        server.inject({
          method: 'POST',
          url: url + '/proposals',
          headers,
          payload: { trackId },
        }),
      ),
    );
    expect(proposals.map((r) => r.statusCode).sort()).toEqual([201, 409, 409, 409]);
    const id = proposals.find((r) => r.statusCode === 201)!.json().id;
    const vote = (headers: typeof owner, method: 'PUT' | 'DELETE') =>
      server.inject({ method, headers, url: `${url}/proposals/${id}/vote` });
    const checkQueue = async (
      headers: typeof owner,
      version: number,
      voteCount: number,
      hasVoted: boolean,
    ) => {
      const res = await server.inject({ url: url + '/queue', headers });
      expect(res.statusCode).toBe(200);
      expect(res.json()).toMatchObject({ version, items: [{ id, voteCount, hasVoted }] });
    };
    const added = await Promise.all(voters.map((headers) => vote(headers, 'PUT')));
    expect(added.map((r) => r.statusCode)).toEqual([204, 204, 204, 204]);
    await checkQueue(owner, 6, 4, true);
    const removed = await Promise.all(voters.slice(1).map((headers) => vote(headers, 'DELETE')));
    expect(removed.map((r) => r.statusCode)).toEqual([204, 204, 204]);
    await checkQueue(owner, 9, 1, true);
    await checkQueue(voters[1]!, 9, 1, false);
  });

  it('breaks ties by proposal ID when vote counts and timestamps match', async () => {
    const headers = await createParticipant();
    const event = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers,
      payload: { kind: 'event', name: 'Tied tracks' },
    });
    expect(event.statusCode).toBe(201);
    const { id: spaceId, owner } = event.json();
    const ids = [randomUUID(), randomUUID()].sort();
    const common = { spaceId, proposedBy: owner.id, createdAt: new Date() };
    await db.insert(eventTrackProposals).values([
      { ...common, id: ids[1], trackId },
      { ...common, id: ids[0], trackId: secondTrackId },
    ]);
    const queue = await server.inject({ url: `/spaces/${spaceId}/queue`, headers });
    expect(queue.json().items).toMatchObject(ids.map((id) => ({ id, voteCount: 0 })));
  });

  it('scopes proposals and votes to an actionable event and returns the caller’s vote', async () => {
    const owner = await createParticipant();
    const guest = await createParticipant();
    const createSpace = async (kind: string, accessMode = 'everyone') => {
      const res = await server.inject({
        method: 'POST',
        url: '/spaces',
        headers: owner,
        payload: { name: 'Track Vote test', kind, accessMode },
      });
      expect(res.statusCode).toBe(201);
      return `/spaces/${res.json().id}`;
    };
    const event = await createSpace('event');
    const restricted = await createSpace('event', 'invited_only');
    const playlist = await createSpace('playlist');
    const propose = (space: string, id: string, headers = guest) =>
      server.inject({
        method: 'POST',
        url: space + '/proposals',
        headers,
        payload: { trackId: id },
      });
    expect((await server.inject({ url: event + '/queue' })).statusCode).toBe(401);
    expect((await propose(playlist, trackId)).statusCode).toBe(404);
    expect((await propose(restricted, trackId)).statusCode).toBe(403);
    expect((await propose(event, 'bad-id')).statusCode).toBe(400);
    expect((await propose(event, randomUUID())).json().error.code).toBe('TRACK_NOT_FOUND');
    const created = await propose(event, trackId);
    expect(created.statusCode).toBe(201);
    const id = created.json().id;
    expect((await propose(event, trackId)).json().error.code).toBe('TRACK_ALREADY_QUEUED');
    const vote = (space: string, method: 'PUT' | 'DELETE', headers = guest) =>
      server.inject({ method, url: `${space}/proposals/${id}/vote`, headers });
    const queue = async (headers = guest) =>
      (await server.inject({ url: event + '/queue', headers })).json().items;
    expect((await vote(restricted, 'PUT', owner)).statusCode).toBe(404);
    expect((await vote(event, 'PUT')).statusCode).toBe(204);
    expect((await vote(event, 'PUT')).statusCode).toBe(204);
    expect(await queue()).toMatchObject([
      { id, track: { id: trackId }, voteCount: 1, hasVoted: true },
    ]);
    expect(await queue(owner)).toMatchObject([{ id, voteCount: 1, hasVoted: false }]);
    expect((await vote(event, 'DELETE')).statusCode).toBe(204);
    expect(await queue()).toMatchObject([{ id, voteCount: 0, hasVoted: false }]);
  });

  it('lets only the owner advance the queue once per concurrent request and closes votes', async () => {
    const owner = await createParticipant();
    const guest = await createParticipant();
    const created = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers: owner,
      payload: { kind: 'event', name: 'Playback' },
    });
    const url = `/spaces/${created.json().id}`;
    const propose = async (id: string) =>
      (
        await server.inject({
          method: 'POST',
          url: url + '/proposals',
          headers: guest,
          payload: { trackId: id },
        })
      ).json().id;
    const first = await propose(trackId);
    const second = await propose(secondTrackId);
    const voteUrl = (id: string) => `${url}/proposals/${id}/vote`;
    await server.inject({ method: 'PUT', url: voteUrl(second), headers: guest });
    const next = (currentProposalId: string | null, headers = owner) =>
      server.inject({
        method: 'POST',
        url: url + '/playback/next',
        headers,
        payload: { currentProposalId },
      });
    expect((await next(null, guest)).json().error.code).toBe('NOT_SPACE_OWNER');
    const started = await next(null);
    expect(started.statusCode).toBe(200);
    expect(started.json()).toMatchObject({ nowPlaying: { id: second }, items: [{ id: first }] });
    const vote = await server.inject({ method: 'PUT', url: voteUrl(second), headers: guest });
    expect(vote.json().error.code).toBe('PROPOSAL_NOT_QUEUED');
    const concurrent = await Promise.all([next(second), next(second)]);
    expect(concurrent.map((r) => r.statusCode).sort()).toEqual([200, 409]);
    const queue = await server.inject({ url: url + '/queue', headers: guest });
    expect(queue.json()).toMatchObject({ nowPlaying: { id: first }, items: [] });
    expect((await next(first)).json()).toMatchObject({ nowPlaying: null, items: [] });
    expect((await next(null)).json().error.code).toBe('QUEUE_EMPTY');
    const history = await server.inject({ url: url + '/history', headers: guest });
    expect(history.json()).toMatchObject({ total: 2, items: [{ id: first }, { id: second }] });
  });

  it('limits votes to the place and the time slot of the event, in its time zone', async () => {
    const owner = await createParticipant();
    const guest = await createParticipant();
    const timeZone = 'Pacific/Kiritimati';
    const localTime = (offsetMinutes: number) =>
      new Date(Date.now() + offsetMinutes * 60_000)
        .toLocaleString('sv-SE', { timeZone })
        .replace(' ', 'T')
        .slice(0, 16);
    const zone = (startsIn: number, endsIn: number) => ({
      latitude: 48.8966,
      longitude: 2.3185,
      radiusMeters: 200,
      startsAt: localTime(startsIn),
      endsAt: localTime(endsIn),
      timeZone,
    });
    const created = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers: owner,
      payload: {
        kind: 'event',
        name: 'Rooftop party',
        accessMode: 'location_time',
        voteZone: zone(-60, 60),
      },
    });
    expect(created.statusCode).toBe(201);
    expect(created.json()).toMatchObject({ accessMode: 'location_time', voteZone: { timeZone } });
    const url = `/spaces/${created.json().id}`;
    const proposal = await server.inject({
      method: 'POST',
      url: url + '/proposals',
      headers: owner,
      payload: { trackId },
    });
    expect(proposal.statusCode).toBe(201);
    const vote = (position?: { latitude: number; longitude: number }) =>
      server.inject({
        method: 'PUT',
        url: `${url}/proposals/${proposal.json().id}/vote`,
        headers: guest,
        payload: { position },
      });
    const errorCode = async (position?: { latitude: number; longitude: number }) =>
      (await vote(position)).json().error.code;
    const inside = { latitude: 48.8971, longitude: 2.3192 };
    expect((await vote(inside)).statusCode).toBe(204);
    expect(await errorCode({ latitude: 48.8566, longitude: 2.3522 })).toBe('OUTSIDE_VOTE_ZONE');
    expect(await errorCode()).toBe('POSITION_REQUIRED');
    expect(await errorCode({ latitude: 91, longitude: 0 })).toBe('VALIDATION_ERROR');
    const reschedule = async (startsIn: number, endsIn: number) =>
      server.inject({
        method: 'PATCH',
        url,
        headers: owner,
        payload: { voteZone: zone(startsIn, endsIn) },
      });
    expect((await reschedule(-120, -60)).statusCode).toBe(200);
    expect(await errorCode(inside)).toBe('VOTE_ENDED');
    expect((await reschedule(60, 120)).statusCode).toBe(200);
    expect(await errorCode(inside)).toBe('VOTE_NOT_STARTED');
  });

  it('limits proposals separately from vote changes while keeping the queue readable', async () => {
    const headers = await createParticipant();
    const created = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers,
      payload: { kind: 'event', name: 'Limited event' },
    });
    const url = `/spaces/${created.json().id}`;
    const propose = () =>
      server.inject({ method: 'POST', url: url + '/proposals', headers, payload: { trackId } });
    const proposal = await propose();
    expect(proposal.statusCode).toBe(201);
    for (let i = 1; i < 10; i++) expect((await propose()).statusCode).toBe(409);
    const limited = await propose();
    expect(limited.statusCode).toBe(429);
    expect(limited.json().error.code).toBe('RATE_LIMITED');
    const voteUrl = `${url}/proposals/${proposal.json().id}/vote`;
    for (let i = 0; i < 60; i++) {
      const method = i % 2 === 0 ? 'PUT' : 'DELETE';
      expect((await server.inject({ method, url: voteUrl, headers })).statusCode).toBe(204);
    }
    expect((await server.inject({ method: 'PUT', url: voteUrl, headers })).statusCode).toBe(429);
    const guest = await createParticipant();
    expect((await server.inject({ method: 'PUT', url: voteUrl, headers: guest })).statusCode).toBe(
      204,
    );
    expect((await server.inject({ url: url + '/queue', headers })).statusCode).toBe(200);
  });
});
