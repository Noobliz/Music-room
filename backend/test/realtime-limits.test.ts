import { randomUUID } from 'node:crypto';
import { once } from 'node:events';
import { type AddressInfo } from 'node:net';

import { eq, sql } from 'drizzle-orm';
import { authUsers } from 'drizzle-orm/supabase';
import { type FastifyInstance } from 'fastify';
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { WebSocket } from 'ws';

import type * as config from '../src/config.js';
import { closeDatabaseConnection, db } from '../src/db/client.js';
import { spaces } from '../src/db/schema.js';
import { type ServerMessage } from '../src/schemas/realtime.schema.js';
import { type SpaceView } from '../src/schemas/space.schema.js';
import { buildServer } from '../src/server.js';
import { publishToViewers, subscribersOf } from '../src/services/realtime.service.js';

vi.mock('../src/config.js', async (importOriginal) => {
  const { appConfig } = await importOriginal<typeof config>();
  return {
    appConfig: {
      ...appConfig,
      realtime: {
        maxConnectionsPerUser: 2,
        maxSubscriptionsPerConnection: 2,
        messagesPerMinute: 8,
      },
    },
  };
});

vi.mock('../src/services/token.service.js', () => ({
  verifyAccessToken: async (accessToken: string) => ({ userId: accessToken }),
}));

type Client = {
  socket: WebSocket;
  received: ServerMessage[];
  closeCode: () => number | undefined;
  subscribe: (spaceId: string) => void;
  unsubscribe: (spaceId: string) => void;
};

describe('realtime limits', () => {
  const ownerId = randomUUID();
  const spaceIds = [randomUUID(), randomUUID(), randomUUID()] as const;
  const [first, second, third] = spaceIds;
  const clients: Client[] = [];
  let server: FastifyInstance;

  const connect = async (userId: string): Promise<Client> => {
    const { port } = server.server.address() as AddressInfo;
    const socket = new WebSocket(`ws://127.0.0.1:${port}/realtime`, {
      headers: { authorization: `Bearer ${userId}` },
    });
    const received: ServerMessage[] = [];
    let closeCode: number | undefined;
    socket.on('message', (raw) => received.push(JSON.parse(raw.toString()) as ServerMessage));
    socket.on('close', (code) => {
      closeCode = code;
    });
    await once(socket, 'open');
    const send = (type: string) => (spaceId: string) =>
      socket.send(JSON.stringify({ type, spaceId }));
    const client = {
      socket,
      received,
      closeCode: () => closeCode,
      subscribe: send('subscribe'),
      unsubscribe: send('unsubscribe'),
    };
    clients.push(client);
    return client;
  };

  const answers = ({ received }: Client) =>
    received.map(({ type, spaceId, data }) =>
      type === 'error' ? [data.code, spaceId] : [type, spaceId],
    );

  const expectAnswers = (client: Client, expected: [string, string][]) =>
    expect.poll(() => answers(client)).toEqual(expected);

  const publish = (spaceId: string, name: string) =>
    publishToViewers(server.log, spaceId, async (_tx, version) => ({
      type: 'space.updated',
      spaceId,
      version,
      data: { name } as SpaceView,
    }));

  beforeAll(async () => {
    server = await buildServer();
    server.log.level = 'silent';
    await server.listen({ host: '127.0.0.1', port: 0 });
    await db.execute(
      sql`insert into auth.users (id, email) values (${ownerId}, ${`${ownerId}@music-room.test`})`,
    );
    await db
      .insert(spaces)
      .values(spaceIds.map((id) => ({ id, ownerId, kind: 'playlist' as const, name: 'Limits' })));
  });

  afterEach(() => {
    for (const { socket } of clients.splice(0)) socket.terminate();
    vi.useRealTimers();
  });

  afterAll(async () => {
    await db.delete(authUsers).where(eq(authUsers.id, ownerId));
    await server.close();
    await closeDatabaseConnection();
  });

  it('limits the connections of one account, then frees the place of a closed one', async () => {
    const alice = randomUUID();
    const attempts = await Promise.allSettled([1, 2, 3, 4].map(() => connect(alice)));
    expect(attempts.filter(({ status }) => status === 'fulfilled')).toHaveLength(2);
    await expect(connect(alice)).rejects.toThrow('429');
    await connect(randomUUID());

    clients[0]!.socket.close();
    await expect.poll(() => connect(alice).then(() => 'open', String)).toBe('open');
    await expect(connect(alice)).rejects.toThrow('429');
  });

  it('limits the subscriptions of one connection without counting a space twice', async () => {
    const alice = randomUUID();
    const client = await connect(alice);
    for (const spaceId of [first, first, second, third]) client.subscribe(spaceId);
    const expected: [string, string][] = [
      ['subscribed', first],
      ['subscribed', first],
      ['subscribed', second],
      ['TOO_MANY_SUBSCRIPTIONS', third],
    ];
    await expectAnswers(client, expected);

    client.subscribe(second);
    client.unsubscribe(first);
    client.subscribe(third);
    await expectAnswers(client, [...expected, ['subscribed', second], ['subscribed', third]]);

    client.socket.close();
    await expect.poll(() => subscribersOf(third)).toEqual([]);
    const reconnected = await connect(randomUUID());
    reconnected.subscribe(first);
    reconnected.subscribe(second);
    await expectAnswers(reconnected, [
      ['subscribed', first],
      ['subscribed', second],
    ]);
  });

  it('applies an unsubscribe sent right after its subscribe', async () => {
    const client = await connect(randomUUID());
    client.subscribe(first);
    client.unsubscribe(first);
    client.subscribe(second);
    await expectAnswers(client, [
      ['subscribed', first],
      ['subscribed', second],
    ]);
    expect(subscribersOf(first)).toEqual([]);
  });

  it('closes a connection that sends too many messages, until the next minute', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    const alice = randomUUID();
    const bob = await connect(randomUUID());
    bob.subscribe(first);
    await expectAnswers(bob, [['subscribed', first]]);

    const flooding = await connect(alice);
    for (let i = 0; i < 20; i += 1) flooding.subscribe(first);
    await expect.poll(flooding.closeCode).toBe(4429);
    await expect.poll(() => subscribersOf(first)).toHaveLength(1);

    const tooEarly = await connect(alice);
    tooEarly.subscribe(first);
    await expect.poll(tooEarly.closeCode).toBe(4429);
    expect(tooEarly.received).toEqual([]);

    publish(first, 'still live');
    await expect.poll(() => bob.received.at(-1)).toMatchObject({ data: { name: 'still live' } });

    vi.advanceTimersByTime(60_000);
    const recovered = await connect(alice);
    recovered.subscribe(first);
    await expectAnswers(recovered, [['subscribed', first]]);
  });

  it('cuts a client that stops reading while the others keep receiving', async () => {
    const slow = await connect(randomUUID());
    const healthy = await connect(randomUUID());
    for (const client of [slow, healthy]) {
      client.subscribe(first);
      await expectAnswers(client, [['subscribed', first]]);
    }

    slow.socket.pause();
    const large = 'x'.repeat(1024 * 1024);
    let sent = 0;
    while (subscribersOf(first).length === 2 && sent < 30) {
      sent += 1;
      publish(first, `${sent}${large}`);
      await expect.poll(() => healthy.received).toHaveLength(1 + sent);
    }
    expect(subscribersOf(first)).toHaveLength(1);

    publish(first, 'still live');
    await expect
      .poll(() => healthy.received.at(-1))
      .toMatchObject({ data: { name: 'still live' } });
    expect(healthy.socket.readyState).toBe(healthy.socket.OPEN);

    const back = await connect(randomUUID());
    back.subscribe(first);
    await expectAnswers(back, [['subscribed', first]]);
  });
});
