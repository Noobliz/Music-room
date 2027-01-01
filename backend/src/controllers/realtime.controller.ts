import { type FastifyInstance, type FastifyRequest, type preHandlerHookHandler } from 'fastify';
import { type RawData, type WebSocket } from 'ws';

import { AppError } from '../errors/app-error.js';
import { type ErrorCode } from '../errors/error-codes.js';
import { logAction } from '../plugins/action-log.plugin.js';
import { type ClientMessage, clientMessageSchema } from '../schemas/realtime.schema.js';
import * as realtimeService from '../services/realtime.service.js';

export const HEARTBEAT_INTERVAL_MS = 30_000;
export const MAX_PENDING_BYTES = 1024 * 1024;

type MessageQuota = Awaited<ReturnType<ReturnType<FastifyInstance['createRateLimit']>>>;

const parseMessage = (raw: RawData): ClientMessage | undefined => {
  try {
    const parsed = clientMessageSchema.safeParse(JSON.parse(raw.toString()));
    return parsed.success ? parsed.data : undefined;
  } catch {
    return undefined;
  }
};

const handleMessage = async (
  connection: realtimeService.RealtimeConnection,
  message: ClientMessage,
): Promise<void> => {
  if (message.type === 'subscribe') {
    await realtimeService.subscribe(connection, message.spaceId);
  } else {
    realtimeService.unsubscribe(connection, message.spaceId);
  }
};

export const checkConnectionLimit: preHandlerHookHandler = (request, _reply, done) => {
  realtimeService.ensureCanConnect(request.auth.userId);
  done();
};

export const openConnection = (
  socket: WebSocket,
  request: FastifyRequest,
  countMessage: () => Promise<MessageQuota>,
) => {
  const openedAt = performance.now();
  logAction(request, { action: 'realtime.connect', result: 'success', durationMs: 0 });

  const connection = realtimeService.connect({
    auth: request.auth,
    send: (message) => {
      if (socket.readyState !== socket.OPEN) return;
      if (socket.bufferedAmount > MAX_PENDING_BYTES) {
        request.log.warn(
          { pendingBytes: socket.bufferedAmount },
          'Realtime client too slow, disconnected',
        );
        socket.terminate();
        return;
      }
      socket.send(JSON.stringify(message));
    },
    close: (code, reason) => socket.close(code, reason),
  });

  let pending = Promise.resolve();

  const receive = async (raw: RawData): Promise<void> => {
    const receivedAt = performance.now();
    const message = parseMessage(raw);
    const trace = (errorCode?: ErrorCode) =>
      logAction(request, {
        action: `realtime.${message?.type ?? 'invalid_message'}`,
        result: errorCode === 'INTERNAL_ERROR' ? 'error' : errorCode ? 'refused' : 'success',
        durationMs: performance.now() - receivedAt,
        errorCode,
        spaceId: message?.spaceId,
      });
    const quota = await countMessage();
    if (socket.readyState !== socket.OPEN) return;
    if (!quota.isAllowed && quota.isExceeded) {
      trace('RATE_LIMITED');
      connection.close(realtimeService.RATE_LIMITED_CLOSE_CODE, 'RATE_LIMITED');
      return;
    }
    if (!message) {
      trace('VALIDATION_ERROR');
      connection.send({
        type: 'error',
        spaceId: null,
        version: null,
        data: {
          code: 'VALIDATION_ERROR',
          message: 'Expected {"type":"subscribe"|"unsubscribe","spaceId":"<uuid>"}',
        },
      });
      return;
    }
    pending = pending
      .then(() => handleMessage(connection, message))
      .then(
        () => trace(),
        (error: unknown) => {
          if (!(error instanceof AppError)) {
            request.log.error({ err: error }, 'Realtime message failed');
          }
          const data =
            error instanceof AppError
              ? { code: error.code, message: error.message }
              : { code: 'INTERNAL_ERROR' as const, message: 'Internal server error' };
          trace(data.code);
          connection.send({ type: 'error', spaceId: message.spaceId, version: null, data });
        },
      );
  };

  socket.on('message', (raw) => {
    receive(raw).catch((error: unknown) => {
      request.log.error({ err: error }, 'Realtime message failed');
    });
  });

  let alive = true;
  socket.on('pong', () => {
    alive = true;
  });
  const heartbeat = setInterval(() => {
    if (!alive) {
      socket.terminate();
      return;
    }
    alive = false;
    socket.ping();
    realtimeService.ensureSessionActive(connection).catch((error: unknown) => {
      request.log.error({ err: error }, 'Realtime session check failed');
    });
  }, HEARTBEAT_INTERVAL_MS);

  socket.on('close', () => {
    clearInterval(heartbeat);
    realtimeService.disconnect(connection);
    logAction(request, {
      action: 'realtime.disconnect',
      result: 'success',
      durationMs: performance.now() - openedAt,
    });
  });
};
