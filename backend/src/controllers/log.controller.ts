import { type FastifyReply, type FastifyRequest } from 'fastify';

import { type LocalAction } from '../schemas/log.schema.js';

export const recordLocalAction = async (
  request: FastifyRequest<{ Body: LocalAction }>,
  reply: FastifyReply,
) => {
  request.localAction = request.body;
  return reply.status(204).send();
};
