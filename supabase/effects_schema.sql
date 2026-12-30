-- =============================================================================
-- Flex Effects — Monetization System Schema, Strict RLS & Atomic ACID RPCs
-- Run in Supabase Dashboard -> SQL Editor AFTER /supabase/schema.sql
-- Safe to re-run (idempotent). All monetary values are integer USD cents.
-- =============================================================================

create extension if not exists "pgcrypto";

-- -----------------------------------------------------------------------------
-- A. Configuration, Compliance & Admin
-- -----------------------------------------------------------------------------

create table if not exists public.effects_config (
  id int primary key check (id = 1),
  platform_fee_bps int not null default 1000 check (platform_fee_bps between 0 and 5000),
  wrap_price_cents bigint not null default 224 check (wrap_price_cents > 0),
  curly_flower_cents bigint not null default 1 check (curly_flower_cents > 0),
  curly_toy_gun_cents bigint not null default 10 check (curly_toy_gun_cents > 0),
  curly_lion_cents bigint not null default 102 check (curly_lion_cents > 0),
  balloon_price_cents bigint not null default 5 check (balloon_price_cents > 0),
  candle_price_cents bigint not null default 10 check (candle_price_cents > 0),
  spotlight_price_cents bigint not null default 199 check (spotlight_price_cents > 0),
  default_daily_limit_cents bigint not null default 2500 check (default_daily_limit_cents >= 100),
  min_topup_cents bigint not null default 100 check (min_topup_cents >= 50),
  max_topup_cents bigint not null default 50000 check (max_topup_cents >= min_topup_cents),
  min_withdrawal_cents bigint not null default 500 check (min_withdrawal_cents >= 100),
  wrap_ttl_hours int not null default 24 check (wrap_ttl_hours between 1 and 168),
  spotlight_ttl_minutes int not null default 60 check (spotlight_ttl_minutes between 15 and 1440),
  updated_at timestamptz not null default now()
);

insert into public.effects_config (id) values (1) on conflict (id) do nothing;

create table if not exists public.user_monetization_settings (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  is_enabled boolean not null default false,
  birth_date date,
  terms_accepted_at timestamptz,
  terms_version text,
  wrapped_enabled boolean not null default false,
  curly_enabled boolean not null default false,
  balloons_enabled boolean not null default false,
  goal_enabled boolean not null default false,
  candles_enabled boolean not null default false,
  spotlight_enabled boolean not null default false,
  default_curly_item_code text check (default_curly_item_code in ('flower', 'toy_gun', 'lion')),
  daily_spend_limit_cents bigint not null default 2500 check (daily_spend_limit_cents between 100 and 100000),
  confirmed_effects text[] not null default '{}',
  is_admin boolean not null default false,
  is_frozen boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.post_effect_settings (
  post_id uuid primary key references public.posts(id) on delete cascade,
  curly_accepted boolean not null default false,
  blocked_effects text[] not null default '{}',
  updated_at timestamptz not null default now()
);

-- -----------------------------------------------------------------------------
-- B. Wallet, Immutable Double-Entry Ledger & Payment Intents
-- -----------------------------------------------------------------------------

create table if not exists public.wallets (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  available_cents bigint not null default 0 check (available_cents >= 0),
  pending_cents bigint not null default 0 check (pending_cents >= 0),
  lifetime_earned_cents bigint not null default 0 check (lifetime_earned_cents >= 0),
  lifetime_spent_cents bigint not null default 0 check (lifetime_spent_cents >= 0),
  updated_at timestamptz not null default now()
);

create table if not exists public.wallet_transactions (
  id uuid primary key default gen_random_uuid(),
  idempotency_key text unique not null,
  wallet_user_id uuid not null references public.profiles(id) on delete cascade,
  counterparty_user_id uuid references public.profiles(id) on delete set null,
  tx_type text not null check (
    tx_type in ('topup', 'withdrawal', 'effect_debit', 'effect_credit', 'platform_fee', 'refund', 'reversal')
  ),
  effect_type text,
  post_id uuid references public.posts(id) on delete set null,
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  balance_after_cents bigint not null check (balance_after_cents >= 0),
  status text not null check (status in ('pending', 'completed', 'failed', 'refunded', 'reversed')),
  provider text not null check (provider in ('wallet', 'stripe', 'mpesa', 'paystack')),
  provider_ref text,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists idx_wallet_tx_user_created on public.wallet_transactions (wallet_user_id, created_at desc);

create table if not exists public.payment_intents (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  direction text not null check (direction in ('topup', 'withdrawal')),
  provider text not null check (provider in ('stripe', 'mpesa', 'paystack')),
  amount_cents bigint not null check (amount_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  status text not null check (status in ('initiated', 'awaiting_webhook', 'succeeded', 'failed', 'refunded')),
  provider_intent_id text unique,
  idempotency_key text unique not null,
  destination_masked text,
  failure_reason text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_payment_intents_user_created on public.payment_intents (user_id, created_at desc);
create index if not exists idx_payment_intents_status on public.payment_intents (status) where status in ('initiated', 'awaiting_webhook');

create table if not exists public.daily_spend_counters (
  user_id uuid not null references public.profiles(id) on delete cascade,
  spend_date date not null default current_date,
  curly_spent_cents bigint not null default 0 check (curly_spent_cents >= 0),
  total_spent_cents bigint not null default 0 check (total_spent_cents >= 0),
  primary key (user_id, spend_date)
);

-- -----------------------------------------------------------------------------
-- C. Effect-Specific Tables (Prepared for One-by-One Rollout)
-- -----------------------------------------------------------------------------

create table if not exists public.post_wraps (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  current_holder_id uuid not null references public.profiles(id) on delete cascade,
  original_wrapper_id uuid not null references public.profiles(id) on delete cascade,
  price_cents bigint not null default 224 check (price_cents > 0),
  wrap_count int not null default 1 check (wrap_count >= 1),
  version int not null default 1 check (version >= 1),
  status text not null default 'active' check (status in ('active', 'expired', 'removed_by_owner', 'removed_by_admin')),
  expires_at timestamptz not null default (now() + interval '24 hours'),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create unique index if not exists idx_post_wraps_single_active on public.post_wraps (post_id) where status = 'active';

create table if not exists public.post_wrap_events (
  id uuid primary key default gen_random_uuid(),
  wrap_id uuid not null references public.post_wraps(id) on delete cascade,
  payer_id uuid references public.profiles(id) on delete set null,
  recipient_id uuid references public.profiles(id) on delete set null,
  action text not null check (action in ('wrap', 'unwrap', 'expire', 'owner_remove', 'admin_remove')),
  gross_cents bigint not null default 0 check (gross_cents >= 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.curly_gifts (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  sender_id uuid not null references public.profiles(id) on delete cascade,
  recipient_id uuid not null references public.profiles(id) on delete cascade,
  item_code text not null check (item_code in ('flower', 'toy_gun', 'lion')),
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  status text not null default 'pending_undo' check (status in ('pending_undo', 'completed', 'undone', 'refunded')),
  undo_expires_at timestamptz not null default (now() + interval '5 seconds'),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.post_balloons (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  sender_id uuid not null references public.profiles(id) on delete cascade,
  message text not null check (char_length(message) <= 60),
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  status text not null default 'active' check (status in ('active', 'popped_by_owner', 'removed_by_admin')),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.gift_goals (
  id uuid primary key default gen_random_uuid(),
  post_id uuid unique not null references public.posts(id) on delete cascade,
  owner_id uuid not null references public.profiles(id) on delete cascade,
  title text not null check (char_length(title) between 2 and 80),
  purpose text not null check (char_length(purpose) between 2 and 200),
  target_cents bigint not null check (target_cents > 0),
  raised_cents bigint not null default 0 check (raised_cents >= 0),
  status text not null default 'active' check (status in ('active', 'completed', 'closed')),
  completed_at timestamptz,
  created_at timestamptz not null default now()
);

create table if not exists public.gift_goal_contributions (
  id uuid primary key default gen_random_uuid(),
  goal_id uuid not null references public.gift_goals(id) on delete cascade,
  contributor_id uuid not null references public.profiles(id) on delete cascade,
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.post_candles (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  lighter_id uuid not null references public.profiles(id) on delete cascade,
  display_name_snapshot text not null,
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  net_cents bigint not null default 0 check (net_cents >= 0),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

create table if not exists public.post_spotlights (
  id uuid primary key default gen_random_uuid(),
  post_id uuid not null references public.posts(id) on delete cascade,
  owner_id uuid not null references public.profiles(id) on delete cascade,
  gross_cents bigint not null check (gross_cents > 0),
  fee_cents bigint not null default 0 check (fee_cents >= 0),
  starts_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '1 hour'),
  status text not null default 'active' check (status in ('active', 'expired', 'removed')),
  ledger_tx_id uuid references public.wallet_transactions(id) on delete set null,
  created_at timestamptz not null default now()
);

-- -----------------------------------------------------------------------------
-- D. Safety, Fraud Alerts, Rate Limiting & Effect Reports
-- -----------------------------------------------------------------------------

create table if not exists public.effect_reports (
  id uuid primary key default gen_random_uuid(),
  reporter_id uuid not null references public.profiles(id) on delete cascade,
  effect_type text not null,
  effect_record_id uuid,
  post_id uuid references public.posts(id) on delete set null,
  reason text not null,
  details text not null default '',
  status text not null default 'open' check (status in ('open', 'reviewing', 'resolved', 'dismissed')),
  created_at timestamptz not null default now()
);

create table if not exists public.fraud_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  counterparty_id uuid references public.profiles(id) on delete set null,
  rule_code text not null check (
    rule_code in ('self_payment', 'velocity_limit', 'duplicate_tx', 'unusual_refund_rate')
  ),
  severity text not null default 'medium' check (severity in ('low', 'medium', 'high')),
  payload jsonb not null default '{}'::jsonb,
  resolved boolean not null default false,
  created_at timestamptz not null default now()
);

create table if not exists public.rate_limit_buckets (
  user_id uuid not null references public.profiles(id) on delete cascade,
  action text not null,
  window_start timestamptz not null,
  hit_count int not null default 1 check (hit_count >= 1),
  primary key (user_id, action, window_start)
);

-- -----------------------------------------------------------------------------
-- E. Strict Row Level Security (Read-Own; Direct Financial Writes Denied)
-- -----------------------------------------------------------------------------

alter table public.effects_config enable row level security;
alter table public.user_monetization_settings enable row level security;
alter table public.post_effect_settings enable row level security;
alter table public.wallets enable row level security;
alter table public.wallet_transactions enable row level security;
alter table public.payment_intents enable row level security;
alter table public.daily_spend_counters enable row level security;
alter table public.post_wraps enable row level security;
alter table public.post_wrap_events enable row level security;
alter table public.curly_gifts enable row level security;
alter table public.post_balloons enable row level security;
alter table public.gift_goals enable row level security;
alter table public.gift_goal_contributions enable row level security;
alter table public.post_candles enable row level security;
alter table public.post_spotlights enable row level security;
alter table public.effect_reports enable row level security;
alter table public.fraud_events enable row level security;
alter table public.rate_limit_buckets enable row level security;

-- Helper: admin check
create or replace function public.fx_is_admin(p_uid uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select coalesce((select is_admin from public.user_monetization_settings where user_id = p_uid), false);
$$;

drop policy if exists "effects_config_read_all" on public.effects_config;
create policy "effects_config_read_all" on public.effects_config for select using (true);

drop policy if exists "monetization_settings_read_own_or_admin" on public.user_monetization_settings;
create policy "monetization_settings_read_own_or_admin" on public.user_monetization_settings
  for select using (auth.uid() = user_id or public.fx_is_admin(auth.uid()));

drop policy if exists "post_effect_settings_read_all" on public.post_effect_settings;
create policy "post_effect_settings_read_all" on public.post_effect_settings for select using (true);

drop policy if exists "wallets_read_own_or_admin" on public.wallets;
create policy "wallets_read_own_or_admin" on public.wallets
  for select using (auth.uid() = user_id or public.fx_is_admin(auth.uid()));

drop policy if exists "wallet_tx_read_own_or_admin" on public.wallet_transactions;
create policy "wallet_tx_read_own_or_admin" on public.wallet_transactions
  for select using (auth.uid() = wallet_user_id or public.fx_is_admin(auth.uid()));

drop policy if exists "payment_intents_read_own_or_admin" on public.payment_intents;
create policy "payment_intents_read_own_or_admin" on public.payment_intents
  for select using (auth.uid() = user_id or public.fx_is_admin(auth.uid()));

drop policy if exists "daily_spend_read_own" on public.daily_spend_counters;
create policy "daily_spend_read_own" on public.daily_spend_counters
  for select using (auth.uid() = user_id);

drop policy if exists "post_wraps_read_all" on public.post_wraps;
create policy "post_wraps_read_all" on public.post_wraps for select using (true);

drop policy if exists "post_balloons_read_all" on public.post_balloons;
create policy "post_balloons_read_all" on public.post_balloons for select using (true);

drop policy if exists "gift_goals_read_all" on public.gift_goals;
create policy "gift_goals_read_all" on public.gift_goals for select using (true);

drop policy if exists "post_candles_read_all" on public.post_candles;
create policy "post_candles_read_all" on public.post_candles for select using (true);

drop policy if exists "post_spotlights_read_all" on public.post_spotlights;
create policy "post_spotlights_read_all" on public.post_spotlights for select using (true);

drop policy if exists "effect_reports_read_own_or_admin" on public.effect_reports;
create policy "effect_reports_read_own_or_admin" on public.effect_reports
  for select using (auth.uid() = reporter_id or public.fx_is_admin(auth.uid()));

drop policy if exists "fraud_events_admin_only" on public.fraud_events;
create policy "fraud_events_admin_only" on public.fraud_events
  for select using (public.fx_is_admin(auth.uid()));

-- -----------------------------------------------------------------------------
-- F. Atomic ACID Server-Side RPCs (Invoked by Edge Functions via service_role)
-- -----------------------------------------------------------------------------

create or replace function public.fx_check_rate_limit(
  p_user_id uuid,
  p_action text,
  p_max_hits int,
  p_window_seconds int
) returns boolean
language plpgsql security definer set search_path = public as $$
declare
  v_window_start timestamptz;
  v_hits int;
begin
  v_window_start := to_timestamp(floor(extract(epoch from now()) / p_window_seconds) * p_window_seconds);
  insert into public.rate_limit_buckets (user_id, action, window_start, hit_count)
  values (p_user_id, p_action, v_window_start, 1)
  on conflict (user_id, action, window_start)
  do update set hit_count = public.rate_limit_buckets.hit_count + 1
  returning hit_count into v_hits;
  return v_hits <= p_max_hits;
end;
$$;

create or replace function public.fx_enable_monetization(
  p_user_id uuid,
  p_birth_date date,
  p_terms_version text
) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_verified boolean;
begin
  select (is_verified or phone_verified) into v_verified from public.profiles where id = p_user_id;
  if not coalesce(v_verified, false) then
    raise exception 'ACCOUNT_NOT_VERIFIED';
  end if;
  if p_birth_date is null or p_birth_date > (current_date - interval '18 years')::date then
    raise exception 'UNDER_18_NOT_ELIGIBLE';
  end if;
  if p_terms_version is null or length(trim(p_terms_version)) = 0 then
    raise exception 'TERMS_REQUIRED';
  end if;

  insert into public.user_monetization_settings (
    user_id, is_enabled, birth_date, terms_accepted_at, terms_version, updated_at
  )
  values (p_user_id, true, p_birth_date, now(), p_terms_version, now())
  on conflict (user_id) do update
  set is_enabled = true,
      birth_date = p_birth_date,
      terms_accepted_at = now(),
      terms_version = p_terms_version,
      updated_at = now();

  insert into public.wallets (user_id) values (p_user_id) on conflict (user_id) do nothing;
end;
$$;

create or replace function public.fx_record_wallet_topup_succeeded(
  p_provider_intent_id text,
  p_provider_ref text,
  p_gross_cents bigint,
  p_fee_cents bigint
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_intent public.payment_intents%rowtype;
  v_net_cents bigint;
  v_new_balance bigint;
  v_tx_id uuid;
begin
  select * into v_intent
  from public.payment_intents
  where provider_intent_id = p_provider_intent_id
  for update;

  if not found then
    raise exception 'PAYMENT_INTENT_NOT_FOUND';
  end if;

  if v_intent.status = 'succeeded' then
    select id into v_tx_id from public.wallet_transactions
    where idempotency_key = 'topup:' || v_intent.idempotency_key limit 1;
    return v_tx_id;
  end if;

  if v_intent.direction <> 'topup' or p_gross_cents <= 0 or p_fee_cents < 0 or p_fee_cents > p_gross_cents then
    raise exception 'INVALID_TOPUP_AMOUNT';
  end if;

  v_net_cents := p_gross_cents - p_fee_cents;

  insert into public.wallets (user_id) values (v_intent.user_id) on conflict (user_id) do nothing;

  update public.wallets
  set available_cents = available_cents + v_net_cents,
      updated_at = now()
  where user_id = v_intent.user_id
  returning available_cents into v_new_balance;

  insert into public.wallet_transactions (
    idempotency_key, wallet_user_id, tx_type, gross_cents, fee_cents, net_cents,
    balance_after_cents, status, provider, provider_ref, metadata
  ) values (
    'topup:' || v_intent.idempotency_key, v_intent.user_id, 'topup', p_gross_cents, p_fee_cents, v_net_cents,
    v_new_balance, 'completed', v_intent.provider, p_provider_ref, jsonb_build_object('intent_id', v_intent.id)
  ) returning id into v_tx_id;

  update public.payment_intents
  set status = 'succeeded', fee_cents = p_fee_cents, updated_at = now()
  where id = v_intent.id;

  return v_tx_id;
end;
$$;

create or replace function public.fx_request_wallet_withdrawal(
  p_user_id uuid,
  p_amount_cents bigint,
  p_provider text,
  p_destination_masked text,
  p_idempotency_key text
) returns uuid
language plpgsql security definer set search_path = public as $$
declare
  v_min_withdrawal bigint;
  v_is_frozen boolean;
  v_available bigint;
  v_intent_id uuid;
begin
  select id into v_intent_id from public.payment_intents where idempotency_key = p_idempotency_key;
  if found then return v_intent_id; end if;

  select min_withdrawal_cents into v_min_withdrawal from public.effects_config where id = 1;
  if p_amount_cents < coalesce(v_min_withdrawal, 500) then
    raise exception 'BELOW_MIN_WITHDRAWAL';
  end if;

  select is_frozen into v_is_frozen from public.user_monetization_settings where user_id = p_user_id;
  if coalesce(v_is_frozen, false) then
    raise exception 'ACCOUNT_FROZEN';
  end if;

  insert into public.wallets (user_id) values (p_user_id) on conflict (user_id) do nothing;

  select available_cents into v_available from public.wallets where user_id = p_user_id for update;
  if v_available < p_amount_cents then
    raise exception 'INSUFFICIENT_BALANCE';
  end if;

  update public.wallets
  set available_cents = available_cents - p_amount_cents,
      pending_cents = pending_cents + p_amount_cents,
      updated_at = now()
  where user_id = p_user_id
  returning available_cents into v_available;

  insert into public.payment_intents (
    user_id, direction, provider, amount_cents, status, idempotency_key, destination_masked
  ) values (
    p_user_id, 'withdrawal', p_provider, p_amount_cents, 'awaiting_webhook', p_idempotency_key, p_destination_masked
  ) returning id into v_intent_id;

  insert into public.wallet_transactions (
    idempotency_key, wallet_user_id, tx_type, gross_cents, fee_cents, net_cents,
    balance_after_cents, status, provider, metadata
  ) values (
    'withdraw:' || p_idempotency_key, p_user_id, 'withdrawal', p_amount_cents, 0, p_amount_cents,
    v_available, 'pending', p_provider, jsonb_build_object('intent_id', v_intent_id)
  );

  return v_intent_id;
end;
$$;

create or replace function public.fx_finalize_withdrawal(
  p_provider_intent_id text,
  p_succeeded boolean,
  p_failure_reason text default null
) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_intent public.payment_intents%rowtype;
  v_new_available bigint;
begin
  select * into v_intent
  from public.payment_intents
  where provider_intent_id = p_provider_intent_id
  for update;

  if not found or v_intent.status in ('succeeded', 'failed', 'refunded') then
    return;
  end if;

  perform 1 from public.wallets where user_id = v_intent.user_id for update;

  if p_succeeded then
    update public.wallets
    set pending_cents = greatest(0, pending_cents - v_intent.amount_cents),
        updated_at = now()
    where user_id = v_intent.user_id;

    update public.payment_intents set status = 'succeeded', updated_at = now() where id = v_intent.id;
    update public.wallet_transactions set status = 'completed' where idempotency_key = 'withdraw:' || v_intent.idempotency_key;
  else
    update public.wallets
    set pending_cents = greatest(0, pending_cents - v_intent.amount_cents),
        available_cents = available_cents + v_intent.amount_cents,
        updated_at = now()
    where user_id = v_intent.user_id
    returning available_cents into v_new_available;

    update public.payment_intents
    set status = 'failed', failure_reason = p_failure_reason, updated_at = now()
    where id = v_intent.id;

    update public.wallet_transactions
    set status = 'refunded'
    where idempotency_key = 'withdraw:' || v_intent.idempotency_key;

    insert into public.wallet_transactions (
      idempotency_key, wallet_user_id, tx_type, gross_cents, fee_cents, net_cents,
      balance_after_cents, status, provider, metadata
    ) values (
      'withdraw_refund:' || v_intent.idempotency_key, v_intent.user_id, 'refund',
      v_intent.amount_cents, 0, v_intent.amount_cents, v_new_available, 'completed',
      v_intent.provider, jsonb_build_object('reason', coalesce(p_failure_reason, 'payout_failed'))
    ) on conflict (idempotency_key) do nothing;
  end if;
end;
$$;

create or replace function public.fx_transfer_effect_funds(
  p_idempotency_key text,
  p_payer_id uuid,
  p_recipient_id uuid,
  p_effect_type text,
  p_post_id uuid,
  p_gross_cents bigint,
  p_enforce_daily_limit boolean default false
) returns jsonb
language plpgsql security definer set search_path = public as $$
declare
  v_existing_tx uuid;
  v_fee_bps int;
  v_fee_cents bigint;
  v_net_cents bigint;
  v_payer_avail bigint;
  v_recip_avail bigint;
  v_payer_frozen boolean;
  v_daily_limit bigint;
  v_spent_today bigint;
  v_first_lock uuid;
  v_second_lock uuid;
begin
  select id into v_existing_tx from public.wallet_transactions
  where idempotency_key = 'fx_debit:' || p_idempotency_key limit 1;
  if found then
    return jsonb_build_object('duplicate', true, 'tx_id', v_existing_tx);
  end if;

  if p_payer_id = p_recipient_id then
    insert into public.fraud_events (user_id, counterparty_id, rule_code, severity, payload)
    values (p_payer_id, p_recipient_id, 'self_payment', 'high', jsonb_build_object('effect_type', p_effect_type, 'post_id', p_post_id));
    raise exception 'SELF_PAYMENT_BLOCKED';
  end if;

  if p_gross_cents <= 0 then
    raise exception 'INVALID_AMOUNT';
  end if;

  select platform_fee_bps into v_fee_bps from public.effects_config where id = 1;
  v_fee_cents := (p_gross_cents * coalesce(v_fee_bps, 1000) + 5000) / 10000;
  v_net_cents := p_gross_cents - v_fee_cents;

  select is_frozen, daily_spend_limit_cents into v_payer_frozen, v_daily_limit
  from public.user_monetization_settings where user_id = p_payer_id;
  if coalesce(v_payer_frozen, false) then
    raise exception 'ACCOUNT_FROZEN';
  end if;

  insert into public.wallets (user_id) values (p_payer_id) on conflict (user_id) do nothing;
  insert into public.wallets (user_id) values (p_recipient_id) on conflict (user_id) do nothing;

  -- Lock wallets in deterministic UUID order to prevent deadlocks
  v_first_lock := least(p_payer_id, p_recipient_id);
  v_second_lock := greatest(p_payer_id, p_recipient_id);
  perform 1 from public.wallets where user_id = v_first_lock for update;
  perform 1 from public.wallets where user_id = v_second_lock for update;

  if p_enforce_daily_limit then
    insert into public.daily_spend_counters (user_id, spend_date, curly_spent_cents, total_spent_cents)
    values (p_payer_id, current_date, 0, 0)
    on conflict (user_id, spend_date) do nothing;

    select curly_spent_cents into v_spent_today
    from public.daily_spend_counters where user_id = p_payer_id and spend_date = current_date for update;

    if v_spent_today + p_gross_cents > coalesce(v_daily_limit, 2500) then
      raise exception 'DAILY_SPEND_LIMIT_EXCEEDED';
    end if;

    update public.daily_spend_counters
    set curly_spent_cents = curly_spent_cents + p_gross_cents,
        total_spent_cents = total_spent_cents + p_gross_cents
    where user_id = p_payer_id and spend_date = current_date;
  end if;

  select available_cents into v_payer_avail from public.wallets where user_id = p_payer_id;
  if v_payer_avail < p_gross_cents then
    raise exception 'INSUFFICIENT_BALANCE';
  end if;

  update public.wallets
  set available_cents = available_cents - p_gross_cents,
      lifetime_spent_cents = lifetime_spent_cents + p_gross_cents,
      updated_at = now()
  where user_id = p_payer_id
  returning available_cents into v_payer_avail;

  update public.wallets
  set available_cents = available_cents + v_net_cents,
      lifetime_earned_cents = lifetime_earned_cents + v_net_cents,
      updated_at = now()
  where user_id = p_recipient_id
  returning available_cents into v_recip_avail;

  insert into public.wallet_transactions (
    idempotency_key, wallet_user_id, counterparty_user_id, tx_type, effect_type, post_id,
    gross_cents, fee_cents, net_cents, balance_after_cents, status, provider
  ) values (
    'fx_debit:' || p_idempotency_key, p_payer_id, p_recipient_id, 'effect_debit', p_effect_type, p_post_id,
    p_gross_cents, v_fee_cents, v_net_cents, v_payer_avail, 'completed', 'wallet'
  ) returning id into v_existing_tx;

  insert into public.wallet_transactions (
    idempotency_key, wallet_user_id, counterparty_user_id, tx_type, effect_type, post_id,
    gross_cents, fee_cents, net_cents, balance_after_cents, status, provider
  ) values (
    'fx_credit:' || p_idempotency_key, p_recipient_id, p_payer_id, 'effect_credit', p_effect_type, p_post_id,
    p_gross_cents, v_fee_cents, v_net_cents, v_recip_avail, 'completed', 'wallet'
  );

  return jsonb_build_object(
    'duplicate', false,
    'tx_id', v_existing_tx,
    'gross_cents', p_gross_cents,
    'fee_cents', v_fee_cents,
    'net_cents', v_net_cents
  );
end;
$$;

create or replace function public.fx_refund_transaction(
  p_admin_id uuid,
  p_original_tx_id uuid,
  p_reason text,
  p_idempotency_key text
) returns void
language plpgsql security definer set search_path = public as $$
declare
  v_tx public.wallet_transactions%rowtype;
  v_payer_avail bigint;
begin
  if not public.fx_is_admin(p_admin_id) then
    raise exception 'ADMIN_REQUIRED';
  end if;

  select * into v_tx from public.wallet_transactions where id = p_original_tx_id for update;
  if not found or v_tx.tx_type <> 'effect_debit' or v_tx.status = 'refunded' then
    raise exception 'TRANSACTION_NOT_REFUNDABLE';
  end if;

  perform 1 from public.wallets where user_id = v_tx.wallet_user_id for update;
  update public.wallets
  set available_cents = available_cents + v_tx.gross_cents,
      updated_at = now()
  where user_id = v_tx.wallet_user_id
  returning available_cents into v_payer_avail;

  update public.wallet_transactions set status = 'refunded' where id = v_tx.id;

  insert into public.wallet_transactions (
    idempotency_key, wallet_user_id, counterparty_user_id, tx_type, effect_type, post_id,
    gross_cents, fee_cents, net_cents, balance_after_cents, status, provider, metadata
  ) values (
    'refund:' || p_idempotency_key, v_tx.wallet_user_id, v_tx.counterparty_user_id, 'refund',
    v_tx.effect_type, v_tx.post_id, v_tx.gross_cents, 0, v_tx.gross_cents, v_payer_avail,
    'completed', 'wallet', jsonb_build_object('original_tx_id', v_tx.id, 'reason', p_reason, 'admin_id', p_admin_id)
  ) on conflict (idempotency_key) do nothing;
end;
$$;
