// Supabase Edge Function: twilio-verify
// Keeps TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_VERIFY_SERVICE_SID
// strictly on the server (never inside the Android APK).
//
// Deploy with:
//   supabase secrets set TWILIO_ACCOUNT_SID=... TWILIO_AUTH_TOKEN=... TWILIO_VERIFY_SERVICE_SID=...
//   supabase functions deploy twilio-verify

import { serve } from "https://deno.land/std@0.177.0/http/server.ts";

const TWILIO_ACCOUNT_SID = Deno.env.get("TWILIO_ACCOUNT_SID") ?? "";
const TWILIO_AUTH_TOKEN = Deno.env.get("TWILIO_AUTH_TOKEN") ?? "";
const TWILIO_VERIFY_SERVICE_SID = Deno.env.get("TWILIO_VERIFY_SERVICE_SID") ?? "";

serve(async (req) => {
  if (req.method !== "POST") {
    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405 });
  }

  try {
    const { action, phone, code } = await req.json();
    if (!phone || typeof phone !== "string" || !/^\+[1-9]\d{6,14}$/.test(phone)) {
      return new Response(JSON.stringify({ error: "Valid E.164 phone number required" }), { status: 400 });
    }

    const authHeader = "Basic " + btoa(`${TWILIO_ACCOUNT_SID}:${TWILIO_AUTH_TOKEN}`);
    const baseUrl = `https://verify.twilio.com/v2/Services/${TWILIO_VERIFY_SERVICE_SID}`;

    if (action === "send") {
      const res = await fetch(`${baseUrl}/Verifications`, {
        method: "POST",
        headers: { Authorization: authHeader, "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ To: phone, Channel: "sms" }),
      });
      const data = await res.json();
      return new Response(JSON.stringify({ status: data.status, sid: data.sid }), { status: res.status });
    }

    if (action === "check") {
      if (!code || typeof code !== "string" || !/^\d{4,8}$/.test(code)) {
        return new Response(JSON.stringify({ error: "Valid verification code required" }), { status: 400 });
      }
      const res = await fetch(`${baseUrl}/VerificationCheck`, {
        method: "POST",
        headers: { Authorization: authHeader, "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ To: phone, Code: code }),
      });
      const data = await res.json();
      return new Response(JSON.stringify({ approved: data.status === "approved", status: data.status }), { status: res.status });
    }

    return new Response(JSON.stringify({ error: "Unsupported action" }), { status: 400 });
  } catch (err) {
    return new Response(JSON.stringify({ error: "Verification request failed" }), { status: 500 });
  }
});
