import { z } from 'zod';
import { spaceIdParamsSchema } from './space.schema.js';
import { trackSchema } from './track.schema.js';
import { positionSchema } from './vote-zone.schema.js';

export const proposalParams = spaceIdParamsSchema.extend({ proposalId: z.string().uuid() });
const position = positionSchema
  .optional()
  .describe('Required for a non-owner in a location_time event, ignored otherwise');
export const proposeTrackBody = z.object({ trackId: z.string().uuid(), position }).strict();
export const voteBody = z.preprocess((body) => body ?? {}, z.object({ position }).strict());
export const proposalCreated = z.object({ id: z.string().uuid() });
const proposalSchema = proposalCreated.extend({
  track: trackSchema,
  proposedBy: z.string().uuid(),
});
const nowPlayingSchema = proposalSchema
  .extend({ startedAt: z.string().datetime() })
  .describe('Track played on the device of the owner since startedAt');
const playedSchema = nowPlayingSchema.extend({ endedAt: z.string().datetime() });

export const queueSchema = z
  .object({
    version: z.number().int().positive(),
    nowPlaying: nowPlayingSchema.nullable(),
    items: z.array(
      proposalSchema.extend({
        createdAt: z.string().datetime(),
        voteCount: z.number().int().nonnegative(),
        hasVoted: z.boolean().describe('Whether I voted for it'),
      }),
    ),
  })
  .describe('Track playing now and ranked queue');

export const advanceBody = z
  .object({
    currentProposalId: z
      .string()
      .uuid()
      .nullable()
      .describe(
        'nowPlaying.id as last seen by the owner, null to start the event. A stale value is rejected so that concurrent requests advance the queue once',
      ),
  })
  .strict();

export const historyQuery = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).default(0),
});

export const historySchema = z
  .object({
    items: z.array(playedSchema).describe('Most recently ended first'),
    total: z.number().int().nonnegative(),
    limit: z.number().int().positive(),
    offset: z.number().int().nonnegative(),
  })
  .describe('One page of the tracks already played');

export type EventQueue = z.infer<typeof queueSchema>;
export type EventHistory = z.infer<typeof historySchema>;
