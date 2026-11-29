-- Custom SQL migration file, put your code below! --
revoke all on table public.playlist_tracks from anon, authenticated;
--> statement-breakpoint
grant select on table public.playlist_tracks to authenticated;
