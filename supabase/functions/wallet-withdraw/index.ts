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
    const destination = String(body.destination ?? "").trim();

    if (!["stripe", "mpesa", "paystack"].includes(provider)) {
      return jsonResponse({ error: "INVALID_PROVIDER" }, 400, origin);
    }
    if (!Number.isInteger(amountCents) || amountCents <= 0) {
      return jsonResponse({ error: "INVALID_AMOUNT" }, 400, origin);
    }
    if (destination.length < 4) {
      return jsonResponse({ error: "INVALID_DESTINATION" }, 400, origin);
    }

    const { data: allowed } = await db.rpc("fx_check_rate_limit", {
      p_user_id: user.id,
      p_action: "wallet_withdraw",
      p_max_hits: 5,
      p_window_seconds: 300,
    });
    if (!allowed) return jsonResponse({ error: "RATE_LIMITED" }, 429, origin);

    const hasProviderKey =
      (provider === "stripe" && Boolean(Deno.env.get("STRIPE_SECRET_KEY"))) ||
      (provider === "paystack" && Boolean(Deno.env.get("PAYSTACK_SECRET_KEY"))) ||
      (provider === "mpesa" && Boolean(Deno.env.get("MPESA_CONSUMER_KEY") && Deno.env.get("MPESA_CONSUMER_SECRET")));

    if (!hasProviderKey) {
      return jsonResponse({ error: "PROVIDER_NOT_CONFIGURED" }, 503, origin);
    }

    const masked = destination.length > 4 ? `***${destination.slice(-4)}` : "****";

    const { data: intentId, error } = await db.rpc("fx_request_wallet_withdrawal", {
      p_user_id: user.id,
      p_amount_cents: amountCents,
      p_provider: provider,
      p_destination_masked: masked,
      p_idempotency_key: idempotencyKey,
    });

    if (error) {
      const code = error.message.includes("INSUFFICIENT_BALANCE")
        ? "INSUFFICIENT_BALANCE"
        : error.message.includes("BELOW_MIN_WITHDRAWAL")
        ? "BELOW_MIN_WITHDRAWAL"
        : error.message.includes("ACCOUNT_FROZEN")
        ? "ACCOUNT_FROZEN"
        : "WITHDRAWAL_FAILED";
      return jsonResponse({ error: code }, 400, origin);
    }

    return jsonResponse({
      intent_id: intentId,
      status: "awaiting_webhook",
      amount_cents: amountCents,
      destination_masked: masked,
    }, 202, origin);
  } catch (err) {
    const msg = err instanceof Error ? err.message : "INTERNAL_ERROR";
    const status = msg === "UNAUTHORIZED" ? 401 : msg === "IDEMPOTENCY_KEY_REQUIRED" ? 400 : 500;
    return jsonResponse({ error: msg }, status, origin);
  }
});
