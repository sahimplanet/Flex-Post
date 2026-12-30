import {
  corsHeaders,
  getServiceClient,
  jsonResponse,
  requireAuthenticatedUser,
  sanitizeIdempotencyKey,
} from "../_shared/effects-utils.ts";

const VALID_EFFECTS = new Set(["wrapped", "curly", "balloons", "gift_goal", "candles", "spotlight"]);

Deno.serve(async (req) => {
  const origin = req.headers.get("Origin");
  if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: corsHeaders(origin) });
  if (req.method !== "POST") return jsonResponse({ error: "METHOD_NOT_ALLOWED" }, 405, origin);

  try {
    const user = await requireAuthenticatedUser(req);
    const db = getServiceClient();
    const body = await req.json();
    const action = String(body.action ?? "");

    const { data: allowed } = await db.rpc("fx_check_rate_limit", {
      p_user_id: user.id,
      p_action: `fx_${action}`,
      p_max_hits: 30,
      p_window_seconds: 60,
    });
    if (!allowed) return jsonResponse({ error: "RATE_LIMITED" }, 429, origin);

    if (action === "enable_monetization") {
      const birthDate = String(body.birth_date ?? "");
      const termsVersion = String(body.terms_version ?? "v1");
      const { error } = await db.rpc("fx_enable_monetization", {
        p_user_id: user.id,
        p_birth_date: birthDate,
        p_terms_version: termsVersion,
      });
      if (error) return jsonResponse({ error: error.message }, 400, origin);
      return jsonResponse({ ok: true }, 200, origin);
    }

    if (action === "update_settings") {
      const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
      for (const k of [
        "is_enabled", "wrapped_enabled", "curly_enabled", "balloons_enabled",
        "goal_enabled", "candles_enabled", "spotlight_enabled",
      ]) {
        if (typeof body[k] === "boolean") patch[k] = body[k];
      }
      if (typeof body.daily_spend_limit_cents === "number") {
        const cap = Math.round(body.daily_spend_limit_cents);
        if (cap < 100 || cap > 100000) return jsonResponse({ error: "INVALID_DAILY_LIMIT" }, 400, origin);
        patch["daily_spend_limit_cents"] = cap;
      }
      if (Array.isArray(body.confirmed_effects)) {
        patch["confirmed_effects"] = body.confirmed_effects.filter((x) => typeof x === "string" && VALID_EFFECTS.has(x));
      }
      const { error } = await db.from("user_monetization_settings").upsert({ user_id: user.id, ...patch });
      if (error) return jsonResponse({ error: "SETTINGS_UPDATE_FAILED" }, 400, origin);
      return jsonResponse({ ok: true }, 200, origin);
    }

    if (action === "update_post_effects") {
      const postId = String(body.post_id ?? "");
      const { data: post } = await db.from("posts").select("author_id").eq("id", postId).maybeSingle();
      if (!post || post.author_id !== user.id) return jsonResponse({ error: "FORBIDDEN" }, 403, origin);
      const blocked = Array.isArray(body.blocked_effects)
        ? body.blocked_effects.filter((x) => typeof x === "string" && VALID_EFFECTS.has(x))
        : [];
      const curlyAccepted = Boolean(body.curly_accepted);
      await db.from("post_effect_settings").upsert({
        post_id: postId,
        curly_accepted: curlyAccepted,
        blocked_effects: blocked,
        updated_at: new Date().toISOString(),
      });
      return jsonResponse({ ok: true }, 200, origin);
    }

    if (action === "report_effect") {
      const effectType = String(body.effect_type ?? "");
      const reason = String(body.reason ?? "").trim();
      const details = String(body.details ?? "").trim().slice(0, 500);
      if (!VALID_EFFECTS.has(effectType) || reason.length < 3) {
        return jsonResponse({ error: "INVALID_REPORT" }, 400, origin);
      }
      await db.from("effect_reports").insert({
        reporter_id: user.id,
        effect_type: effectType,
        effect_record_id: body.effect_record_id ?? null,
        post_id: body.post_id ?? null,
        reason,
        details,
      });
      return jsonResponse({ ok: true }, 201, origin);
    }

    if (action === "admin_update_config") {
      const { data: me } = await db.from("user_monetization_settings").select("is_admin").eq("user_id", user.id).maybeSingle();
      if (!me?.is_admin) return jsonResponse({ error: "ADMIN_REQUIRED" }, 403, origin);
      const feeBps = Number(body.platform_fee_bps);
      const dailyLimit = Number(body.default_daily_limit_cents);
      if (!Number.isInteger(feeBps) || feeBps < 0 || feeBps > 5000) {
        return jsonResponse({ error: "INVALID_FEE_BPS" }, 400, origin);
      }
      if (!Number.isInteger(dailyLimit) || dailyLimit < 100 || dailyLimit > 100000) {
        return jsonResponse({ error: "INVALID_DAILY_LIMIT" }, 400, origin);
      }
      await db.from("effects_config").update({
        platform_fee_bps: feeBps,
        default_daily_limit_cents: dailyLimit,
        updated_at: new Date().toISOString(),
      }).eq("id", 1);
      return jsonResponse({ ok: true }, 200, origin);
    }

    if (action === "admin_refund") {
      const key = sanitizeIdempotencyKey(req.headers.get("idempotency-key"));
      const txId = String(body.transaction_id ?? "");
      const reason = String(body.reason ?? "Admin refund").trim().slice(0, 200);
      const { error } = await db.rpc("fx_refund_transaction", {
        p_admin_id: user.id,
        p_original_tx_id: txId,
        p_reason: reason,
        p_idempotency_key: key,
      });
      if (error) return jsonResponse({ error: error.message }, 403, origin);
      return jsonResponse({ ok: true }, 200, origin);
    }

    return jsonResponse({ error: "UNKNOWN_ACTION" }, 400, origin);
  } catch (err) {
    const msg = err instanceof Error ? err.message : "INTERNAL_ERROR";
    const status = msg === "UNAUTHORIZED" ? 401 : msg === "IDEMPOTENCY_KEY_REQUIRED" ? 400 : 500;
    return jsonResponse({ error: msg }, status, origin);
  }
});
