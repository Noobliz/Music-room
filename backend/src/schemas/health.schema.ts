import { z } from 'zod';

export const healthResponseSchema = z
  .object({ status: z.literal('ok') })
  .describe('The API is running');

export type HealthResponse = z.infer<typeof healthResponseSchema>;
