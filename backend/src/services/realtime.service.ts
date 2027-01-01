import { type FastifyBaseLogger } from 'fastify';
import { appConfig } from '../config.js';
import { db, type DbTransaction } from '../db/client.js';
import { AppError } from '../errors/app-error.js';
import { isSessionActive } from '../models/session.model.js';
import { findSpaceMembers } from '../models/space.model.js';
import { type ServerMessage } from '../schemas/realtime.schema.js';
import { requireLockedSpace, resolveAccess, type SpaceAccess } from './space-access.service.js';
import { type AuthContext } from './token.service.js';

export const UNAUTHORIZED_CLOSE_CODE = 4401;
export const RATE_LIMITED_CLOSE_CODE = 4429;

export type RealtimeConnection = {
  auth: AuthContext;
  send: (message: ServerMessage) => void;
  close: (code: number, reason: string) => void;
};

const connections = new Map<RealtimeConnection, Set<string>>();
const subscriptions = new Map<string, Map<RealtimeConnection, SpaceAccess>>();

export const ensureCanConnect = (userId: string): void => {
  const opened = [...connections.keys()].filter(({ auth }) => auth.userId === userId).length;
  if (opened >= appConfig.realtime.maxConnectionsPerUser) {
    throw new AppError(
      429,
      'TOO_MANY_CONNECTIONS',
      'Too many realtime connections are open for this account',
    );
  }
};

export const connect = (connection: RealtimeConnection): RealtimeConnection => {
  connections.set(connection, new Set());
  return connection;
};

export const unsubscribe = (connection: RealtimeConnection, spaceId: string): void => {
  connections.get(connection)?.delete(spaceId);
  const subscribers = subscriptions.get(spaceId);
  subscribers?.delete(connection);
  if (subscribers?.size === 0) {
    subscriptions.delete(spaceId);
  }
};

export const disconnect = (connection: RealtimeConnection): void => {
  for (const spaceId of connections.get(connection) ?? []) {
    unsubscribe(connection, spaceId);
  }
  connections.delete(connection);
};

export const subscribe = async (connection: RealtimeConnection, spaceId: string): Promise<void> => {
  await db.transaction(async (tx) => {
    const space = await requireLockedSpace(tx, connection.auth, spaceId, 'share');
    const spaceIds = connections.get(connection);
    if (!spaceIds) {
      return;
    }
    if (
      !spaceIds.has(spaceId) &&
      spaceIds.size >= appConfig.realtime.maxSubscriptionsPerConnection
    ) {
      throw new AppError(
        429,
        'TOO_MANY_SUBSCRIPTIONS',
        'Too many subscriptions on this connection, unsubscribe from a space first',
      );
    }
    spaceIds.add(spaceId);
    const subscribers = subscriptions.get(spaceId) ?? new Map<RealtimeConnection, SpaceAccess>();
    subscriptions.set(spaceId, subscribers.set(connection, space.access));
    connection.send({ type: 'subscribed', spaceId, version: space.version, data: null });
  });
};

export const subscribersOf = (spaceId: string): [RealtimeConnection, SpaceAccess][] => [
  ...(subscriptions.get(spaceId) ?? []),
];

export const isSubscribed = (connection: RealtimeConnection, spaceId: string): boolean =>
  subscriptions.get(spaceId)?.has(connection) ?? false;

export const updateSubscriberAccess = (
  connection: RealtimeConnection,
  spaceId: string,
  access: SpaceAccess,
): void => {
  subscriptions.get(spaceId)?.set(connection, access);
};

export const closeSpace = (spaceId: string, message: ServerMessage): void => {
  for (const [connection] of subscribersOf(spaceId)) {
    connection.send(message);
    unsubscribe(connection, spaceId);
  }
};

export const ensureSessionActive = async (connection: RealtimeConnection): Promise<void> => {
  const { userId, sessionId, expiresAt } = connection.auth;
  if (expiresAt.getTime() <= Date.now()) {
    connection.close(UNAUTHORIZED_CLOSE_CODE, 'TOKEN_EXPIRED');
  } else if (!(await isSessionActive(sessionId, userId))) {
    connection.close(UNAUTHORIZED_CLOSE_CODE, 'TOKEN_INVALID');
  }
};

const broadcastToViewers = async (
  log: FastifyBaseLogger,
  spaceId: string,
  build: (tx: DbTransaction, version: number) => Promise<ServerMessage>,
) => {
  const subscribers = subscribersOf(spaceId);
  if (subscribers.length === 0) return;
  const update = await db.transaction(
    async (tx) => {
      const members = await findSpaceMembers(spaceId, tx);
      if (!members) return;
      const recipients = subscribers
        .map(([connection]) => connection)
        .filter(
          ({ auth }) =>
            resolveAccess(members.space, auth.userId, members.inviteeIds.has(auth.userId)).canView,
        );
      if (recipients.length === 0) return;
      return { recipients, message: await build(tx, members.space.version) };
    },
    { isolationLevel: 'repeatable read', accessMode: 'read only' },
  );
  if (!update) return;
  for (const connection of update.recipients) {
    if (!isSubscribed(connection, spaceId)) continue;
    try {
      connection.send(update.message);
    } catch (error) {
      log.error({ err: error, spaceId }, 'Could not send update to subscriber');
    }
  }
};

export const publishToViewers = (
  log: FastifyBaseLogger,
  spaceId: string,
  build: (tx: DbTransaction, version: number) => Promise<ServerMessage>,
): void => {
  broadcastToViewers(log, spaceId, build).catch((error: unknown) => {
    log.error({ err: error, spaceId }, 'Realtime notification failed');
  });
};
