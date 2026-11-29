import rateLimit from '@fastify/rate-limit';
import { type FastifyPluginAsyncZod } from 'fastify-type-provider-zod';
import { type z } from 'zod';
import * as controller from '../controllers/playlist.controller.js';
import { AppError } from '../errors/app-error.js';
import { errorResponseSchema } from '../schemas/error.schema.js';
import {
  addEntryBody,
  conflictResponseSchema,
  entryParams,
  moveEntryBody,
  playlistSchema,
  removeEntryQuery,
} from '../schemas/playlist.schema.js';
import { spaceIdParamsSchema, type SpaceIdParams } from '../schemas/space.schema.js';

const EDITS_PER_MINUTE = 60;
const secured = { tags: ['playlist'], security: [{ bearerAuth: [] }] };
const readErrors = {
  400: errorResponseSchema.describe('VALIDATION_ERROR'),
  401: errorResponseSchema.describe('Missing or invalid access token'),
  404: errorResponseSchema.describe('SPACE_NOT_FOUND'),
};
const writeErrors = {
  ...readErrors,
  403: errorResponseSchema.describe('SPACE_ACTION_FORBIDDEN'),
  409: conflictResponseSchema,
  429: errorResponseSchema.describe('RATE_LIMITED'),
};
const concurrency = `Every edit sends the version last seen by the client and returns the new state. Edits of different tracks made from the same version are all applied. A version newer than the server, a move of a track that someone else moved after that version, or a reference to a removed track gives 409 with the current playlist. Subscribers receive playlist.updated. Up to ${EDITS_PER_MINUTE} edits per minute per user across playlists.`;

export const playlistRoutes: FastifyPluginAsyncZod = async (server) => {
  server.addHook('onRequest', server.authenticate);
  await server.register(rateLimit, {
    global: false,
    max: EDITS_PER_MINUTE,
    timeWindow: '1 minute',
    keyGenerator: (request) => request.auth.userId,
    errorResponseBuilder: () =>
      new AppError(429, 'RATE_LIMITED', 'Too many requests, try again later'),
  });
  const limitAdds = server.rateLimit<{
    Params: SpaceIdParams;
    Body: z.infer<typeof addEntryBody>;
  }>();
  const limitMoves = server.rateLimit<{
    Params: z.infer<typeof entryParams>;
    Body: z.infer<typeof moveEntryBody>;
  }>();
  const limitRemovals = server.rateLimit<{
    Params: z.infer<typeof entryParams>;
    Querystring: z.infer<typeof removeEntryQuery>;
  }>();
  server.get(
    '/:id/playlist',
    {
      schema: {
        ...secured,
        summary: 'Read the tracks of the playlist in order',
        params: spaceIdParamsSchema,
        response: { ...readErrors, 200: playlistSchema },
      },
    },
    controller.getPlaylist,
  );
  server.post(
    '/:id/playlist/tracks',
    {
      preHandler: limitAdds,
      schema: {
        ...secured,
        summary: 'Add a catalog track to the playlist',
        description: concurrency,
        params: spaceIdParamsSchema,
        body: addEntryBody,
        response: {
          ...writeErrors,
          201: playlistSchema,
          404: errorResponseSchema.describe('SPACE_NOT_FOUND or TRACK_NOT_FOUND'),
        },
      },
    },
    controller.addTrack,
  );
  server.post(
    '/:id/playlist/tracks/:entryId/move',
    {
      preHandler: limitMoves,
      schema: {
        ...secured,
        summary: 'Place a track of the playlist after another one',
        description: concurrency,
        params: entryParams,
        body: moveEntryBody,
        response: {
          ...writeErrors,
          200: playlistSchema,
          400: errorResponseSchema.describe('VALIDATION_ERROR or BAD_REQUEST'),
        },
      },
    },
    controller.moveTrack,
  );
  server.delete(
    '/:id/playlist/tracks/:entryId',
    {
      preHandler: limitRemovals,
      schema: {
        ...secured,
        summary: 'Remove a track from the playlist',
        description: `Removing a track that is already gone returns the current playlist. ${concurrency}`,
        params: entryParams,
        querystring: removeEntryQuery,
        response: { ...writeErrors, 200: playlistSchema },
      },
    },
    controller.removeTrack,
  );
};
