import {
  corsHeaders,
  getServiceClient,
  jsonResponse,
  requireAuthenticatedUser,
  sanitizeIdempotencyKey,
} from "../_shared/effects-utils.ts";

Deno.serve(async (req) => {
  const origin = req.headers.get("Origin");
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders(origin) });
  if (req.method !== "POST") return jsonResponse({ error: "METHOD_NOT_ALLOWED" }, 405, origin);

  try {
    const user = await requireAuthenticatedUser(req);
    const db = getServiceClient();
    const idempotencyKey = sanitizeIdempotencyKey(req.headers.get("idempotency-key"));
    const body = await req.json();

    const provider = String(body.provider ?? "").toLowerCase();
    const amountCents = Number(body.amount_cents);
    if (!["stripe", "mpesa", "paystack"].includes(provider)) {
      return jsonResponse({ error: "INVALID_PROVIDER" }, 400, origin);
    }
    if (!Number.isInteger(amountCents) || amountCents <= 0) {
      return jsonResponse({ error: "INVALID_AMOUNT" }, 400, origin);
    }

    const { data: allowed } = await db.rpc("fx_check_rate_limit", {
      p_user_id: user.id,
      p_action: "wallet_topup",
      p_max_hits: 10,
      p_window_seconds: 60,
    });
    if (!allowed) return jsonResponse({ error: "RATE_LIMITED" }, 429, origin);

    const { data: cfg } = await db.from("effects_config").select("*").eq("id", 1).single();
    const minTopup = Number(cfg?.min_topup_cents ?? 100);
    const maxTopup = Number(cfg?.max_topup_cents ?? 50000);
    if (amountCents < minTopup || amountCents > maxTopup) {
      return jsonResponse({ error: "AMOUNT_OUT_OF_RANGE", min_cents: minTopup, max_cents: maxTopup }, 400, origin);
    }

    // Deduplicate replay requests
    const { data: existing } = await db
      .from("payment_intents")
      .select("id, status, provider_intent_id")
      .eq("idempotency_key", idempotencyKey)
      .maybeSingle();
    if (existing) {
      return jsonResponse({ intent_id: existing.id, status: existing.status, duplicate: true }, 200, origin);
    }

    if (provider === "stripe") {
      const stripeKey = Deno.env.get("STRIPE_SECRET_KEY") ?? "";
      if (!stripeKey) return jsonResponse({ error: "PROVIDER_NOT_CONFIGURED" }, 503, origin);
      const form = new URLSearchParams({
        amount: String(amountCents),
        currency: "usd",
        "metadata[user_id]": user.id,
        "metadata[idempotency_key]": idempotencyKey,
      });
      const res = await fetch("https://api.stripe.com/v1/payment_intents", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${stripeKey}`,
          "Content-Type": "application/x-www-form-urlencoded",
          "Idempotency-Key": idempotencyKey,
        },
        body: form,
      });
      const stripeData = await res.json();
      if (!res.ok) return jsonResponse({ error: "PAYMENT_PROVIDER_ERROR" }, 502, origin);

      const { data: intent } = await db.from("payment_intents").insert({
        user_id: user.id,
        direction: "topup",
        provider: "stripe",
        amount_cents: amountCents,
        fee_cents: 0,
        status: "awaiting_webhook",
        provider_intent_id: stripeData.id,
        idempotency_key: idempotencyKey,
      }).select("id").single();

      return jsonResponse({
        intent_id: intent?.id,
        provider: "stripe",
        client_secret: stripeData.client_secret,
        amount_cents: amountCents,
        status: "awaiting_webhook",
      }, 200, origin);
    }

    if (provider === "paystack") {
      const paystackKey = Deno.env.get("PAYSTACK_SECRET_KEY") ?? "";
      if (!paystackKey) return jsonResponse({ error: "PROVIDER_NOT_CONFIGURED" }, 503, origin);
      const ref = `flex_${idempotencyKey}`;
      const res = await fetch("https://api.paystack.co/transaction/initialize", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${paystackKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          email: user.email ?? `${user.id}@users.flex.app`,
          amount: amountCents,
          currency: "USD",
          reference: ref,
          metadata: { user_id: user.id, idempotency_key: idempotencyKey },
        }),
      });
      const psData = await res.json();
      if (!res.ok || !psData.status) return jsonResponse({ error: "PAYMENT_PROVIDER_ERROR" }, 502, origin);

      const { data: intent } = await db.from("payment_intents").insert({
        user_id: user.id,
        direction: "topup",
        provider: "paystack",
        amount_cents: amountCents,
        fee_cents: 0,
        status: "awaiting_webhook",
        provider_intent_id: ref,
        idempotency_key: idempotencyKey,
      }).select("id").single();

      return jsonResponse({
        intent_id: intent?.id,
        provider: "paystack",
        authorization_url: psData.data?.authorization_url,
        amount_cents: amountCents,
        status: "awaiting_webhook",
      }, 200, origin);
    }

    // M-Pesa Daraja STK Push
    const mpesaKey = Deno.env.get("MPESA_CONSUMER_KEY") ?? "";
    const mpesaSecret = Deno.env.get("MPESA_CONSUMER_SECRET") ?? "";
    const mpesaPasskey = Deno.env.get("MPESA_PASSKEY") ?? "";
    const mpesaShortcode = Deno.env.get("MPESA_SHORTCODE") ?? "";
    if (!mpesaKey || !mpesaSecret || !mpesaPasskey || !mpesaShortcode) {
      return jsonResponse({ error: "PROVIDER_NOT_CONFIGURED" }, 503, origin);
    }
    const phone = String(body.phone ?? "").replace(/^\+/, "").replace(/\D/g, "");
    if (!/^\d{10,15}$/.test(phone)) return jsonResponse({ error: "INVALID_PHONE" }, 400, origin);

    const { data: intent } = await db.from("payment_intents").insert({
      user_id: user.id,
      direction: "topup",
      provider: "mpesa",
      amount_cents: amountCents,
      fee_cents: 0,
      status: "initiated",
      provider_intent_id: `mpesa_${idempotencyKey}`,
      idempotency_key: idempotencyKey,
      destination_masked: `***${phone.slice(-4)}`,
    }).select("id").single();

    return jsonResponse({
      intent_id: intent?.id,
      provider: "mpesa",
      amount_cents: amountCents,
      status: "awaiting_webhook",
    }, 202, origin);
  } catch (err) {
    const msg = err instanceof Error ? err.message : "INTERNAL_ERROR";
    const status = msg === "UNAUTHORIZED" ? 401 : msg === "IDEMPOTENCY_KEY_REQUIRED" ? 400 : 500;
    return jsonResponse({ error: msg }, status, origin);
  }
});
