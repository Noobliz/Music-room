import { type FastifyPluginAsyncZod } from 'fastify-type-provider-zod';
import { z } from 'zod';

import * as logController from '../controllers/log.controller.js';
import { errorResponseSchema } from '../schemas/error.schema.js';
import { clientHeadersSchema, localActionSchema } from '../schemas/log.schema.js';

const LOCAL_ACTIONS_PER_MINUTE = 60;
const LOCAL_ACTION_MAX_BYTES = 1024;

export const logRoutes: FastifyPluginAsyncZod = async (server) => {
  server.post(
    '/actions',
    {
      config: { rateLimit: { max: LOCAL_ACTIONS_PER_MINUTE } },
      bodyLimit: LOCAL_ACTION_MAX_BYTES,
      schema: {
        tags: ['logs'],
        summary: 'Record a local action of the app',
        description: `For gestures that call no other route, such as a pause. Every other action is already logged by its own route. The user comes from the session and the time from the server. Up to ${LOCAL_ACTIONS_PER_MINUTE} requests per minute per user, ${LOCAL_ACTION_MAX_BYTES} bytes each.`,
        security: [{ bearerAuth: [] }],
        headers: clientHeadersSchema,
        body: localActionSchema,
        response: {
          204: z.null().describe('Action recorded'),
          400: errorResponseSchema.describe('VALIDATION_ERROR or BAD_REQUEST'),
          401: errorResponseSchema.describe('TOKEN_MISSING, TOKEN_INVALID or TOKEN_EXPIRED'),
          413: errorResponseSchema.describe('PAYLOAD_TOO_LARGE'),
          429: errorResponseSchema.describe('RATE_LIMITED'),
        },
      },
      onRequest: [server.authenticate],
    },
    logController.recordLocalAction,
  );
};
