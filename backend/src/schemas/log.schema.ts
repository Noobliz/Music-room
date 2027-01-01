import { z } from 'zod';

export const LOCAL_ACTION_TYPES = [
  'navigation.open',
  'playback.pause',
  'playback.resume',
  'playback.seek',
  'playback.stop',
] as const;

export const clientHeadersSchema = z.object({
  'x-client-platform': z.enum(['android', 'ios']).describe('Mobile platform'),
  'x-client-device': z
    .string()
    .regex(/^[\x20-\x7e]{1,100}$/, 'Must be 1 to 100 printable ASCII characters')
    .describe('Device model, such as "Google Pixel 8"'),
  'x-app-version': z
    .string()
    .max(32)
    .regex(/^\d+(\.\d+){0,3}([-+][\w.-]+)?$/, 'Must be a version such as 1.0 or 1.2.3-beta')
    .describe('Version of the app, such as "1.0"'),
});

export const localActionSchema = z
  .object({
    type: z.enum(LOCAL_ACTION_TYPES),
    screen: z
      .string()
      .regex(/^[A-Za-z]{1,40}$/, 'Must be 1 to 40 letters')
      .optional()
      .describe('Screen opened, such as "SpaceDetail"'),
    trackId: z.string().uuid().optional().describe('Track concerned, if any'),
  })
  .strict();

export type LocalAction = z.infer<typeof localActionSchema>;
