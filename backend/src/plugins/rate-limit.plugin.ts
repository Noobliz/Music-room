import rateLimit from '@fastify/rate-limit';
import { type FastifyRequest } from 'fastify';
import fp from 'fastify-plugin';

import { appConfig } from '../config.js';
import { AppError } from '../errors/app-error.js';

const userOrIp = (request: FastifyRequest): string => request.auth?.userId ?? request.ip;

export const rateLimitPlugin = fp(
  async (server) => {
    await server.register(rateLimit, {
      max: appConfig.api.rateLimitPerMinute,
      timeWindow: '1 minute',
      keyGenerator: userOrIp,
      errorResponseBuilder: () =>
        new AppError(429, 'RATE_LIMITED', 'Too many requests, try again later'),
    });
  },
  { name: 'rate-limit', dependencies: ['authenticate'] },
);
