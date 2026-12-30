import { createClient, SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2";

export const corsHeaders = (origin: string | null): Record<string, string> => {
  const allowed = Deno.env.get("ALLOWED_ORIGIN")?.trim() || "";
  const match = allowed && origin === allowed ? origin : allowed || "null";
  return {
    "Access-Control-Allow-Origin": match,
    "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, idempotency-key",
    "Access-Control-Allow-Methods": "POST, GET, OPTIONS",
  };
};

export function jsonResponse(body: unknown, status = 200, origin: string | null = null): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders(origin),
      "Content-Type": "application/json",
    },
  });
}

export function getServiceClient(): SupabaseClient {
  const url = Deno.env.get("SUPABASE_URL") ?? "";
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!url || !key) {
    throw new Error("SERVER_NOT_CONFIGURED");
  }
  return createClient(url, key, { auth: { persistSession: false } });
}

export async function requireAuthenticatedUser(req: Request): Promise<{ id: string; email?: string }> {
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "").trim();
  if (!token) throw new Error("UNAUTHORIZED");

  const url = Deno.env.get("SUPABASE_URL") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  if (!url || !anonKey) throw new Error("SERVER_NOT_CONFIGURED");

  const client = createClient(url, anonKey, {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false },
  });
  const { data, error } = await client.auth.getUser(token);
  if (error || !data.user) throw new Error("UNAUTHORIZED");
  return { id: data.user.id, email: data.user.email };
}

export function calculateFeeCents(grossCents: number, feeBps: number): number {
  if (!Number.isInteger(grossCents) || grossCents <= 0) throw new Error("INVALID_AMOUNT");
  if (!Number.isInteger(feeBps) || feeBps < 0 || feeBps > 5000) throw new Error("INVALID_FEE_BPS");
  return Math.floor((grossCents * feeBps + 5000) / 10000);
}

export async function verifyHmacSha256Hex(
  secret: string,
  payload: string,
  expectedHex: string,
): Promise<boolean> {
  const enc = new TextEncoder();
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, enc.encode(payload)));
  const computed = Array.from(sig).map((b) => b.toString(16).padStart(2, "0")).join("");
  if (computed.length !== expectedHex.length) return false;
  let diff = 0;
  for (let i = 0; i < computed.length; i++) {
    diff |= computed.charCodeAt(i) ^ expectedHex.charCodeAt(i);
  }
  return diff === 0;
}

export function sanitizeIdempotencyKey(raw: string | null | undefined): string {
  const clean = (raw ?? "").trim();
  if (!/^[a-zA-Z0-9:_-]{8,128}$/.test(clean)) {
    throw new Error("IDEMPOTENCY_KEY_REQUIRED");
  }
  return clean;
}
