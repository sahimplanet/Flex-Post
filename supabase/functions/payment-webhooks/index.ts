import {
  getServiceClient,
  jsonResponse,
  verifyHmacSha256Hex,
} from "../_shared/effects-utils.ts";

Deno.serve(async (req) => {
  if (req.method !== "POST") return jsonResponse({ error: "METHOD_NOT_ALLOWED" }, 405);

  const url = new URL(req.url);
  const provider = (url.searchParams.get("provider") ?? "").toLowerCase();
  const rawBody = await req.text();
  const db = getServiceClient();

  try {
    if (provider === "stripe") {
      const secret = Deno.env.get("STRIPE_WEBHOOK_SECRET") ?? "";
      const sigHeader = req.headers.get("stripe-signature") ?? "";
      if (!secret || !sigHeader) return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);

      const parts = Object.fromEntries(sigHeader.split(",").map((p) => {
        const [k, v] = p.split("=");
        return [k?.trim(), v?.trim()];
      }));
      const timestamp = parts["t"] ?? "";
      const v1 = parts["v1"] ?? "";
      const ageSec = Math.abs(Math.floor(Date.now() / 1000) - Number(timestamp));
      if (!timestamp || !v1 || ageSec > 300) return jsonResponse({ error: "SIGNATURE_EXPIRED" }, 401);

      const ok = await verifyHmacSha256Hex(secret, `${timestamp}.${rawBody}`, v1);
      if (!ok) return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);

      const event = JSON.parse(rawBody);
      if (event.type === "payment_intent.succeeded") {
        const pi = event.data.object;
        await db.rpc("fx_record_wallet_topup_succeeded", {
          p_provider_intent_id: pi.id,
          p_provider_ref: event.id,
          p_gross_cents: Number(pi.amount_received ?? pi.amount),
          p_fee_cents: 0,
        });
      } else if (event.type === "payout.paid") {
        await db.rpc("fx_finalize_withdrawal", {
          p_provider_intent_id: event.data.object.id,
          p_succeeded: true,
        });
      } else if (event.type === "payout.failed") {
        await db.rpc("fx_finalize_withdrawal", {
          p_provider_intent_id: event.data.object.id,
          p_succeeded: false,
          p_failure_reason: event.data.object.failure_code ?? "payout_failed",
        });
      }
      return jsonResponse({ received: true });
    }

    if (provider === "paystack") {
      const secret = Deno.env.get("PAYSTACK_SECRET_KEY") ?? "";
      const sig = req.headers.get("x-paystack-signature") ?? "";
      if (!secret || !sig) return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);

      const ok = await verifyHmacSha256Hex(secret, rawBody, sig);
      if (!ok) return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);

      const event = JSON.parse(rawBody);
      if (event.event === "charge.success") {
        await db.rpc("fx_record_wallet_topup_succeeded", {
          p_provider_intent_id: event.data.reference,
          p_provider_ref: String(event.data.id),
          p_gross_cents: Number(event.data.amount),
          p_fee_cents: 0,
        });
      } else if (event.event === "transfer.success") {
        await db.rpc("fx_finalize_withdrawal", {
          p_provider_intent_id: event.data.reference,
          p_succeeded: true,
        });
      } else if (event.event === "transfer.failed" || event.event === "transfer.reversed") {
        await db.rpc("fx_finalize_withdrawal", {
          p_provider_intent_id: event.data.reference,
          p_succeeded: false,
          p_failure_reason: event.event,
        });
      }
      return jsonResponse({ received: true });
    }

    if (provider === "mpesa") {
      const expected = Deno.env.get("MPESA_CALLBACK_SECRET") ?? "";
      const supplied = req.headers.get("x-mpesa-secret") ?? "";
      if (!expected || supplied.length !== expected.length) {
        return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);
      }
      let diff = 0;
      for (let i = 0; i < expected.length; i++) diff |= expected.charCodeAt(i) ^ supplied.charCodeAt(i);
      if (diff !== 0) return jsonResponse({ error: "INVALID_SIGNATURE" }, 401);

      const payload = JSON.parse(rawBody);
      const resultCode = Number(payload?.Body?.stkCallback?.ResultCode);
      const intentRef = String(payload?.intent_ref ?? payload?.Body?.stkCallback?.CheckoutRequestID ?? "");
      const amountCents = Number(payload?.amount_cents ?? 0);
      if (resultCode === 0 && intentRef && amountCents > 0) {
        await db.rpc("fx_record_wallet_topup_succeeded", {
          p_provider_intent_id: intentRef,
          p_provider_ref: String(payload?.receipt ?? intentRef),
          p_gross_cents: amountCents,
          p_fee_cents: 0,
        });
      }
      return jsonResponse({ received: true });
    }

    return jsonResponse({ error: "UNKNOWN_PROVIDER" }, 400);
  } catch (err) {
    console.error("Webhook processing error", err);
    return jsonResponse({ error: "WEBHOOK_ERROR" }, 500);
  }
});
