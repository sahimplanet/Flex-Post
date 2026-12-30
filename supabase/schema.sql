-- =============================================================================
-- Flex Social Media App — Complete Supabase Schema, Triggers, Storage & RLS
-- Safe to re-run (idempotent) in Supabase Dashboard -> SQL Editor
-- =============================================================================

create extension if not exists "pgcrypto";

-- 1. User Profiles & Privacy Settings
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  handle text unique not null,
  display_name text not null,
  bio text not null default '',
  avatar_url text,
  banner_url text,
  website text,
  is_verified boolean not null default false,
  phone_verified boolean not null default false,
  phone_e164 text,
  is_private boolean not null default false,
  following_visibility text not null default 'everyone'
    check (following_visibility in ('everyone', 'followers', 'only_me')),
  followers_visibility text not null default 'everyone'
    check (followers_visibility in ('everyone', 'followers', 'only_me')),
  likes_visibility text not null default 'everyone'
    check (likes_visibility in ('everyone', 'followers', 'only_me')),
  reply_visibility text not null default 'everyone'
    check (reply_visibility in ('everyone', 'following', 'mentioned')),
  mailchimp_opted_in boolean not null default false,
  social_links jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- Ensure columns exist if upgrading from an earlier schema
alter table public.profiles add column if not exists banner_url text;
alter table public.profiles add column if not exists avatar_url text;
alter table public.profiles add column if not exists website text;
alter table public.profiles add column if not exists is_verified boolean not null default false;
alter table public.profiles add column if not exists phone_verified boolean not null default false;
alter table public.profiles add column if not exists phone_e164 text;
alter table public.profiles add column if not exists mailchimp_opted_in boolean not null default false;
alter table public.profiles add column if not exists social_links jsonb not null default '{}'::jsonb;
alter table public.profiles add column if not exists updated_at timestamptz not null default now();

-- 2. Posts (includes user_id, media_url, media_type, caption, song, created_at
--    plus backward-compatible author_id/content kept automatically in sync)
create table if not exists public.posts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid references public.profiles(id) on delete cascade,
  author_id uuid references public.profiles(id) on delete cascade,
  parent_post_id uuid references public.posts(id) on delete cascade,
  quoted_post_id uuid references public.posts(id) on delete set null,
  caption text not null default '',
  content text not null default '',
  song text,
  topic text,
  media_url text,
  media_type text check (media_type is null or media_type in ('image', 'video')),
  poll_question text,
  poll_options jsonb,
  likes_count int not null default 0,
  reposts_count int not null default 0,
  replies_count int not null default 0,
  created_at timestamptz not null default now()
);

alter table public.posts add column if not exists user_id uuid references public.profiles(id) on delete cascade;
alter table public.posts add column if not exists author_id uuid references public.profiles(id) on delete cascade;
alter table public.posts add column if not exists caption text not null default '';
alter table public.posts add column if not exists content text not null default '';
alter table public.posts add column if not exists song text;
alter table public.posts add column if not exists media_url text;
alter table public.posts add column if not exists media_type text;
alter table public.posts add column if not exists likes_count int not null default 0;
alter table public.posts add column if not exists reposts_count int not null default 0;
alter table public.posts add column if not exists replies_count int not null default 0;

-- Relax legacy NOT NULL / length checks if upgrading from an older schema
alter table public.posts alter column content drop not null;
alter table public.posts alter column author_id drop not null;
alter table public.posts alter column user_id drop not null;
alter table public.posts drop constraint if exists posts_content_check;
alter table public.posts drop constraint if exists posts_media_type_check;
alter table public.posts add constraint posts_media_type_check
  check (media_type is null or media_type in ('image', 'video'));

-- Clean up any existing rows that stored raw text, base64, data URIs, or local URIs
-- instead of a public http(s):// storage URL. If a legacy "media" column exists,
-- preserve valid public URLs by copying them to "media_url" before clearing bad rows.
do $$
begin
  if exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'posts' and column_name = 'media'
  ) then
    execute $sql$
      update public.posts
      set media_url = trim(media)
      where (media_url is null or trim(media_url) = '')
        and media is not null
        and trim(media) ~* '^https?://[^\s]+$'
    $sql$;
    execute $sql$
      update public.posts
      set media = null
      where media is not null
        and trim(media) !~* '^https?://[^\s]+$'
    $sql$;
    execute 'alter table public.posts drop constraint if exists posts_media_public_url_check';
    execute $sql$
      alter table public.posts add constraint posts_media_public_url_check
        check (media is null or trim(media) ~* '^https?://[^\s]+$')
    $sql$;
  end if;
end $$;

update public.posts
set
  user_id = coalesce(user_id, author_id),
  author_id = coalesce(author_id, user_id),
  caption = coalesce(nullif(caption, ''), content, ''),
  content = coalesce(nullif(content, ''), caption, ''),
  media_url = case
    when media_url is not null and trim(media_url) ~* '^https?://[^\s]+$' then trim(media_url)
    else null
  end;

update public.posts
set media_type = case
  when media_url is null then null
  when media_type in ('image', 'video') then media_type
  when media_url ~* '\.(mp4|mov|webm|3gp|m4v|mkv)(\?|$)' or media_url ilike '%/videos/%' then 'video'
  else 'image'
end;

-- Prevent non-URL text, base64 blobs, data: URIs, or local file/content URIs from ever being saved
alter table public.posts drop constraint if exists posts_media_url_public_url_check;
alter table public.posts add constraint posts_media_url_public_url_check
  check (media_url is null or trim(media_url) ~* '^https?://[^\s]+$');

create or replace function public.sync_posts_alias_columns()
returns trigger
language plpgsql as $$
begin
  if new.user_id is null then new.user_id := new.author_id; end if;
  if new.author_id is null then new.author_id := new.user_id; end if;
  if new.caption is null then new.caption := coalesce(new.content, ''); end if;
  if new.content is null or new.content = '' then new.content := coalesce(new.caption, ''); end if;
  if new.caption = '' and new.content <> '' then new.caption := new.content; end if;
  if new.media_url is not null then
    new.media_url := nullif(trim(new.media_url), '');
  end if;
  if new.media_url is null then
    new.media_type := null;
  elsif new.media_type is null then
    if new.media_url ~* '\.(mp4|mov|webm|3gp|m4v|mkv)(\?|$)' or new.media_url ilike '%/videos/%' then
      new.media_type := 'video';
    else
      new.media_type := 'image';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_posts_sync_aliases on public.posts;
create trigger trg_posts_sync_aliases
  before insert or update on public.posts
  for each row execute function public.sync_posts_alias_columns();

-- 3. Likes — STRICTLY ONE LIKE PER USER PER POST
create table if not exists public.likes (
  user_id uuid not null references public.profiles(id) on delete cascade,
  post_id uuid not null references public.posts(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, post_id)
);

-- Migrate any legacy rows from post_likes if that table exists
do $$
begin
  if exists (
    select 1 from information_schema.tables
    where table_schema = 'public' and table_name = 'post_likes'
  ) then
    insert into public.likes (user_id, post_id, created_at)
    select user_id, post_id, created_at from public.post_likes
    on conflict (user_id, post_id) do nothing;
  end if;
end $$;

-- 4. Stories — user_id, media_url, created_at (plus optional caption/color)
create table if not exists public.stories (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  media_url text,
  caption text not null default '',
  background_color_index int not null default 0,
  created_at timestamptz not null default now()
);

alter table public.stories add column if not exists user_id uuid references public.profiles(id) on delete cascade;
alter table public.stories add column if not exists media_url text;
alter table public.stories add column if not exists caption text not null default '';
alter table public.stories add column if not exists background_color_index int not null default 0;

update public.stories
set media_url = null
where media_url is not null and trim(media_url) !~* '^https?://[^\s]+$';

alter table public.stories drop constraint if exists stories_media_url_public_url_check;
alter table public.stories add constraint stories_media_url_public_url_check
  check (media_url is null or trim(media_url) ~* '^https?://[^\s]+$');

update public.profiles
set
  avatar_url = case when avatar_url is not null and trim(avatar_url) ~* '^https?://[^\s]+$' then trim(avatar_url) else null end,
  banner_url = case when banner_url is not null and trim(banner_url) ~* '^https?://[^\s]+$' then trim(banner_url) else null end;

alter table public.profiles drop constraint if exists profiles_avatar_url_public_url_check;
alter table public.profiles add constraint profiles_avatar_url_public_url_check
  check (avatar_url is null or trim(avatar_url) ~* '^https?://[^\s]+$');

alter table public.profiles drop constraint if exists profiles_banner_url_public_url_check;
alter table public.profiles add constraint profiles_banner_url_public_url_check
  check (banner_url is null or trim(banner_url) ~* '^https?://[^\s]+$');

-- 5. Reposts — strictly once per user per post
create table if not exists public.post_reposts (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 6. Bookmarks / Saved posts
create table if not exists public.bookmarks (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 7. Poll Votes — strictly one vote per user per poll
create table if not exists public.poll_votes (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  option_index int not null check (option_index >= 0),
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 8. Follows — zero automatic follows on sign-up
create table if not exists public.follows (
  follower_id uuid not null references public.profiles(id) on delete cascade,
  following_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (follower_id, following_id),
  check (follower_id <> following_id)
);

-- 9. Blocked Users — STRICTLY BLOCK ONCE per pair (blocker_id, blocked_id)
create table if not exists public.blocked_users (
  blocker_id uuid not null references public.profiles(id) on delete cascade,
  blocked_id uuid not null references public.profiles(id) on delete cascade,
  reason text,
  created_at timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);

-- 10. Moderation Reports
create table if not exists public.reports (
  id uuid primary key default gen_random_uuid(),
  reporter_id uuid not null references public.profiles(id) on delete cascade,
  target_user_id uuid not null references public.profiles(id) on delete cascade,
  target_post_id uuid references public.posts(id) on delete set null,
  reason text not null check (reason in (
    'Spam or scam',
    'Harassment or bullying',
    'Misinformation',
    'Hate speech',
    'Impersonation',
    'Inappropriate content'
  )),
  details text,
  status text not null default 'received' check (status in ('received', 'under_review', 'resolved')),
  created_at timestamptz not null default now()
);

create unique index if not exists idx_unique_post_report
  on public.reports (reporter_id, target_post_id)
  where target_post_id is not null;

-- =============================================================================
-- Auto-create profile row on every new sign-up (Email, Google, Phone)
-- Starts strictly with 0 followers and 0 following (no auto-follow rows).
-- =============================================================================
create or replace function public.handle_new_user()
returns trigger
language plpgsql security definer set search_path = public as $$
declare
  base_name text;
  base_handle text;
begin
  base_name := coalesce(
    nullif(trim(new.raw_user_meta_data->>'display_name'), ''),
    nullif(trim(new.raw_user_meta_data->>'full_name'), ''),
    nullif(trim(new.raw_user_meta_data->>'name'), ''),
    nullif(split_part(coalesce(new.email, ''), '@', 1), ''),
    'Flex Member'
  );
  base_handle := lower(regexp_replace(base_name, '[^a-zA-Z0-9_]', '', 'g'));
  if length(base_handle) < 3 then
    base_handle := 'flex_' || substr(replace(new.id::text, '-', ''), 1, 6);
  end if;
  if exists (select 1 from public.profiles where handle = base_handle) then
    base_handle := base_handle || '_' || substr(replace(new.id::text, '-', ''), 1, 4);
  end if;

  insert into public.profiles (id, handle, display_name, bio, phone_e164, phone_verified)
  values (
    new.id,
    base_handle,
    base_name,
    '',
    nullif(new.phone, ''),
    new.phone_confirmed_at is not null
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

insert into public.profiles (id, handle, display_name, bio)
select
  u.id,
  'flex_' || substr(replace(u.id::text, '-', ''), 1, 8),
  coalesce(
    nullif(trim(u.raw_user_meta_data->>'display_name'), ''),
    nullif(trim(u.raw_user_meta_data->>'full_name'), ''),
    nullif(split_part(coalesce(u.email, ''), '@', 1), ''),
    'Flex Member'
  ),
  ''
from auth.users u
where not exists (select 1 from public.profiles p where p.id = u.id)
on conflict (id) do nothing;

-- =============================================================================
-- Automatic Real-Time Counters (Likes, Reposts, Replies)
-- =============================================================================
create or replace function public.sync_likes_count()
returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (tg_op = 'INSERT') then
    update public.posts set likes_count = (
      select count(*) from public.likes where post_id = new.post_id
    ) where id = new.post_id;
    return new;
  elsif (tg_op = 'DELETE') then
    update public.posts set likes_count = (
      select count(*) from public.likes where post_id = old.post_id
    ) where id = old.post_id;
    return old;
  end if;
  return null;
end;
$$;

drop trigger if exists trg_likes_count on public.likes;
create trigger trg_likes_count
  after insert or delete on public.likes
  for each row execute function public.sync_likes_count();

create or replace function public.sync_post_reposts_count()
returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (tg_op = 'INSERT') then
    update public.posts set reposts_count = (
      select count(*) from public.post_reposts where post_id = new.post_id
    ) where id = new.post_id;
    return new;
  elsif (tg_op = 'DELETE') then
    update public.posts set reposts_count = (
      select count(*) from public.post_reposts where post_id = old.post_id
    ) where id = old.post_id;
    return old;
  end if;
  return null;
end;
$$;

drop trigger if exists trg_post_reposts_count on public.post_reposts;
create trigger trg_post_reposts_count
  after insert or delete on public.post_reposts
  for each row execute function public.sync_post_reposts_count();

create or replace function public.sync_post_replies_count()
returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (tg_op = 'INSERT' and new.parent_post_id is not null) then
    update public.posts set replies_count = (
      select count(*) from public.posts where parent_post_id = new.parent_post_id
    ) where id = new.parent_post_id;
  elsif (tg_op = 'DELETE' and old.parent_post_id is not null) then
    update public.posts set replies_count = (
      select count(*) from public.posts where parent_post_id = old.parent_post_id
    ) where id = old.parent_post_id;
  end if;
  return null;
end;
$$;

drop trigger if exists trg_post_replies_count on public.posts;
create trigger trg_post_replies_count
  after insert or delete on public.posts
  for each row execute function public.sync_post_replies_count();

update public.posts p set
  likes_count = (select count(*) from public.likes l where l.post_id = p.id),
  reposts_count = (select count(*) from public.post_reposts r where r.post_id = p.id),
  replies_count = (select count(*) from public.posts c where c.parent_post_id = p.id);

-- =============================================================================
-- Performance Indexes
-- =============================================================================
create index if not exists idx_posts_created_at on public.posts (created_at desc);
create index if not exists idx_posts_parent_id on public.posts (parent_post_id);
create index if not exists idx_posts_user_id on public.posts (user_id);
create index if not exists idx_likes_post_id on public.likes (post_id);
create index if not exists idx_likes_user_id on public.likes (user_id);
create index if not exists idx_stories_user_id on public.stories (user_id, created_at desc);
create index if not exists idx_follows_follower on public.follows (follower_id);
create index if not exists idx_follows_following on public.follows (following_id);
create index if not exists idx_blocked_blocker on public.blocked_users (blocker_id);

-- =============================================================================
-- Row-Level Security (RLS)
-- =============================================================================
alter table public.profiles enable row level security;
alter table public.posts enable row level security;
alter table public.likes enable row level security;
alter table public.stories enable row level security;
alter table public.post_reposts enable row level security;
alter table public.bookmarks enable row level security;
alter table public.poll_votes enable row level security;
alter table public.follows enable row level security;
alter table public.blocked_users enable row level security;
alter table public.reports enable row level security;

-- Profiles: public read, own write
drop policy if exists "profiles_read" on public.profiles;
drop policy if exists "profiles_insert_own" on public.profiles;
drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_read" on public.profiles for select using (true);
create policy "profiles_insert_own" on public.profiles for insert with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles for update using (auth.uid() = id);

-- Posts: anyone can select; logged-in users insert/delete where user_id = auth.uid()
drop policy if exists "posts_read" on public.posts;
drop policy if exists "posts_insert_auth" on public.posts;
drop policy if exists "posts_delete_own" on public.posts;
create policy "posts_read" on public.posts for select using (true);
create policy "posts_insert_auth" on public.posts for insert
  with check (auth.uid() = coalesce(user_id, author_id));
create policy "posts_delete_own" on public.posts for delete
  using (auth.uid() = coalesce(user_id, author_id));

-- Likes: anyone can select; logged-in users insert/delete their own likes
drop policy if exists "likes_read" on public.likes;
drop policy if exists "likes_insert_own" on public.likes;
drop policy if exists "likes_delete_own" on public.likes;
create policy "likes_read" on public.likes for select using (true);
create policy "likes_insert_own" on public.likes for insert with check (auth.uid() = user_id);
create policy "likes_delete_own" on public.likes for delete using (auth.uid() = user_id);

-- Stories: anyone can select; logged-in users insert/delete their own stories
drop policy if exists "stories_read" on public.stories;
drop policy if exists "stories_insert_own" on public.stories;
drop policy if exists "stories_delete_own" on public.stories;
create policy "stories_read" on public.stories for select using (true);
create policy "stories_insert_own" on public.stories for insert with check (auth.uid() = user_id);
create policy "stories_delete_own" on public.stories for delete using (auth.uid() = user_id);

-- Reposts
drop policy if exists "reposts_read" on public.post_reposts;
drop policy if exists "reposts_insert_own" on public.post_reposts;
drop policy if exists "reposts_delete_own" on public.post_reposts;
create policy "reposts_read" on public.post_reposts for select using (true);
create policy "reposts_insert_own" on public.post_reposts for insert with check (auth.uid() = user_id);
create policy "reposts_delete_own" on public.post_reposts for delete using (auth.uid() = user_id);

-- Bookmarks
drop policy if exists "bookmarks_own" on public.bookmarks;
create policy "bookmarks_own" on public.bookmarks for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Poll votes
drop policy if exists "poll_votes_read" on public.poll_votes;
drop policy if exists "poll_votes_insert_own" on public.poll_votes;
create policy "poll_votes_read" on public.poll_votes for select using (true);
create policy "poll_votes_insert_own" on public.poll_votes for insert with check (auth.uid() = user_id);

-- Follows: anyone can select; logged-in users insert/delete their own follows
drop policy if exists "follows_read" on public.follows;
drop policy if exists "follows_insert_own" on public.follows;
drop policy if exists "follows_delete_own" on public.follows;
create policy "follows_read" on public.follows for select using (true);
create policy "follows_insert_own" on public.follows for insert with check (auth.uid() = follower_id);
create policy "follows_delete_own" on public.follows for delete using (auth.uid() = follower_id);

-- Blocks
drop policy if exists "blocks_own" on public.blocked_users;
create policy "blocks_own" on public.blocked_users for all using (auth.uid() = blocker_id) with check (auth.uid() = blocker_id);

-- Reports
drop policy if exists "reports_select_own" on public.reports;
drop policy if exists "reports_insert_own" on public.reports;
create policy "reports_select_own" on public.reports for select using (auth.uid() = reporter_id);
create policy "reports_insert_own" on public.reports for insert with check (auth.uid() = reporter_id);

-- =============================================================================
-- Storage Bucket "media" (public read, authenticated upload)
-- =============================================================================
insert into storage.buckets (id, name, public)
values ('media', 'media', true)
on conflict (id) do update set public = true;

drop policy if exists "media_public_read" on storage.objects;
create policy "media_public_read" on storage.objects
  for select using (bucket_id = 'media');

drop policy if exists "media_auth_insert" on storage.objects;
create policy "media_auth_insert" on storage.objects
  for insert with check (
    bucket_id = 'media'
    and auth.role() = 'authenticated'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

drop policy if exists "media_auth_update" on storage.objects;
create policy "media_auth_update" on storage.objects
  for update using (
    bucket_id = 'media'
    and auth.uid()::text = (storage.foldername(name))[1]
  );

drop policy if exists "media_auth_delete" on storage.objects;
create policy "media_auth_delete" on storage.objects
  for delete using (
    bucket_id = 'media'
    and auth.uid()::text = (storage.foldername(name))[1]
  );

-- Helper RPC to safely expose likes count according to author's privacy setting
create or replace function public.can_view_likes(p_author_id uuid)
returns boolean
language sql stable security definer set search_path = public as $$
  select
    case
      when p_author_id = auth.uid() then true
      when (select likes_visibility from public.profiles where id = p_author_id) = 'everyone' then true
      when (select likes_visibility from public.profiles where id = p_author_id) = 'followers'
        then exists (select 1 from public.follows where follower_id = auth.uid() and following_id = p_author_id)
      else false
    end;
$$;
