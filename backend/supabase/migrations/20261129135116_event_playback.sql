ALTER TABLE "event_track_proposals" ADD COLUMN "started_at" timestamp with time zone;--> statement-breakpoint
ALTER TABLE "event_track_proposals" ADD COLUMN "ended_at" timestamp with time zone;--> statement-breakpoint
CREATE UNIQUE INDEX "event_track_proposals_playing_idx" ON "event_track_proposals" USING btree ("space_id") WHERE "event_track_proposals"."status" = 'playing';--> statement-breakpoint
CREATE INDEX "event_track_proposals_history_idx" ON "event_track_proposals" USING btree ("space_id","ended_at" DESC NULLS LAST,"id" DESC NULLS LAST) WHERE "event_track_proposals"."status" = 'played';--> statement-breakpoint
ALTER TABLE "event_track_proposals" ADD CONSTRAINT "event_track_proposals_playback_times" CHECK (case "event_track_proposals"."status"
        when 'queued' then "event_track_proposals"."started_at" is null and "event_track_proposals"."ended_at" is null
        when 'playing' then "event_track_proposals"."started_at" is not null and "event_track_proposals"."ended_at" is null
        else "event_track_proposals"."started_at" is not null and "event_track_proposals"."ended_at" is not null
          and "event_track_proposals"."ended_at" >= "event_track_proposals"."started_at"
      end);