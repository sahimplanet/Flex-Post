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

-- 2. Posts / Threads (with denormalized live counters updated by triggers)
create table if not exists public.posts (
  id uuid primary key default gen_random_uuid(),
  author_id uuid not null references public.profiles(id) on delete cascade,
  parent_post_id uuid references public.posts(id) on delete cascade,
  quoted_post_id uuid references public.posts(id) on delete set null,
  content text not null check (char_length(content) between 1 and 500),
  topic text,
  media_url text,
  poll_question text,
  poll_options jsonb,
  likes_count int not null default 0,
  reposts_count int not null default 0,
  replies_count int not null default 0,
  created_at timestamptz not null default now()
);

alter table public.posts add column if not exists likes_count int not null default 0;
alter table public.posts add column if not exists reposts_count int not null default 0;
alter table public.posts add column if not exists replies_count int not null default 0;
alter table public.posts add column if not exists media_url text;

-- 3. Post Likes — STRICTLY ONE LIKE PER USER PER POST (including your own post)
create table if not exists public.post_likes (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 4. Reposts — strictly once per user per post
create table if not exists public.post_reposts (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 5. Bookmarks / Saved posts
create table if not exists public.bookmarks (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 6. Poll Votes — strictly one vote per user per poll
create table if not exists public.poll_votes (
  post_id uuid not null references public.posts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  option_index int not null check (option_index >= 0),
  created_at timestamptz not null default now(),
  primary key (post_id, user_id)
);

-- 7. Follows
create table if not exists public.follows (
  follower_id uuid not null references public.profiles(id) on delete cascade,
  following_id uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (follower_id, following_id),
  check (follower_id <> following_id)
);

-- 8. Blocked Users — STRICTLY BLOCK ONCE per pair (blocker_id, blocked_id)
create table if not exists public.blocked_users (
  blocker_id uuid not null references public.profiles(id) on delete cascade,
  blocked_id uuid not null references public.profiles(id) on delete cascade,
  reason text,
  created_at timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);

-- 9. Moderation Reports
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
-- Prevents foreign-key errors when posting, liking, or saving profile edits!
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
  -- Avoid handle collision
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

-- Backfill profiles for any existing auth users who don't have one yet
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
-- Ensures likes from you AND other users are always counted accurately!
-- =============================================================================
create or replace function public.sync_post_likes_count()
returns trigger
language plpgsql security definer set search_path = public as $$
begin
  if (tg_op = 'INSERT') then
    update public.posts set likes_count = (
      select count(*) from public.post_likes where post_id = new.post_id
    ) where id = new.post_id;
    return new;
  elsif (tg_op = 'DELETE') then
    update public.posts set likes_count = (
      select count(*) from public.post_likes where post_id = old.post_id
    ) where id = old.post_id;
    return old;
  end if;
  return null;
end;
$$;

drop trigger if exists trg_post_likes_count on public.post_likes;
create trigger trg_post_likes_count
  after insert or delete on public.post_likes
  for each row execute function public.sync_post_likes_count();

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

-- Recalculate any existing post counts
update public.posts p set
  likes_count = (select count(*) from public.post_likes l where l.post_id = p.id),
  reposts_count = (select count(*) from public.post_reposts r where r.post_id = p.id),
  replies_count = (select count(*) from public.posts c where c.parent_post_id = p.id);

-- =============================================================================
-- Performance Indexes
-- =============================================================================
create index if not exists idx_posts_created_at on public.posts (created_at desc);
create index if not exists idx_posts_parent_id on public.posts (parent_post_id);
create index if not exists idx_posts_author_id on public.posts (author_id);
create index if not exists idx_post_likes_user on public.post_likes (user_id);
create index if not exists idx_follows_following on public.follows (following_id);
create index if not exists idx_blocked_blocker on public.blocked_users (blocker_id);

-- =============================================================================
-- Row-Level Security (RLS)
-- =============================================================================
alter table public.profiles enable row level security;
alter table public.posts enable row level security;
alter table public.post_likes enable row level security;
alter table public.post_reposts enable row level security;
alter table public.bookmarks enable row level security;
alter table public.poll_votes enable row level security;
alter table public.follows enable row level security;
alter table public.blocked_users enable row level security;
alter table public.reports enable row level security;

drop policy if exists "profiles_read" on public.profiles;
drop policy if exists "profiles_insert_own" on public.profiles;
drop policy if exists "profiles_update_own" on public.profiles;
create policy "profiles_read" on public.profiles for select using (true);
create policy "profiles_insert_own" on public.profiles for insert with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles for update using (auth.uid() = id);

drop policy if exists "posts_read" on public.posts;
drop policy if exists "posts_insert_auth" on public.posts;
drop policy if exists "posts_delete_own" on public.posts;
create policy "posts_read" on public.posts for select using (
  not exists (
    select 1 from public.blocked_users b
    where (b.blocker_id = auth.uid() and b.blocked_id = posts.author_id)
       or (b.blocker_id = posts.author_id and b.blocked_id = auth.uid())
  )
);
create policy "posts_insert_auth" on public.posts for insert with check (auth.uid() = author_id);
create policy "posts_delete_own" on public.posts for delete using (auth.uid() = author_id);

drop policy if exists "likes_read" on public.post_likes;
drop policy if exists "likes_insert_own" on public.post_likes;
drop policy if exists "likes_delete_own" on public.post_likes;
create policy "likes_read" on public.post_likes for select using (true);
create policy "likes_insert_own" on public.post_likes for insert with check (auth.uid() = user_id);
create policy "likes_delete_own" on public.post_likes for delete using (auth.uid() = user_id);

drop policy if exists "reposts_read" on public.post_reposts;
drop policy if exists "reposts_insert_own" on public.post_reposts;
drop policy if exists "reposts_delete_own" on public.post_reposts;
create policy "reposts_read" on public.post_reposts for select using (true);
create policy "reposts_insert_own" on public.post_reposts for insert with check (auth.uid() = user_id);
create policy "reposts_delete_own" on public.post_reposts for delete using (auth.uid() = user_id);

drop policy if exists "bookmarks_own" on public.bookmarks;
create policy "bookmarks_own" on public.bookmarks for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "poll_votes_read" on public.poll_votes;
drop policy if exists "poll_votes_insert_own" on public.poll_votes;
create policy "poll_votes_read" on public.poll_votes for select using (true);
create policy "poll_votes_insert_own" on public.poll_votes for insert with check (auth.uid() = user_id);

drop policy if exists "follows_read" on public.follows;
drop policy if exists "follows_insert_own" on public.follows;
drop policy if exists "follows_delete_own" on public.follows;
create policy "follows_read" on public.follows for select using (true);
create policy "follows_insert_own" on public.follows for insert with check (auth.uid() = follower_id);
create policy "follows_delete_own" on public.follows for delete using (auth.uid() = follower_id);

drop policy if exists "blocks_own" on public.blocked_users;
create policy "blocks_own" on public.blocked_users for all using (auth.uid() = blocker_id) with check (auth.uid() = blocker_id);

drop policy if exists "reports_select_own" on public.reports;
drop policy if exists "reports_insert_own" on public.reports;
create policy "reports_select_own" on public.reports for select using (auth.uid() = reporter_id);
create policy "reports_insert_own" on public.reports for insert with check (auth.uid() = reporter_id);

-- =============================================================================
-- Storage Buckets for Persistent Profile Photos, Banners & Post Media
-- =============================================================================
insert into storage.buckets (id, name, public)
values ('avatars', 'avatars', true)
on conflict (id) do update set public = true;

insert into storage.buckets (id, name, public)
values ('banners', 'banners', true)
on conflict (id) do update set public = true;

insert into storage.buckets (id, name, public)
values ('post-media', 'post-media', true)
on conflict (id) do update set public = true;

drop policy if exists "flex_media_public_read" on storage.objects;
create policy "flex_media_public_read" on storage.objects
  for select using (bucket_id in ('avatars', 'banners', 'post-media'));

drop policy if exists "flex_media_auth_insert" on storage.objects;
create policy "flex_media_auth_insert" on storage.objects
  for insert with check (
    bucket_id in ('avatars', 'banners', 'post-media')
    and auth.role() = 'authenticated'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

drop policy if exists "flex_media_auth_update" on storage.objects;
create policy "flex_media_auth_update" on storage.objects
  for update using (
    bucket_id in ('avatars', 'banners', 'post-media')
    and auth.uid()::text = (storage.foldername(name))[1]
  );

drop policy if exists "flex_media_auth_delete" on storage.objects;
create policy "flex_media_auth_delete" on storage.objects
  for delete using (
    bucket_id in ('avatars', 'banners', 'post-media')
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
