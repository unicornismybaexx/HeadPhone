-- HeadPhone / CVNT music distribution + streaming schema
-- Run this once in the Supabase SQL editor (or: psql "$DATABASE_URL" -f supabase/schema.sql).

create extension if not exists pgcrypto;

-- ---------------------------------------------------------------------------
-- Tables
-- ---------------------------------------------------------------------------
create table if not exists public.users (
    id uuid primary key default gen_random_uuid(),
    username text unique not null,
    password_hash text not null,
    role text default 'artist',
    artist_name text,
    bio text,
    avatar_url text,
    banner_url text,
    logo_url text,
    verified boolean default false,
    created_at timestamptz default now()
);

create table if not exists public.releases (
    id uuid primary key default gen_random_uuid(),
    artist_id uuid references public.users(id) on delete cascade,
    title text not null,
    release_type text default 'Single',
    cover_url text,
    animated_cover_url text,
    genre text,
    release_date text,
    status text default 'pending',
    admin_note text,
    created_at timestamptz default now()
);

create table if not exists public.tracks (
    id uuid primary key default gen_random_uuid(),
    release_id uuid references public.releases(id) on delete cascade,
    artist_id uuid references public.users(id) on delete cascade,
    track_number int default 1,
    title text not null,
    audio_url text not null,
    duration_ms bigint default 0,
    explicit boolean default false,
    play_count bigint default 0
);

create index if not exists releases_artist_idx on public.releases(artist_id);
create index if not exists releases_status_idx on public.releases(status);
create index if not exists tracks_release_idx on public.tracks(release_id);
create index if not exists tracks_artist_idx on public.tracks(artist_id);
create index if not exists users_username_idx on public.users(username);

-- ---------------------------------------------------------------------------
-- Row level security: permissive public/anon policies for the publishable key
-- ---------------------------------------------------------------------------
alter table public.users enable row level security;
alter table public.releases enable row level security;
alter table public.tracks enable row level security;

drop policy if exists "users_public_all" on public.users;
create policy "users_public_all" on public.users for all to anon, authenticated using (true) with check (true);

drop policy if exists "releases_public_all" on public.releases;
create policy "releases_public_all" on public.releases for all to anon, authenticated using (true) with check (true);

drop policy if exists "tracks_public_all" on public.tracks;
create policy "tracks_public_all" on public.tracks for all to anon, authenticated using (true) with check (true);

grant usage on schema public to anon, authenticated;
grant all on public.users, public.releases, public.tracks to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Play count increment helper (atomic, callable with the anon key)
-- ---------------------------------------------------------------------------
create or replace function public.increment_play_count(track_id uuid)
returns void
language sql
security definer
set search_path = public
as $$
    update public.tracks set play_count = coalesce(play_count, 0) + 1 where id = track_id;
$$;
grant execute on function public.increment_play_count(uuid) to anon, authenticated;

-- ---------------------------------------------------------------------------
-- Public storage buckets
-- ---------------------------------------------------------------------------
insert into storage.buckets (id, name, public) values
    ('avatars', 'avatars', true),
    ('banners', 'banners', true),
    ('logos', 'logos', true),
    ('covers', 'covers', true),
    ('audio', 'audio', true)
on conflict (id) do update set public = true;

drop policy if exists "headphone_storage_read" on storage.objects;
create policy "headphone_storage_read" on storage.objects
    for select to anon, authenticated
    using (bucket_id in ('avatars', 'banners', 'logos', 'covers', 'audio'));

drop policy if exists "headphone_storage_insert" on storage.objects;
create policy "headphone_storage_insert" on storage.objects
    for insert to anon, authenticated
    with check (bucket_id in ('avatars', 'banners', 'logos', 'covers', 'audio'));

drop policy if exists "headphone_storage_update" on storage.objects;
create policy "headphone_storage_update" on storage.objects
    for update to anon, authenticated
    using (bucket_id in ('avatars', 'banners', 'logos', 'covers', 'audio'))
    with check (bucket_id in ('avatars', 'banners', 'logos', 'covers', 'audio'));

drop policy if exists "headphone_storage_delete" on storage.objects;
create policy "headphone_storage_delete" on storage.objects
    for delete to anon, authenticated
    using (bucket_id in ('avatars', 'banners', 'logos', 'covers', 'audio'));

-- ---------------------------------------------------------------------------
-- Seed CVNT label admin account (username: CVNT, password: CVNT2026!)
-- The apps hash passwords as lowercase SHA-256 hex.
-- ---------------------------------------------------------------------------
insert into public.users (username, password_hash, role, artist_name, bio, verified)
values (
    'CVNT',
    '2207a471f48ec58a48d2113169d642b9256bdeea8ba2d703ef1d83a576f2462c',
    'cvnt_admin',
    'CVNT Records',
    'CVNT label administration',
    true
)
on conflict (username) do update
    set role = 'cvnt_admin',
        verified = true;
