import { type FastifyPluginAsyncZod } from 'fastify-type-provider-zod';
import * as controller from '../controllers/playlist.controller.js';
import { errorResponseSchema } from '../schemas/error.schema.js';
import {
  addEntryBody,
  conflictResponseSchema,
  entryParams,
  moveEntryBody,
  playlistSchema,
  removeEntryQuery,
} from '../schemas/playlist.schema.js';
import { spaceIdParamsSchema } from '../schemas/space.schema.js';

const EDITS_PER_MINUTE = 60;
const secured = { tags: ['playlist'], security: [{ bearerAuth: [] }] };
const readErrors = {
  400: errorResponseSchema.describe('VALIDATION_ERROR'),
  401: errorResponseSchema.describe('TOKEN_MISSING, TOKEN_INVALID or TOKEN_EXPIRED'),
  404: errorResponseSchema.describe('SPACE_NOT_FOUND'),
};
const writeErrors = {
  ...readErrors,
  403: errorResponseSchema.describe('SPACE_ACTION_FORBIDDEN'),
  409: conflictResponseSchema,
  429: errorResponseSchema.describe('RATE_LIMITED'),
};
const concurrency = `Every edit sends the version last seen by the client and returns the new state. Edits of different tracks made from the same version are all applied. A version newer than the server, a move of a track that someone else moved after that version, or a reference to a removed track gives 409 with the current playlist. Subscribers receive playlist.updated. Up to ${EDITS_PER_MINUTE} edits per minute per user across playlists.`;

const editRoutes: FastifyPluginAsyncZod = async (server) => {
  server.addHook('onRequest', server.rateLimit({ max: EDITS_PER_MINUTE }));
  server.post(
    '/:id/playlist/tracks',
    {
      config: { rateLimit: false },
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
      config: { rateLimit: false },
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
      config: { rateLimit: false },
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

export const playlistRoutes: FastifyPluginAsyncZod = async (server) => {
  server.addHook('onRequest', server.authenticate);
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
  await server.register(editRoutes);
};
