-- =============================================================================
-- Flex Social Media App — Supabase PostgreSQL Schema & Row-Level Security
-- Run this script in your Supabase Dashboard -> SQL Editor
-- =============================================================================

create extension if not exists "pgcrypto";

-- 1. User Profiles & Privacy Settings
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  handle text unique not null,
  display_name text not null,
  bio text not null default '',
  avatar_url text,
  website text,
  is_verified boolean not null default false,
  phone_verified boolean not null default false,
  phone_e164 text,
  is_private boolean not null default false,
  -- Visibility controls requested in Settings: 'everyone' | 'followers' | 'only_me'
  following_visibility text not null default 'everyone'
    check (following_visibility in ('everyone', 'followers', 'only_me')),
  followers_visibility text not null default 'everyone'
    check (followers_visibility in ('everyone', 'followers', 'only_me')),
  likes_visibility text not null default 'everyone'
    check (likes_visibility in ('everyone', 'followers', 'only_me')),
  reply_visibility text not null default 'everyone'
    check (reply_visibility in ('everyone', 'following', 'mentioned')),
  mailchimp_opted_in boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 2. Posts / Threads (supports multi-part threads, quotes, replies, topics, media, polls)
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
  created_at timestamptz not null default now()
);

-- 3. Post Likes — STRICTLY ONE LIKE PER USER PER POST (including your own post!)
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

-- 9. Moderation Reports (posts or users)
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

-- Prevent duplicate reports by the same user for the same post
create unique index if not exists idx_unique_post_report
  on public.reports (reporter_id, target_post_id)
  where target_post_id is not null;

-- =============================================================================
-- Indexes for fast feeds
-- =============================================================================
create index if not exists idx_posts_created_at on public.posts (created_at desc);
create index if not exists idx_posts_parent_id on public.posts (parent_post_id);
create index if not exists idx_posts_author_id on public.posts (author_id);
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

-- Profiles: public read (UI respects privacy flags), owner update/insert
create policy "profiles_read" on public.profiles for select using (true);
create policy "profiles_insert_own" on public.profiles for insert with check (auth.uid() = id);
create policy "profiles_update_own" on public.profiles for update using (auth.uid() = id);

-- Posts: hide posts from blocked relationships, require auth to create/delete own
create policy "posts_read" on public.posts for select using (
  not exists (
    select 1 from public.blocked_users b
    where (b.blocker_id = auth.uid() and b.blocked_id = posts.author_id)
       or (b.blocker_id = posts.author_id and b.blocked_id = auth.uid())
  )
);
create policy "posts_insert_auth" on public.posts for insert with check (auth.uid() = author_id);
create policy "posts_delete_own" on public.posts for delete using (auth.uid() = author_id);

-- Likes: anyone can read counts (UI enforces likes_visibility), signed-in user inserts/deletes own (max 1 enforced by PK)
create policy "likes_read" on public.post_likes for select using (true);
create policy "likes_insert_own" on public.post_likes for insert with check (auth.uid() = user_id);
create policy "likes_delete_own" on public.post_likes for delete using (auth.uid() = user_id);

-- Reposts
create policy "reposts_read" on public.post_reposts for select using (true);
create policy "reposts_insert_own" on public.post_reposts for insert with check (auth.uid() = user_id);
create policy "reposts_delete_own" on public.post_reposts for delete using (auth.uid() = user_id);

-- Bookmarks (strictly private to owner)
create policy "bookmarks_own" on public.bookmarks for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Poll votes
create policy "poll_votes_read" on public.poll_votes for select using (true);
create policy "poll_votes_insert_own" on public.poll_votes for insert with check (auth.uid() = user_id);

-- Follows (UI + optional RPC enforce following_visibility & followers_visibility)
create policy "follows_read" on public.follows for select using (true);
create policy "follows_insert_own" on public.follows for insert with check (auth.uid() = follower_id);
create policy "follows_delete_own" on public.follows for delete using (auth.uid() = follower_id);

-- Blocked Users (strictly private to blocker)
create policy "blocks_own" on public.blocked_users for all using (auth.uid() = blocker_id) with check (auth.uid() = blocker_id);

-- Reports (reporter can submit and view their own reports)
create policy "reports_select_own" on public.reports for select using (auth.uid() = reporter_id);
create policy "reports_insert_own" on public.reports for insert with check (auth.uid() = reporter_id);

-- Helper RPC to safely expose likes count according to author's privacy setting
create or replace function public.can_view_likes(p_author_id uuid)
returns boolean
language sql stable security definer as $$
  select
    case
      when p_author_id = auth.uid() then true
      when (select likes_visibility from public.profiles where id = p_author_id) = 'everyone' then true
      when (select likes_visibility from public.profiles where id = p_author_id) = 'followers'
        then exists (select 1 from public.follows where follower_id = auth.uid() and following_id = p_author_id)
      else false
    end;
$$;
