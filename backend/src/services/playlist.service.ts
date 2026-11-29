import { type FastifyBaseLogger } from 'fastify';
import { db, type DbTransaction } from '../db/client.js';
import { AppError } from '../errors/app-error.js';
import {
  deleteEntry,
  incrementVersion,
  insertEntry,
  markMoved,
  saveOrder,
  selectPlaylist,
  type PlaylistRow,
} from '../models/playlist.model.js';
import { lockUserForQueueWrite } from '../models/user.model.js';
import { type Playlist } from '../schemas/playlist.schema.js';
import { publishToViewers } from './realtime.service.js';
import {
  requireActionableSpace,
  requireLockedSpace,
  requireViewableSpace,
  type AccessibleSpace,
} from './space-access.service.js';
import { toTrackView } from './track.service.js';
import { type AuthContext } from './token.service.js';

const requirePlaylist = (space: AccessibleSpace) => {
  if (space.kind !== 'playlist') {
    throw new AppError(404, 'SPACE_NOT_FOUND', 'No playlist with this id');
  }
};

const snapshot = { isolationLevel: 'repeatable read', accessMode: 'read only' } as const;

const toView = (version: number, rows: PlaylistRow[]): Playlist => ({
  version,
  items: rows.map(({ id, track, addedBy, createdAt }) => ({
    id,
    track: toTrackView(track),
    addedBy,
    addedAt: createdAt.toISOString(),
  })),
});

const readPlaylist = async (tx: DbTransaction, version: number, spaceId: string) =>
  toView(version, await selectPlaylist(tx, spaceId));

export const getPlaylist = (auth: AuthContext, spaceId: string): Promise<Playlist> =>
  db.transaction(async (tx) => {
    const space = await requireViewableSpace(auth, spaceId, tx);
    requirePlaylist(space);
    return readPlaylist(tx, space.version, spaceId);
  }, snapshot);

export const publishPlaylist = (log: FastifyBaseLogger, spaceId: string) =>
  publishToViewers(log, spaceId, async (tx, version) => ({
    type: 'playlist.updated',
    spaceId,
    version,
    data: { items: (await readPlaylist(tx, version, spaceId)).items },
  }));

type Edit = {
  tx: DbTransaction;
  rows: PlaylistRow[];
  nextVersion: number;
  conflict: (code: 'PLAYLIST_CONFLICT' | 'TRACK_ALREADY_IN_PLAYLIST', message: string) => AppError;
};

const edit = async (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  knownVersion: number,
  change: (edit: Edit) => Promise<boolean>,
): Promise<Playlist> => {
  const playlist = await db.transaction(async (tx) => {
    if (!(await lockUserForQueueWrite(tx, auth.userId))) {
      throw new AppError(401, 'TOKEN_INVALID', 'The account no longer exists');
    }
    const space = await requireLockedSpace(tx, auth, spaceId, 'no key update');
    requirePlaylist(space);
    requireActionableSpace(space);
    const rows = await selectPlaylist(tx, spaceId);
    const conflict: Edit['conflict'] = (code, message) =>
      new AppError(409, code, message, { playlist: toView(space.version, rows) });
    if (knownVersion > space.version) {
      throw conflict('PLAYLIST_CONFLICT', 'This version of the playlist does not exist yet');
    }
    const changed = await change({ tx, rows, nextVersion: space.version + 1, conflict });
    if (!changed) return { playlist: toView(space.version, rows), changed };
    await incrementVersion(tx, spaceId);
    return { playlist: await readPlaylist(tx, space.version + 1, spaceId), changed };
  });
  if (playlist.changed) publishPlaylist(log, spaceId);
  return playlist.playlist;
};

const positions = (rows: PlaylistRow[]) => new Map(rows.map(({ id, position }) => [id, position]));

const insertAfter = (
  order: string[],
  entryId: string,
  afterId: string | null,
  conflict: Edit['conflict'],
) => {
  if (afterId === null) return [entryId, ...order];
  const index = order.indexOf(afterId);
  if (index < 0) {
    throw conflict('PLAYLIST_CONFLICT', 'The track to place after was removed from the playlist');
  }
  return [...order.slice(0, index + 1), entryId, ...order.slice(index + 1)];
};

export const addTrack = async (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  trackId: string,
  afterId: string | null | undefined,
  knownVersion: number,
): Promise<Playlist> => {
  try {
    return await edit(
      log,
      auth,
      spaceId,
      knownVersion,
      async ({ tx, rows, nextVersion, conflict }) => {
        if (rows.some(({ track }) => track.id === trackId)) {
          throw conflict('TRACK_ALREADY_IN_PLAYLIST', 'This track is already in the playlist');
        }
        const order = rows.map(({ id }) => id);
        const anchor = afterId === undefined ? (order.at(-1) ?? null) : afterId;
        const end = Math.max(-1, ...rows.map(({ position }) => position)) + 1;
        const entryId = await insertEntry(tx, {
          spaceId,
          trackId,
          position: end,
          addedBy: auth.userId,
          movedInVersion: nextVersion,
        });
        const current = positions(rows).set(entryId, end);
        await saveOrder(tx, spaceId, current, insertAfter(order, entryId, anchor, conflict));
        return true;
      },
    );
  } catch (error) {
    if (
      error instanceof Error &&
      'constraint_name' in error &&
      error.constraint_name === 'playlist_tracks_track_id_tracks_id_fk'
    ) {
      throw new AppError(404, 'TRACK_NOT_FOUND', 'No catalog track with this id');
    }
    throw error;
  }
};

export const moveTrack = (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  entryId: string,
  afterId: string | null,
  knownVersion: number,
): Promise<Playlist> => {
  if (afterId === entryId) {
    throw new AppError(400, 'BAD_REQUEST', 'A track cannot be placed after itself');
  }
  return edit(log, auth, spaceId, knownVersion, async ({ tx, rows, nextVersion, conflict }) => {
    const entry = rows.find(({ id }) => id === entryId);
    if (!entry) {
      throw conflict('PLAYLIST_CONFLICT', 'This track was removed from the playlist');
    }
    if (entry.movedInVersion > knownVersion) {
      throw conflict('PLAYLIST_CONFLICT', 'Someone else moved this track in the meantime');
    }
    const order = rows.map(({ id }) => id);
    const others = order.filter((id) => id !== entryId);
    const moved = insertAfter(others, entryId, afterId, conflict);
    if (moved.every((id, index) => id === order[index])) return false;
    await saveOrder(tx, spaceId, positions(rows), moved);
    await markMoved(tx, entryId, nextVersion);
    return true;
  });
};

export const removeTrack = (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  entryId: string,
  knownVersion: number,
): Promise<Playlist> =>
  edit(log, auth, spaceId, knownVersion, async ({ tx, rows }) => {
    if (!rows.some(({ id }) => id === entryId)) return false;
    await deleteEntry(tx, entryId);
    const order = rows.map(({ id }) => id).filter((id) => id !== entryId);
    await saveOrder(tx, spaceId, positions(rows), order);
    return true;
  });
