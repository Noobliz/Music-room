import { randomUUID } from 'node:crypto';

import Fastify, { type FastifyServerOptions, LogController } from 'fastify';
import helmet from '@fastify/helmet';
import fastifySwagger from '@fastify/swagger';
import fastifySwaggerUi from '@fastify/swagger-ui';
import fastifyWebsocket from '@fastify/websocket';
import { serializerCompiler, validatorCompiler } from 'fastify-type-provider-zod';

import { loggerOptions } from './lib/logger.js';
import { documentRoute, openApiDocument } from './lib/openapi.js';
import { actionLogPlugin } from './plugins/action-log.plugin.js';
import { authenticatePlugin } from './plugins/authenticate.plugin.js';
import { errorHandlerPlugin } from './plugins/error-handler.plugin.js';
import { rateLimitPlugin } from './plugins/rate-limit.plugin.js';
import { authRoutes } from './routes/auth.routes.js';
import { friendRoutes } from './routes/friends.routes.js';
import { healthRoutes } from './routes/health.routes.js';
import { logRoutes } from './routes/logs.routes.js';
import { playlistRoutes } from './routes/playlist.routes.js';
import { profileRoutes } from './routes/profiles.routes.js';
import { realtimeRoutes } from './routes/realtime.routes.js';
import { spaceRoutes } from './routes/spaces.routes.js';
import { trackRoutes } from './routes/tracks.routes.js';
import { trackVoteRoutes } from './routes/track-vote.routes.js';

type LogOutput = Pick<
  Exclude<FastifyServerOptions['logger'], boolean | undefined>,
  'stream' | 'transport'
>;

export const buildServer = async (logOutput: LogOutput = {}) => {
  const server = Fastify({
    logger: { ...loggerOptions, ...logOutput },
    logController: new LogController({ disableRequestLogging: true }),
    genReqId: () => randomUUID(),
  });

  server.setValidatorCompiler(validatorCompiler);
  server.setSerializerCompiler(serializerCompiler);

  await server.register(helmet, { contentSecurityPolicy: false });
  await server.register(actionLogPlugin);
  await server.register(authenticatePlugin);
  await server.register(rateLimitPlugin);
  await server.register(errorHandlerPlugin);

  await server.register(fastifySwagger, {
    openapi: openApiDocument,
    transform: documentRoute,
  });

  await server.register(fastifySwaggerUi, {
    routePrefix: '/docs',
  });

  await server.register(fastifyWebsocket, {
    options: { maxPayload: 4096 },
    errorHandler: (error, socket, request) => {
      request.log.error({ err: error }, 'Realtime connection failed');
      socket.terminate();
    },
  });

  await server.register(healthRoutes);
  await server.register(authRoutes, { prefix: '/auth' });
  await server.register(profileRoutes, { prefix: '/profiles' });
  await server.register(friendRoutes, { prefix: '/friends' });
  await server.register(trackRoutes, { prefix: '/tracks' });
  await server.register(spaceRoutes, { prefix: '/spaces' });
  await server.register(trackVoteRoutes, { prefix: '/spaces' });
  await server.register(playlistRoutes, { prefix: '/spaces' });
  await server.register(realtimeRoutes, { prefix: '/realtime' });
  await server.register(logRoutes, { prefix: '/logs' });

  return server;
};
