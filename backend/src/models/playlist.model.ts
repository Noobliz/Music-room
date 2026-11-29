import { and, asc, eq, lt, sql } from 'drizzle-orm';

import { type DbTransaction } from '../db/client.js';
import { playlistTracks as entries, spaces, tracks } from '../db/schema.js';
import { type DbExecutor } from './space.model.js';

export const selectPlaylist = (executor: DbExecutor, spaceId: string) =>
  executor
    .select({
      id: entries.id,
      track: tracks,
      position: entries.position,
      addedBy: entries.addedBy,
      movedInVersion: entries.movedInVersion,
      createdAt: entries.createdAt,
    })
    .from(entries)
    .innerJoin(tracks, eq(tracks.id, entries.trackId))
    .where(eq(entries.spaceId, spaceId))
    .orderBy(asc(entries.position));

export type PlaylistRow = Awaited<ReturnType<typeof selectPlaylist>>[number];

export const insertEntry = async (
  tx: DbTransaction,
  values: typeof entries.$inferInsert,
): Promise<string> => {
  const [entry] = await tx.insert(entries).values(values).returning({ id: entries.id });
  return (entry as { id: string }).id;
};

export const deleteEntry = (tx: DbTransaction, entryId: string) =>
  tx.delete(entries).where(eq(entries.id, entryId));

export const markMoved = (tx: DbTransaction, entryId: string, version: number) =>
  tx.update(entries).set({ movedInVersion: version }).where(eq(entries.id, entryId));

export const saveOrder = async (
  tx: DbTransaction,
  spaceId: string,
  current: Map<string, number>,
  order: string[],
): Promise<void> => {
  const changed = order
    .map((id, position) => [id, position] as const)
    .filter(([id, position]) => current.get(id) !== position);
  if (changed.length === 0) return;
  const values = sql.join(
    changed.map(([id, position]) => sql`(${id}::uuid, ${position}::integer)`),
    sql`, `,
  );
  await tx.execute(
    sql`update ${entries} set position = -target.position - 1
      from (values ${values}) as target(id, position)
      where ${entries.id} = target.id`,
  );
  await tx
    .update(entries)
    .set({ position: sql`-${entries.position} - 1` })
    .where(and(eq(entries.spaceId, spaceId), lt(entries.position, 0)));
};

export const incrementVersion = (tx: DbTransaction, spaceId: string) =>
  tx
    .update(spaces)
    .set({ version: sql`${spaces.version} + 1` })
    .where(eq(spaces.id, spaceId));
