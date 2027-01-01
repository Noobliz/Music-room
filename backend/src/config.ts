import { config as loadEnv } from 'dotenv';
import { z } from 'zod';

loadEnv({ path: '../.env' });
loadEnv();

const portSchema = z.coerce.number().int().min(1).max(65535);

const envSchema = z.object({
  API_HOST: z.string().min(1).default('0.0.0.0'),
  API_PORT: portSchema.default(3000),
  API_RATE_LIMIT_PER_MINUTE: z.coerce.number().int().min(1).default(300),
  API_REALTIME_MAX_CONNECTIONS_PER_USER: z.coerce.number().int().min(1).default(10),
  API_REALTIME_MAX_SUBSCRIPTIONS_PER_CONNECTION: z.coerce.number().int().min(1).default(50),
  API_REALTIME_MESSAGES_PER_MINUTE: z.coerce.number().int().min(1).default(120),
  POSTGRES_HOST: z.string().min(1),
  POSTGRES_PORT: portSchema,
  POSTGRES_DB: z.string().min(1),
  POSTGRES_USER: z.string().min(1),
  POSTGRES_PASSWORD: z.string().min(1),
  DATABASE_URL: z.string().url(),
  SUPABASE_URL: z
    .string()
    .url()
    .transform((url) => url.replace(/\/+$/, '')),
  SUPABASE_PUBLISHABLE_KEY: z.string().min(1),
  SUPABASE_SECRET_KEY: z.string().min(1).optional(),
  APP_DEEP_LINK_URL: z
    .string()
    .url()
    .default('musicroom://auth')
    .transform((url) => url.replace(/\/+$/, '')),
});

const parsedEnv = envSchema.safeParse(process.env);

if (!parsedEnv.success) {
  const details = parsedEnv.error.issues
    .map((issue) => `${issue.path.join('.')}: ${issue.message}`)
    .join('; ');

  throw new Error(`Invalid server configuration: ${details}`);
}

export const appConfig = {
  api: {
    host: parsedEnv.data.API_HOST,
    port: parsedEnv.data.API_PORT,
    rateLimitPerMinute: parsedEnv.data.API_RATE_LIMIT_PER_MINUTE,
  },
  realtime: {
    maxConnectionsPerUser: parsedEnv.data.API_REALTIME_MAX_CONNECTIONS_PER_USER,
    maxSubscriptionsPerConnection: parsedEnv.data.API_REALTIME_MAX_SUBSCRIPTIONS_PER_CONNECTION,
    messagesPerMinute: parsedEnv.data.API_REALTIME_MESSAGES_PER_MINUTE,
  },
  database: {
    url: parsedEnv.data.DATABASE_URL,
    host: parsedEnv.data.POSTGRES_HOST,
    port: parsedEnv.data.POSTGRES_PORT,
    name: parsedEnv.data.POSTGRES_DB,
    user: parsedEnv.data.POSTGRES_USER,
  },
  supabase: {
    url: parsedEnv.data.SUPABASE_URL,
    publishableKey: parsedEnv.data.SUPABASE_PUBLISHABLE_KEY,
    secretKey: parsedEnv.data.SUPABASE_SECRET_KEY,
  },
  app: {
    deepLinkUrl: parsedEnv.data.APP_DEEP_LINK_URL,
  },
} as const;
