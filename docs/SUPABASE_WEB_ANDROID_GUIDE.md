# Flex — Android Supabase Setup Guide

This guide uses your **real Android app deep link** (`com.aistudio.flexsocial.qxvktr://login-callback`) — **no AI Studio preview URL needed**.

---

## 1. URL Configuration (Android App)
Open **Supabase Dashboard → Authentication → URL Configuration**:

- **Site URL:**
  ```
  com.aistudio.flexsocial.qxvktr://login-callback
  ```
- **Redirect URLs:** (click **Add URL**)
  ```
  com.aistudio.flexsocial.qxvktr://login-callback
  ```
*(Only add a web URL here if you later host your own custom Flex website domain.)*

---

## 2. Why Your Google Client ID Has No Client Secret
In Google Cloud Console:
- **Android** OAuth Client IDs **never show a Client Secret** — Google intentionally hides secrets from mobile client types because APKs can be decompiled.
- To get a **Client Secret** for Supabase:
  1. Go to [Google Cloud Console → Credentials](https://console.cloud.google.com/apis/credentials).
  2. Click **Create Credentials → OAuth client ID**.
  3. Choose **Application type: Web application** (not Android!).
  4. Under **Authorized redirect URIs**, add:
     ```
     https://<your-project-ref>.supabase.co/auth/v1/callback
     ```
  5. Click **Create** — Google now gives you **both** a **Web Client ID** and a **Client Secret**.
  6. In **Supabase → Authentication → Providers → Google**:
     - Toggle **ON**.
     - Paste the **Web Client ID** and **Web Client Secret**.
     - Under **Authorized Client IDs**, paste your **Android Client ID** (you can comma-separate multiple IDs).
  7. In **AI Studio → Secrets**, set `GOOGLE_WEB_CLIENT_ID` to that **Web Client ID** (Android Credential Manager uses the Web Client ID to issue ID tokens for Supabase).

---

## 3. Phone (Twilio) & Email Providers
- **Supabase → Authentication → Providers → Email:** Toggle **ON**.
- **Supabase → Authentication → Providers → Phone:** Toggle **ON** and choose **Twilio** (or **Twilio Verify**). Flex automatically calls Supabase's native `/auth/v1/otp` and `/auth/v1/verify` endpoints.

---

## 4. Mailchimp Edge Function on Supabase
1. **Supabase → Edge Functions → Create a new function** named `mailchimp-sync`.
2. Paste `/supabase/functions/mailchimp-sync/index.ts`.
3. **Edge Functions → Secrets:** add `MAILCHIMP_API_KEY`, `MAILCHIMP_SERVER_PREFIX` (suffix after `-` in your key, e.g. `us21`), and `MAILCHIMP_AUDIENCE_ID`.
4. Deploy and copy the function URL into **AI Studio → Secrets** as `MAILCHIMP_SUBSCRIBE_ENDPOINT`.

---

## 5. Secrets Required in AI Studio
- `SUPABASE_URL` — `https://<your-project-ref>.supabase.co`
- `SUPABASE_ANON_KEY` — Project Settings → API → `anon public` key
- `GOOGLE_WEB_CLIENT_ID` — Web application Client ID from step 2
- `MAILCHIMP_SUBSCRIBE_ENDPOINT` — `https://<your-project-ref>.supabase.co/functions/v1/mailchimp-sync`
