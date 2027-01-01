import { type FastifyDynamicSwaggerOptions } from '@fastify/swagger';
import { type RouteOptions } from 'fastify';
import { jsonSchemaTransform } from 'fastify-type-provider-zod';
import { type ZodTypeAny } from 'zod';

import { appConfig } from '../config.js';
import { ERROR_CODES, type ErrorCode } from '../errors/error-codes.js';
import { errorResponseSchema } from '../schemas/error.schema.js';
import { clientHeadersSchema } from '../schemas/log.schema.js';

type JsonSchema = Record<string, unknown> & { description?: string };
type ErrorJsonSchema = JsonSchema & {
  properties: { error: { properties: { code: { enum: ErrorCode[] }; details?: JsonSchema } } };
};

const DOCS_URL = 'https://github.com/Noobliz/Music-room/blob/main/docs';

const docsLink = (file: string, description: string) => ({
  url: `${DOCS_URL}/${file}`,
  description,
});

const everyResponse = {
  429: errorResponseSchema.describe('RATE_LIMITED'),
  500: errorResponseSchema.describe('INTERNAL_ERROR'),
};

const bodyResponses = {
  413: errorResponseSchema.describe('PAYLOAD_TOO_LARGE: 1 MiB at most'),
  415: errorResponseSchema.describe('UNSUPPORTED_MEDIA_TYPE'),
};

const quotaOf = ({ config, schema }: RouteOptions): string => {
  const rateLimit = config?.rateLimit;
  const scope = schema?.security ? 'user' : 'IP address';
  if (rateLimit === false) return 'quota in the description of the route';
  return typeof rateLimit?.max === 'number'
    ? `${rateLimit.max} requests per minute per ${scope} on this route`
    : `general quota of ${appConfig.api.rateLimitPerMinute} requests per minute per ${scope}`;
};

const toErrorResponse = (response: ErrorJsonSchema, description: string): JsonSchema => {
  const { error } = response.properties;
  const codes = ERROR_CODES.filter((code) => new RegExp(`\\b${code}\\b`).test(description));
  const { details, ...common } = error.properties;
  const properties = {
    ...common,
    code: { ...common.code, enum: codes },
    ...(codes.includes('VALIDATION_ERROR') ? { details } : {}),
  };
  return {
    ...response,
    description,
    properties: {
      ...response.properties,
      error: { ...error, properties },
    },
  };
};

export const documentRoute: NonNullable<FastifyDynamicSwaggerOptions['transform']> = (input) => {
  const { schema, route } = input;
  if (!schema || schema.hide) return jsonSchemaTransform(input);

  const { schema: documented, url } = jsonSchemaTransform({
    ...input,
    schema: {
      ...schema,
      headers: schema.headers ?? clientHeadersSchema.partial(),
      response: {
        ...everyResponse,
        ...(schema.body ? bodyResponses : {}),
        ...(schema.response as Record<string, ZodTypeAny>),
      },
    },
  });

  const response: Record<string, JsonSchema> = {};
  for (const [status, json] of Object.entries(documented.response as Record<string, JsonSchema>)) {
    const description = json.description ?? '';
    if (!json.properties && !json.items) {
      response[status] = { type: 'null', description };
    } else if (Number(status) < 400) {
      response[status] = json;
    } else if (status === '429') {
      response[status] = {
        ...toErrorResponse(json as ErrorJsonSchema, `${description}: ${quotaOf(route)}`),
        headers: {
          'Retry-After': { type: 'integer', description: 'Seconds to wait before retrying' },
        },
      };
    } else if (status === '400' && schema.body && !description.includes('BAD_REQUEST')) {
      response[status] = toErrorResponse(
        json as ErrorJsonSchema,
        `${description}, or BAD_REQUEST (malformed JSON)`,
      );
    } else {
      response[status] = toErrorResponse(json as ErrorJsonSchema, description);
    }
  }
  return { schema: { ...documented, response }, url };
};

export const openApiDocument: NonNullable<FastifyDynamicSwaggerOptions['openapi']> = {
  info: {
    title: 'Music Room API',
    version: '0.1.0',
    description: [
      '**Authentication.** Log in with POST /auth/login, then send the accessToken in the Authorization header, after the word Bearer. It lasts one hour: renew it with POST /auth/refresh.',
      '**Errors.** Every error contains error.code and error.message. Rely on the code; the message can change.',
      `**Quotas.** Any route can answer 429: wait for the number of seconds in Retry-After. Routes without their own quota share the general one: ${appConfig.api.rateLimitPerMinute} requests per minute, per user when logged in, otherwise per IP address. The X-RateLimit-Limit, X-RateLimit-Remaining and X-RateLimit-Reset headers give its state.`,
      '**Mobile headers.** The app sends X-Client-Platform, X-Client-Device and X-App-Version with every request. Only POST /logs/actions requires them.',
      `**Logs.** Each request writes one line with the user, the action, its result and these headers, never a body or a token. See [logs.md](${DOCS_URL}/logs.md).`,
      `**Security.** Protections, limits and possible improvements are in [security.md](${DOCS_URL}/security.md).`,
    ].join('\n\n'),
  },
  tags: [
    { name: 'system', description: 'Service status' },
    { name: 'track-vote', description: 'Event queues, track proposals and votes' },
    {
      name: 'playlist',
      description: 'Collaborative playlists: ordered tracks edited together',
    },
    {
      name: 'auth',
      description: 'Email, password and Google authentication, linked login methods',
    },
    { name: 'profiles', description: 'User profiles, avatar and account deletion' },
    { name: 'friends', description: 'Friend requests, friends list and user search' },
    { name: 'tracks', description: 'Music catalog: search, track details and audio streaming' },
    {
      name: 'spaces',
      description:
        'Events and playlists shared by Track Vote and Playlist Editor: visibility, access mode and invitations',
    },
    {
      name: 'realtime',
      description: 'WebSocket pushing the changes of the spaces I subscribe to',
      externalDocs: docsLink('realtime.md', 'Messages, limits and reconnection'),
    },
    {
      name: 'logs',
      description: 'Traces of the local actions of the app',
      externalDocs: docsLink('logs.md', 'Log fields, privacy and retention'),
    },
  ],
  components: {
    securitySchemes: {
      bearerAuth: {
        type: 'http',
        scheme: 'bearer',
        bearerFormat: 'JWT',
        description: 'session.accessToken returned by POST /auth/login',
      },
    },
  },
};
