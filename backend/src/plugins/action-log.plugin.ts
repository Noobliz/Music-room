import { type FastifyRequest } from 'fastify';
import fp from 'fastify-plugin';

import { type ErrorCode } from '../errors/error-codes.js';
import { clientHeadersSchema, type LocalAction } from '../schemas/log.schema.js';

declare module 'fastify' {
  interface FastifyRequest {
    localAction: LocalAction | null;
  }
}

type ActionTrace = {
  action: string;
  result: 'success' | 'refused' | 'error' | 'aborted';
  durationMs: number | null;
  statusCode?: number;
  errorCode?: ErrorCode;
  spaceId?: string;
  screen?: string;
  trackId?: string;
};

const { shape: clientHeaders } = clientHeadersSchema;

export const logAction = (request: FastifyRequest, trace: ActionTrace): void => {
  const { headers } = request;
  request.log.info(
    {
      ...trace,
      durationMs: trace.durationMs === null ? null : Math.round(trace.durationMs),
      userId: request.auth?.userId ?? null,
      platform:
        clientHeaders['x-client-platform'].safeParse(headers['x-client-platform']).data ?? null,
      device: clientHeaders['x-client-device'].safeParse(headers['x-client-device']).data ?? null,
      appVersion: clientHeaders['x-app-version'].safeParse(headers['x-app-version']).data ?? null,
    },
    'user action',
  );
};

const routeAction = ({ method, routeOptions }: FastifyRequest): string =>
  `${method} ${routeOptions.url ?? 'unknown route'}`;

const resultOf = (statusCode: number): ActionTrace['result'] => {
  if (statusCode >= 500) return 'error';
  return statusCode >= 400 ? 'refused' : 'success';
};

export const actionLogPlugin = fp(
  async (server) => {
    server.decorateRequest('localAction', null);

    server.addHook('onResponse', async (request, reply) => {
      const { localAction } = request;
      logAction(request, {
        action: localAction?.type ?? routeAction(request),
        screen: localAction?.screen,
        trackId: localAction?.trackId,
        result: resultOf(reply.statusCode),
        statusCode: reply.statusCode,
        durationMs: reply.elapsedTime,
      });
    });

    server.addHook('onRequestAbort', async (request) => {
      logAction(request, { action: routeAction(request), result: 'aborted', durationMs: null });
    });
  },
  { name: 'action-log' },
);
