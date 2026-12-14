import { sql } from 'drizzle-orm';
import {
  index,
  integer,
  pgPolicy,
  pgTable,
  timestamp,
  uniqueIndex,
  uuid,
} from 'drizzle-orm/pg-core';
import { authenticatedRole, authUid, authUsers } from 'drizzle-orm/supabase';
import { spaces } from './spaces.js';
import { tracks } from './tracks.js';

export const playlistTracks = pgTable(
  'playlist_tracks',
  {
    id: uuid('id').primaryKey().defaultRandom(),
    spaceId: uuid('space_id')
      .notNull()
      .references(() => spaces.id, { onDelete: 'cascade' }),
    trackId: uuid('track_id')
      .notNull()
      .references(() => tracks.id, { onDelete: 'cascade' }),
    position: integer('position').notNull(),
    addedBy: uuid('added_by').references(() => authUsers.id, { onDelete: 'set null' }),
    movedInVersion: integer('moved_in_version').notNull(),
    createdAt: timestamp('created_at', { withTimezone: true }).notNull().defaultNow(),
  },
  (table) => [
    uniqueIndex('playlist_tracks_position_idx').on(table.spaceId, table.position),
    uniqueIndex('playlist_tracks_space_track_idx').on(table.spaceId, table.trackId),
    index('playlist_tracks_track_idx').on(table.trackId),
    index('playlist_tracks_added_by_idx').on(table.addedBy),
    pgPolicy('members can read playlist tracks', {
      for: 'select',
      to: authenticatedRole,
      using: sql`public.is_space_member(${table.spaceId}, ${authUid})`,
    }),
  ],
);

export type PlaylistTrack = typeof playlistTracks.$inferSelect;
