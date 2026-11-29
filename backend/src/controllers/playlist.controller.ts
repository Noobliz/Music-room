import { type FastifyReply, type FastifyRequest } from 'fastify';
import { type z } from 'zod';
import {
  type addEntryBody,
  type entryParams,
  type moveEntryBody,
  type removeEntryQuery,
} from '../schemas/playlist.schema.js';
import { type SpaceIdParams } from '../schemas/space.schema.js';
import * as playlist from '../services/playlist.service.js';

type EntryParams = z.infer<typeof entryParams>;

export const getPlaylist = (request: FastifyRequest<{ Params: SpaceIdParams }>) =>
  playlist.getPlaylist(request.auth, request.params.id);

export const addTrack = async (
  request: FastifyRequest<{ Params: SpaceIdParams; Body: z.infer<typeof addEntryBody> }>,
  reply: FastifyReply,
) =>
  reply
    .status(201)
    .send(
      await playlist.addTrack(
        request.log,
        request.auth,
        request.params.id,
        request.body.trackId,
        request.body.afterId,
        request.body.version,
      ),
    );

export const moveTrack = (
  request: FastifyRequest<{ Params: EntryParams; Body: z.infer<typeof moveEntryBody> }>,
) =>
  playlist.moveTrack(
    request.log,
    request.auth,
    request.params.id,
    request.params.entryId,
    request.body.afterId,
    request.body.version,
  );

export const removeTrack = (
  request: FastifyRequest<{ Params: EntryParams; Querystring: z.infer<typeof removeEntryQuery> }>,
) =>
  playlist.removeTrack(
    request.log,
    request.auth,
    request.params.id,
    request.params.entryId,
    request.query.version,
  );
