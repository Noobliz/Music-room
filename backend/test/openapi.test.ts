import { randomUUID } from 'node:crypto';

import { type FastifyInstance, type InjectOptions } from 'fastify';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';

import { closeDatabaseConnection } from '../src/db/client.js';
import { buildServer } from '../src/server.js';

type Operation = {
  summary?: string;
  security?: unknown[];
  requestBody?: unknown;
  parameters?: { in: string; name: string; required?: boolean }[];
  responses: Record<
    string,
    {
      description: string;
      headers?: Record<string, unknown>;
      content?: {
        'application/json': {
          schema: { properties: { error: { properties: { code: { enum: string[] } } } } };
        };
      };
    }
  >;
};

const PUBLIC_ROUTES = [
  'GET /auth/redirect',
  'GET /health',
  'POST /auth/email/resend',
  'POST /auth/email/verify',
  'POST /auth/login',
  'POST /auth/oauth/{provider}',
  'POST /auth/password/forgot',
  'POST /auth/password/reset',
  'POST /auth/refresh',
  'POST /auth/signup',
];

describe('published API contract', () => {
  let server: FastifyInstance;
  let operations: [string, Operation][];

  beforeAll(async () => {
    server = await buildServer();
    server.log.level = 'silent';
    await server.ready();
    const paths = server.swagger().paths as Record<string, Record<string, Operation>>;
    operations = Object.entries(paths).flatMap(([path, methods]) =>
      Object.entries(methods).map(([method, operation]): [string, Operation] => [
        `${method.toUpperCase()} ${path}`,
        operation,
      ]),
    );
  });

  afterAll(async () => {
    await server.close();
    await closeDatabaseConnection();
  });

  it('requires a token on exactly the routes documented as authenticated', async () => {
    const open = operations.filter(([, { security }]) => !security).map(([name]) => name);
    expect(open.sort()).toEqual(PUBLIC_ROUTES);

    for (const [name, { security }] of operations) {
      const [method, path] = name.split(' ') as [InjectOptions['method'], string];
      const { statusCode } = await server.inject({
        method,
        url: path.replace(/\{\w+\}/g, randomUUID()),
      });
      expect([name, statusCode === 401]).toEqual([name, security !== undefined]);
    }
  });

  it('documents the headers, quotas and error codes of every route', () => {
    for (const [name, { summary, parameters, requestBody, responses }] of operations) {
      expect(summary, name).toBeTruthy();
      const headers = parameters?.filter((parameter) => parameter.in === 'header');
      expect(
        headers?.map((header) => [header.name, header.required ?? false]),
        name,
      ).toEqual(
        ['x-client-platform', 'x-client-device', 'x-app-version'].map((header) => [
          header,
          name === 'POST /logs/actions',
        ]),
      );
      expect(responses['429']?.headers, name).toHaveProperty('Retry-After');
      expect(responses['429']?.description, name).toMatch(/RATE_LIMITED: .*quota|per minute/);
      if (requestBody)
        expect(Object.keys(responses), name).toEqual(expect.arrayContaining(['413', '415']));

      for (const [status, { description, content }] of Object.entries(responses)) {
        expect(description, `${name} ${status}`).not.toBe('Default Response');
        if (Number(status) < 400 || !content) continue;
        const codes = content['application/json'].schema.properties.error.properties.code.enum;
        expect(codes, `${name} ${status} ${description}`).not.toHaveLength(0);
      }
    }
  });
});
