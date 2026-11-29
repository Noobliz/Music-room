import { type FastifyBaseLogger } from 'fastify';
import { db, type DbTransaction } from '../db/client.js';
import { AppError } from '../errors/app-error.js';
import {
  advanceQueue,
  findPlayingProposalId,
  insertProposal,
  selectHistory,
  selectNowPlaying,
  selectQueue,
  setQueuedVote,
} from '../models/track-vote.model.js';
import { findSpaceMembers } from '../models/space.model.js';
import { lockUserForQueueWrite } from '../models/user.model.js';
import { type EventHistory, type EventQueue } from '../schemas/track-vote.schema.js';
import { isSubscribed, subscribersOf } from './realtime.service.js';
import { type Position } from '../schemas/vote-zone.schema.js';
import {
  requireActionableSpace,
  requirePresence,
  requireViewableSpace,
  requireLockedSpace,
  requireOwnerRole,
  resolveAccess,
  type AccessibleSpace,
} from './space-access.service.js';
import { toTrackView } from './track.service.js';
import { type AuthContext } from './token.service.js';

const requireEvent = (space: AccessibleSpace) => {
  if (space.kind !== 'event') throw new AppError(404, 'SPACE_NOT_FOUND', 'No event with this id');
};

const snapshot = { isolationLevel: 'repeatable read', accessMode: 'read only' } as const;

type PlayedRow = NonNullable<Awaited<ReturnType<typeof selectNowPlaying>>>;

const toNowPlaying = ({ id, track, proposedBy, startedAt }: PlayedRow) => ({
  id,
  track: toTrackView(track),
  proposedBy,
  startedAt: startedAt!.toISOString(),
});

const toPlayedView = (row: PlayedRow) => ({
  ...toNowPlaying(row),
  endedAt: row.endedAt!.toISOString(),
});

const loadQueue = async (tx: DbTransaction, spaceId: string, userIds: string[]) => {
  const [playing, rows] = await Promise.all([
    selectNowPlaying(tx, spaceId),
    selectQueue(tx, spaceId, userIds),
  ]);
  return {
    nowPlaying: playing ? toNowPlaying(playing) : null,
    rows: rows.map(({ track, createdAt, voterIds, ...proposal }) => ({
      item: { ...proposal, track: toTrackView(track), createdAt: createdAt.toISOString() },
      voters: new Set(voterIds),
    })),
  };
};

const queueForUser = (
  { nowPlaying, rows }: Awaited<ReturnType<typeof loadQueue>>,
  userId: string,
) => ({
  nowPlaying,
  items: rows.map(({ item, voters }) => ({ ...item, hasVoted: voters.has(userId) })),
});

export const listQueue = (auth: AuthContext, spaceId: string): Promise<EventQueue> =>
  db.transaction(async (tx) => {
    const space = await requireViewableSpace(auth, spaceId, tx);
    requireEvent(space);
    const queue = await loadQueue(tx, spaceId, [auth.userId]);
    return { version: space.version, ...queueForUser(queue, auth.userId) };
  }, snapshot);

export const listHistory = (
  auth: AuthContext,
  spaceId: string,
  limit: number,
  offset: number,
): Promise<EventHistory> =>
  db.transaction(async (tx) => {
    requireEvent(await requireViewableSpace(auth, spaceId, tx));
    const { rows, total } = await selectHistory(tx, spaceId, limit, offset);
    return { items: rows.map(toPlayedView), total, limit, offset };
  }, snapshot);

const broadcastQueue = async (log: FastifyBaseLogger, spaceId: string) => {
  const subscribers = subscribersOf(spaceId);
  if (subscribers.length === 0) return;
  const update = await db.transaction(async (tx) => {
    const members = await findSpaceMembers(spaceId, tx);
    if (!members) return;
    const recipients = subscribers
      .map(([connection]) => connection)
      .filter(
        ({ auth }) =>
          resolveAccess(members.space, auth.userId, members.inviteeIds.has(auth.userId)).canView,
      );
    if (recipients.length === 0) return;
    const userIds = [...new Set(recipients.map(({ auth }) => auth.userId))];
    const queue = await loadQueue(tx, spaceId, userIds);
    return { recipients, queue, version: members.space.version };
  }, snapshot);
  if (!update) return;
  for (const connection of update.recipients) {
    if (!isSubscribed(connection, spaceId)) continue;
    try {
      connection.send({
        type: 'queue.updated',
        spaceId,
        version: update.version,
        data: queueForUser(update.queue, connection.auth.userId),
      });
    } catch (error) {
      log.error({ err: error, spaceId }, 'Could not send queue to subscriber');
    }
  }
};

export const publishQueue = (log: FastifyBaseLogger, spaceId: string): void => {
  broadcastQueue(log, spaceId).catch((error: unknown) => {
    log.error({ err: error, spaceId }, 'Queue notification failed');
  });
};

const requireQueueWrite = async (
  tx: DbTransaction,
  auth: AuthContext,
  spaceId: string,
  position: Position | undefined,
) => {
  if (!(await lockUserForQueueWrite(tx, auth.userId))) {
    throw new AppError(401, 'TOKEN_INVALID', 'The account no longer exists');
  }
  const space = await requireLockedSpace(tx, auth, spaceId, 'no key update');
  requireEvent(space);
  requireActionableSpace(space);
  await requirePresence(tx, space, position);
};

export const proposeTrack = async (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  trackId: string,
  position: Position | undefined,
) => {
  let proposal;
  try {
    proposal = await db.transaction(async (tx) => {
      await requireQueueWrite(tx, auth, spaceId, position);
      return insertProposal(tx, spaceId, trackId, auth.userId);
    });
  } catch (error) {
    if (
      error instanceof Error &&
      'constraint_name' in error &&
      error.constraint_name === 'event_track_proposals_track_id_tracks_id_fk'
    ) {
      throw new AppError(404, 'TRACK_NOT_FOUND', 'No catalog track with this id');
    }
    throw error;
  }
  if (!proposal)
    throw new AppError(409, 'TRACK_ALREADY_QUEUED', 'This track is already queued or playing');
  publishQueue(log, spaceId);
  return proposal;
};

export const setVote = async (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  proposalId: string,
  voted: boolean,
  position: Position | undefined,
) => {
  const result = await db.transaction(async (tx) => {
    await requireQueueWrite(tx, auth, spaceId, position);
    return setQueuedVote(tx, spaceId, proposalId, auth.userId, voted);
  });
  if (result === 'missing') {
    throw new AppError(404, 'PROPOSAL_NOT_FOUND', 'No queued proposal with this id in the event');
  }
  if (result === 'closed') {
    throw new AppError(409, 'PROPOSAL_NOT_QUEUED', 'Voting is closed once a track is playing');
  }
  if (result === 'changed') publishQueue(log, spaceId);
};

export const advancePlayback = async (
  log: FastifyBaseLogger,
  auth: AuthContext,
  spaceId: string,
  currentProposalId: string | null,
): Promise<EventQueue> => {
  await db.transaction(async (tx) => {
    const space = await requireLockedSpace(tx, auth, spaceId, 'no key update');
    requireEvent(space);
    requireOwnerRole(space);
    const playingId = await findPlayingProposalId(tx, spaceId);
    if (playingId !== currentProposalId) {
      throw new AppError(
        409,
        'PLAYBACK_CONFLICT',
        'The current track has already changed, reload the queue',
      );
    }
    if (!(await advanceQueue(tx, spaceId, playingId))) {
      throw new AppError(409, 'QUEUE_EMPTY', 'No track is queued');
    }
  });
  publishQueue(log, spaceId);
  return listQueue(auth, spaceId);
};
