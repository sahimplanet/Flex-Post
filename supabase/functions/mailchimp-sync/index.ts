// Supabase Edge Function: mailchimp-sync
// Handles opt-in newsletter & campaign audience subscriptions via Mailchimp Marketing API.
// Note: No ad-network SDK is bundled in the Android app to maintain Google Play Creator Program compliance.
//
// Deploy with:
//   supabase secrets set MAILCHIMP_API_KEY=... MAILCHIMP_SERVER_PREFIX=us21 MAILCHIMP_AUDIENCE_ID=...
//   supabase functions deploy mailchimp-sync

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";

const MAILCHIMP_API_KEY = Deno.env.get("MAILCHIMP_API_KEY") ?? "";
const MAILCHIMP_SERVER_PREFIX = Deno.env.get("MAILCHIMP_SERVER_PREFIX") ?? "";
const MAILCHIMP_AUDIENCE_ID = Deno.env.get("MAILCHIMP_AUDIENCE_ID") ?? "";

serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  try {
    const { email, displayName, subscribed } = await req.json();
    if (!email || typeof email !== "string" || !email.includes("@")) {
      return new Response(JSON.stringify({ error: "Valid email required" }), { status: 400 });
    }

    const endpoint = `https://${MAILCHIMP_SERVER_PREFIX}.api.mailchimp.com/3.0/lists/${MAILCHIMP_AUDIENCE_ID}/members`;
    const res = await fetch(endpoint, {
      method: "POST",
      headers: {
        Authorization: `apikey ${MAILCHIMP_API_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        email_address: email,
        status: subscribed ? "subscribed" : "unsubscribed",
        merge_fields: { FNAME: typeof displayName === "string" ? displayName : "" },
        tags: ["flex-app"],
      }),
    });

    const data = await res.json();
    return new Response(JSON.stringify({ ok: res.ok, status: data.status ?? "updated" }), { status: res.status });
  } catch (_err) {
    return new Response(JSON.stringify({ error: "Mailchimp sync failed" }), { status: 500 });
  }
});
