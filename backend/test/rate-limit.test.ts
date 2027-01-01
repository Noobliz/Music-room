import { randomUUID } from 'node:crypto';

import { type FastifyInstance, type InjectOptions } from 'fastify';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { appConfig } from '../src/config.js';
import { buildServer } from '../src/server.js';

vi.mock('../src/services/token.service.js', () => ({
  verifyAccessToken: async (accessToken: string) => ({ userId: accessToken }),
}));

describe('rate limits', () => {
  let server: FastifyInstance;

  beforeEach(async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    server = await buildServer();
    server.log.level = 'silent';
  });

  afterEach(async () => {
    await server.close();
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  const as = (user: string) => ({ authorization: `Bearer ${user}` });

  // Invalid requests are enough: they count, and never reach the database or Supabase.
  const exhaust = async (request: InjectOptions, max: number, statusCode = 400) => {
    for (let i = 0; i < max; i += 1) {
      expect((await server.inject(request)).statusCode).toBe(statusCode);
    }
    const limited = await server.inject(request);
    expect(limited.statusCode).toBe(429);
    expect(limited.json()).toEqual({
      error: { code: 'RATE_LIMITED', message: 'Too many requests, try again later' },
    });
    expect(limited.headers['retry-after']).toBe('60');
  };

  it.each([
    ['/auth/login', 20],
    ['/auth/oauth/google', 20],
    ['/auth/signup', 10],
    ['/auth/password/forgot', 10],
    ['/auth/password/reset', 10],
    ['/auth/email/resend', 10],
    ['/auth/email/verify', 10],
    ['/auth/refresh', 30],
  ])('limits %s to %i requests per minute, then recovers', async (url, max) => {
    const request: InjectOptions = { method: 'POST', url, payload: {} };
    await exhaust(request, max);

    vi.advanceTimersByTime(59_000);
    const waiting = await server.inject(request);
    expect(waiting.statusCode).toBe(429);
    expect(waiting.headers['retry-after']).toBe('1');

    vi.advanceTimersByTime(1_000);
    expect((await server.inject(request)).statusCode).toBe(400);
  });

  it('applies the general quota per account, not per network', async () => {
    const request = { url: '/profiles/not-a-uuid' };
    await exhaust({ ...request, headers: as('alice') }, appConfig.api.rateLimitPerMinute);

    expect((await server.inject({ ...request, headers: as('bob') })).statusCode).toBe(400);
  });

  it('applies the general quota to anonymous and unknown routes', async () => {
    await exhaust({ url: '/unknown' }, appConfig.api.rateLimitPerMinute, 404);
    expect((await server.inject({ url: '/health' })).statusCode).toBe(429);
  });

  it('keeps the vote, playback and playlist quotas independent', async () => {
    const space = `/spaces/${randomUUID()}`;
    const entry = `${space}/playlist/tracks/${randomUUID()}`;
    const headers = as('alice');
    const quotas: [InjectOptions, number][] = [
      [{ method: 'PUT', url: `${space}/proposals/not-a-uuid/vote` }, 60],
      [{ method: 'POST', url: `${space}/proposals`, payload: {} }, 10],
      [{ method: 'POST', url: `${space}/playback/next`, payload: {} }, 30],
      [{ method: 'POST', url: `${space}/playlist/tracks`, payload: {} }, 60],
    ];

    await exhaust({ url: '/profiles/not-a-uuid', headers }, appConfig.api.rateLimitPerMinute);
    for (const [request, max] of quotas) {
      await exhaust({ ...request, headers }, max);
      expect((await server.inject({ ...request, headers: as('bob') })).statusCode).toBe(400);
    }

    const move = await server.inject({
      method: 'POST',
      url: `${entry}/move`,
      headers,
      payload: {},
    });
    expect(move.statusCode).toBe(429);
    expect((await server.inject({ method: 'DELETE', url: entry, headers })).statusCode).toBe(429);
  });

  it('adds Retry-After when the Supabase quota is reached', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () =>
      Response.json(
        { code: 429, error_code: 'over_request_rate_limit', msg: 'limit' },
        { status: 429 },
      ),
    );

    const response = await server.inject({
      method: 'POST',
      url: '/auth/login',
      payload: { email: 'user@music-room.test', password: 'Password123!' },
    });
    expect(response.statusCode).toBe(429);
    expect(response.json().error.code).toBe('RATE_LIMITED');
    expect(response.headers['retry-after']).toBe('60');
  });

  it('sets the security headers and refuses oversized bodies', async () => {
    const response = await server.inject({
      method: 'POST',
      url: '/auth/login',
      payload: { email: 'a'.repeat(1024 * 1024) },
    });
    expect(response.statusCode).toBe(413);
    expect(response.json().error.code).toBe('PAYLOAD_TOO_LARGE');
    expect(response.headers).toMatchObject({
      'x-content-type-options': 'nosniff',
      'x-frame-options': 'SAMEORIGIN',
      'referrer-policy': 'no-referrer',
    });
  });
});
