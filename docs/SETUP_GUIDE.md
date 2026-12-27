# Flex Setup Guide (Supabase, Google Sign-In, Twilio, Mailchimp)

## 1. Configure Secrets in AI Studio
Open the **Secrets** panel in AI Studio and add:
- `SUPABASE_URL` — From Supabase Dashboard → Project Settings → API (e.g. `https://xyz.supabase.co`)
- `SUPABASE_ANON_KEY` — From Supabase Dashboard → Project Settings → API (`anon` public key)
- `GOOGLE_WEB_CLIENT_ID` — Web OAuth 2.0 Client ID from Google Cloud Console (configured in Supabase Auth → Providers → Google)
- `TWILIO_VERIFY_ENDPOINT` — Deployed URL of `supabase/functions/twilio-verify`
- `MAILCHIMP_SUBSCRIBE_ENDPOINT` — Deployed URL of `supabase/functions/mailchimp-sync`

> **Security Note:** Never put your Twilio Auth Token or Mailchimp API Key in `.env` or the Android APK. Keep them strictly inside Supabase Edge Function secrets (`supabase secrets set`).

## 2. Create the Database Schema
1. Open your Supabase project → **SQL Editor**.
2. Paste and run `/supabase/schema.sql`.
3. Verify RLS policies are active on `profiles`, `posts`, `post_likes`, `post_reposts`, `bookmarks`, `poll_votes`, `follows`, `blocked_users`, and `reports`.

Key constraints enforced at the database layer:
- **Like once per user (including your own posts):** `primary key (post_id, user_id)` on `post_likes`.
- **Block once per pair:** `primary key (blocker_id, blocked_id)` on `blocked_users`.
- **One report per user per post:** partial unique index `idx_unique_post_report`.
- **Visibility controls:** `following_visibility`, `followers_visibility`, `likes_visibility`, and `reply_visibility` on `profiles`.

## 3. Deploy Twilio Verify (Phone OTP)
```bash
supabase secrets set \
  TWILIO_ACCOUNT_SID=ACxxxxxxxx \
  TWILIO_AUTH_TOKEN=xxxxxxxx \
  TWILIO_VERIFY_SERVICE_SID=VAxxxxxxxx
supabase functions deploy twilio-verify
```
No Android SMS permissions (`READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`) are requested by Flex. Users enter the verification code manually.

## 4. Deploy Mailchimp Opt-In Audience Sync
```bash
supabase secrets set \
  MAILCHIMP_API_KEY=xxxxxxxx-us21 \
  MAILCHIMP_SERVER_PREFIX=us21 \
  MAILCHIMP_AUDIENCE_ID=xxxxxxxx
supabase functions deploy mailchimp-sync
```
To remain eligible for the Google Play Creator Program, Flex does not bundle display advertising SDKs or request `AD_ID`. Mailchimp is wired solely as an opt-in marketing/newsletter audience sync managed from **Settings → Verification & Updates**.

## 5. Enable Google & Email Sign-In in Supabase
1. Supabase Dashboard → **Authentication → Providers**.
2. Enable **Email** (toggle email confirmation as preferred).
3. Enable **Google** and paste your Google OAuth Web Client ID and Secret.
4. Optional: Configure **Phone → Twilio** directly inside Supabase Auth if you want Supabase-native SMS auth alongside the `twilio-verify` Edge Function.
