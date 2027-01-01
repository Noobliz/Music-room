import { mkdir, readdir, stat, unlink } from 'node:fs/promises';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

import { type FastifyServerOptions } from 'fastify';

type LoggerOptions = Exclude<FastifyServerOptions['logger'], boolean | undefined>;

const LOG_DIRECTORY = fileURLToPath(new URL('../../logs', import.meta.url));
const DAYS_KEPT = 14;
const serializeError = (error: Error & { code?: unknown; statusCode?: unknown }) => ({
  type: error.name,
  message: '[redacted]',
  code: error.code,
  statusCode: error.statusCode,
  stack: (error.stack ?? '')
    .split('\n')
    .filter((line) => /^\s+at /.test(line))
    .join('\n'),
});

export const loggerOptions: LoggerOptions = {
  timestamp: () => `,"time":"${new Date().toISOString()}"`,
  serializers: {
    err: serializeError,
    req: ({ method, routeOptions }) => ({ method, route: routeOptions?.url }),
  },
  redact: { paths: ['path'], remove: true },
};

export const logTransport: LoggerOptions['transport'] = {
  targets: [
    { target: 'pino/file', options: { destination: 1 } },
    {
      target: 'pino-roll',
      options: {
        file: join(LOG_DIRECTORY, 'api'),
        extension: '.log',
        dateFormat: 'yyyy-MM-dd',
        frequency: 'daily',
        size: '100m',
        limit: { count: DAYS_KEPT, removeOtherLogFiles: true },
      },
    },
  ],
};
export const prepareLogDirectory = async (directory = LOG_DIRECTORY): Promise<void> => {
  await mkdir(directory, { recursive: true });
  const expiresBefore = Date.now() - DAYS_KEPT * 24 * 60 * 60 * 1000;
  for (const name of await readdir(directory)) {
    const file = join(directory, name);
    if (name.endsWith('.log') && (await stat(file)).mtimeMs < expiresBefore) {
      await unlink(file);
    }
  }
};
