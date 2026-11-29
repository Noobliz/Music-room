import { z } from 'zod';
import { errorResponseSchema } from './error.schema.js';
import { spaceIdParamsSchema } from './space.schema.js';
import { trackSchema } from './track.schema.js';

const knownVersion = z
  .number()
  .int()
  .positive()
  .describe('Version of the playlist last seen by the client');
const afterId = z
  .string()
  .uuid()
  .nullable()
  .describe('Entry to place the track after, null for the top of the playlist');

export const entryParams = spaceIdParamsSchema.extend({ entryId: z.string().uuid() });

export const addEntryBody = z
  .object({
    trackId: z.string().uuid(),
    afterId: afterId
      .optional()
      .describe('Entry to place the track after, null for the top, omitted for the end'),
    version: knownVersion,
  })
  .strict();

export const moveEntryBody = z.object({ afterId, version: knownVersion }).strict();

export const removeEntryQuery = z.object({ version: z.coerce.number().int().positive() });

export const playlistSchema = z
  .object({
    version: z.number().int().positive(),
    items: z.array(
      z.object({
        id: z.string().uuid().describe('Entry of the playlist, used by afterId and moves'),
        track: trackSchema,
        addedBy: z.string().uuid().nullable().describe('Null once the account is deleted'),
        addedAt: z.string().datetime(),
      }),
    ),
  })
  .describe('Tracks of the playlist in order');

export const conflictResponseSchema = errorResponseSchema
  .extend({ playlist: playlistSchema.describe('Current state, to resynchronize the client') })
  .describe('PLAYLIST_CONFLICT or TRACK_ALREADY_IN_PLAYLIST');

export type Playlist = z.infer<typeof playlistSchema>;
