import { randomBytes, randomUUID } from 'node:crypto';
import { mkdtemp, readdir, rm, utimes, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { inArray, sql } from 'drizzle-orm';
import { authUsers } from 'drizzle-orm/supabase';
import { type FastifyInstance } from 'fastify';
import { afterAll, beforeAll, describe, expect, it, vi } from 'vitest';

import { closeDatabaseConnection, db } from '../src/db/client.js';
import { prepareLogDirectory } from '../src/lib/logger.js';
import { type AuthResponse } from '../src/schemas/auth.schema.js';
import { buildServer } from '../src/server.js';
import * as trackService from '../src/services/track.service.js';

const UUID = /^[0-9a-f-]{36}$/;

describe('action logs', () => {
  let server: FastifyInstance;
  let user: AuthResponse;
  let headers: Record<string, string>;
  const lines: string[] = [];
  const credentials = {
    email: `test_${randomBytes(5).toString('hex')}@music-room.test`,
    password: 'Password123!',
  };
  const client = {
    'x-client-platform': 'android',
    'x-client-device': 'Google Pixel 8',
    'x-app-version': '1.0',
  };
  const loggedClient = { platform: 'android', device: 'Google Pixel 8', appVersion: '1.0' };

  const findLog = (fields: object) =>
    vi.waitFor(() => {
      const logs = lines.map((line) => JSON.parse(line));
      expect(logs).toContainEqual(expect.objectContaining(fields));
      return logs
        .filter((log) => Object.entries(fields).every(([key, value]) => log[key] === value))
        .at(-1);
    });

  const pause = (overrides: object = {}) =>
    server.inject({
      method: 'POST',
      url: '/logs/actions',
      headers,
      payload: { type: 'playback.pause' },
      ...overrides,
    });

  beforeAll(async () => {
    server = await buildServer({ stream: { write: (line: string) => lines.push(line) } });
    await server.ready();
    await server.inject({
      method: 'POST',
      url: '/auth/signup',
      payload: { ...credentials, username: `test_${randomBytes(5).toString('hex')}` },
    });
    await db.execute(
      sql`update auth.users set email_confirmed_at = now() where email = ${credentials.email}`,
    );
    user = (
      await server.inject({ method: 'POST', url: '/auth/login', payload: credentials })
    ).json<AuthResponse>();
    headers = { ...client, authorization: `Bearer ${user.session.accessToken}` };
  });

  afterAll(async () => {
    await db.delete(authUsers).where(inArray(authUsers.email, [credentials.email]));
    await server.close();
    await closeDatabaseConnection();
  });

  it('logs an authorized action with its user and client', async () => {
    await server.inject({ url: '/profiles/me', headers });

    const log = await findLog({ action: 'GET /profiles/me' });
    expect(log).toMatchObject({
      result: 'success',
      statusCode: 200,
      userId: user.user.id,
      reqId: expect.stringMatching(UUID),
      durationMs: expect.any(Number),
      ...loggedClient,
    });
    expect(Date.parse(log.time)).toBeGreaterThan(Date.now() - 60_000);
  });

  it('logs a refusal, and ignores invalid client headers', async () => {
    await server.inject({
      url: '/friends',
      headers: { ...client, 'x-client-platform': 'toaster', 'x-app-version': 'latest' },
    });

    expect(await findLog({ action: 'GET /friends' })).toMatchObject({
      result: 'refused',
      statusCode: 401,
      userId: null,
      platform: null,
      device: 'Google Pixel 8',
      appVersion: null,
    });
  });

  it('logs the WebSocket connection, subscriptions and refusals', async () => {
    const space = await server.inject({
      method: 'POST',
      url: '/spaces',
      headers,
      payload: { kind: 'event', name: 'Logged event' },
    });
    const spaceId = space.json().id;
    const unknownId = randomUUID();
    const socket = await server.injectWS('/realtime', { headers });
    socket.send(JSON.stringify({ type: 'subscribe', spaceId }));
    socket.send(JSON.stringify({ type: 'subscribe', spaceId: unknownId }));
    socket.send('{"type":"secret-message"}');

    const common = { userId: user.user.id, ...loggedClient };
    const subscribed = await findLog({ action: 'realtime.subscribe', spaceId });
    expect(subscribed).toMatchObject({ ...common, result: 'success' });
    expect(await findLog({ action: 'realtime.subscribe', spaceId: unknownId })).toMatchObject({
      ...common,
      result: 'refused',
      errorCode: 'SPACE_NOT_FOUND',
    });
    expect(await findLog({ action: 'realtime.invalid_message' })).toMatchObject({
      result: 'refused',
    });
    socket.terminate();
    expect(await findLog({ action: 'realtime.connect' })).toMatchObject(common);
    expect(await findLog({ action: 'realtime.disconnect' })).toMatchObject({
      reqId: subscribed.reqId,
    });
  });

  it('logs a local pause under the user of the session', async () => {
    const trackId = randomUUID();
    const response = await pause({ payload: { type: 'playback.pause', trackId } });
    expect(response.statusCode).toBe(204);

    expect(await findLog({ action: 'playback.pause' })).toMatchObject({
      result: 'success',
      trackId,
      userId: user.user.id,
      ...loggedClient,
    });
  });

  it('logs the screen opened, without accepting its arguments', async () => {
    const open = (screen: string) => pause({ payload: { type: 'navigation.open', screen } });
    expect((await open('SpaceDetail')).statusCode).toBe(204);
    expect(await findLog({ action: 'navigation.open' })).toMatchObject({ screen: 'SpaceDetail' });
    expect((await open('SpaceDetail/48.856613')).statusCode).toBe(400);
  });

  it('accepts only known, small and identified local actions', async () => {
    const { authorization } = headers;
    expect((await pause({ headers: client })).statusCode).toBe(401);
    expect((await pause({ headers: { authorization } })).statusCode).toBe(400);
    expect((await pause({ payload: { type: 'unknown' } })).statusCode).toBe(400);
    expect(
      (await pause({ payload: { type: 'playback.pause', userId: randomUUID() } })).statusCode,
    ).toBe(400);
    expect((await pause({ payload: { type: 'a'.repeat(1024) } })).statusCode).toBe(413);

    const statusCodes = [];
    for (let i = 0; i < 60; i += 1) statusCodes.push((await pause()).statusCode);
    expect(statusCodes).toContain(204);
    expect(statusCodes.at(-1)).toBe(429);
    expect((await server.inject({ url: '/profiles/me', headers })).statusCode).toBe(200);
  });

  it('never writes sensitive data, even when a request fails', async () => {
    const signedUrl = 'https://storage.test/object/sign/track.mp3?token=signed-url-token';
    const failure = Object.assign(new Error(`Could not read\n${signedUrl}`), {
      parameters: ['error-parameter'],
      cause: new Error('error-cause'),
    });
    vi.spyOn(trackService, 'getTrackStream').mockRejectedValueOnce(failure);
    await server.inject({ url: `/tracks/${randomUUID()}/stream`, headers });
    expect(await findLog({ action: 'GET /tracks/:id/stream' })).toMatchObject({
      result: 'error',
      statusCode: 500,
    });
    expect(await findLog({ msg: 'Unhandled error' })).toMatchObject({
      err: { type: 'Error', stack: expect.stringContaining('action-log.test.ts') },
    });

    await server.inject({ url: '/auth/redirect?token_hash=email-token&type=email' });
    await server.inject({ url: '/unknown/path-token?token=query-token' });
    await server
      .injectWS('/auth/redirect?token_hash=email-token&type=email')
      .then((socket) => socket.terminate());
    await server.inject({
      method: 'POST',
      url: `/spaces/${randomUUID()}/proposals`,
      headers,
      payload: { trackId: randomUUID(), position: { latitude: 48.856613, longitude: 2.352222 } },
    });
    await findLog({ action: 'POST /spaces/:id/proposals' });
    await findLog({ action: 'GET unknown route' });

    const output = lines.join('');
    for (const secret of [
      credentials.email,
      credentials.password,
      user.session.accessToken,
      user.session.refreshToken,
      'signed-url-token',
      'error-parameter',
      'error-cause',
      'email-token',
      'path-token',
      'query-token',
      'secret-message',
      '48.856613',
      '2.352222',
    ]) {
      expect(output).not.toContain(secret);
    }
  });

  it('deletes the log files older than 14 days', async () => {
    const directory = await mkdtemp(join(tmpdir(), 'music-room-logs-'));
    const daysAgo = (days: number) => new Date(Date.now() - days * 24 * 60 * 60 * 1000);
    for (const [name, days] of [
      ['api.old.log', 15],
      ['api.recent.log', 13],
    ] as const) {
      await writeFile(join(directory, name), '');
      await utimes(join(directory, name), daysAgo(days), daysAgo(days));
    }

    await prepareLogDirectory(directory);

    expect(await readdir(directory)).toEqual(['api.recent.log']);
    await rm(directory, { recursive: true });
  });
});
