// Shared HTTP, CORS, and verified JWT auth helpers for Ergó Edge Functions.
// Never uses service_role; all database operations run under the caller's verified JWT so RLS applies.
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";

export function buildCorsHeaders(req: Request): Record<string, string> {
  const origin = req.headers.get("Origin") ?? "";
  const allowedRaw = Deno.env.get("ERGO_ALLOWED_ORIGINS") ?? "";
  const allowed = allowedRaw.split(",").map((s) => s.trim()).filter(Boolean);
  const headers: Record<string, string> = {
    "Vary": "Origin",
    "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
  };
  if (origin && allowed.includes(origin)) {
    headers["Access-Control-Allow-Origin"] = origin;
  }
  return headers;
}

export function jsonResponse(
  req: Request,
  status: number,
  body: Record<string, unknown>,
): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...buildCorsHeaders(req),
    },
  });
}

export interface AuthContext {
  userId: string;
  supabase: SupabaseClient;
}

export async function requireAuthenticatedUser(
  req: Request,
): Promise<AuthContext | Response> {
  const authHeader = req.headers.get("Authorization");
  if (!authHeader || !authHeader.startsWith("Bearer ")) {
    return jsonResponse(req, 401, {
      error: "UNAUTHORIZED",
      message: "Missing bearer token.",
    });
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const supabaseAnonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !supabaseAnonKey) {
    return jsonResponse(req, 500, {
      error: "MISCONFIGURED_BACKEND",
      message: "Edge Function environment is missing SUPABASE_URL or SUPABASE_ANON_KEY.",
    });
  }

  const supabase = createClient(supabaseUrl, supabaseAnonKey, {
    global: { headers: { Authorization: authHeader } },
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data, error } = await supabase.auth.getUser();
  if (error || !data?.user?.id) {
    return jsonResponse(req, 401, {
      error: "UNAUTHORIZED",
      message: "Invalid or expired session token.",
    });
  }

  return { userId: data.user.id, supabase };
}

export function mapPgError(req: Request, error: { code?: string; message?: string }): Response {
  const code = error.code ?? "";
  const msg = error.message ?? "Database error";

  if (code === "28000" || msg.includes("UNAUTHORIZED")) {
    return jsonResponse(req, 401, { error: "UNAUTHORIZED", message: "Authentication required." });
  }
  if (
    code === "42501" ||
    msg.includes("FORBIDDEN") ||
    msg.includes("PROVIDER_PROFILE_REQUIRED") ||
    msg.includes("NOT_ELIGIBLE_FOR_REQUEST") ||
    msg.includes("CANNOT_QUOTE_OWN_REQUEST")
  ) {
    return jsonResponse(req, 403, { error: msg, message: "Not authorized for this action." });
  }
  if (code === "P0002" || msg.includes("NOT_FOUND")) {
    return jsonResponse(req, 404, { error: msg, message: "Resource not found." });
  }
  if (
    code === "23505" ||
    msg.includes("QUOTE_ALREADY_ACCEPTED") ||
    msg.includes("QUOTE_NOT_PENDING") ||
    msg.includes("QUOTE_ALREADY_FINALIZED") ||
    msg.includes("REQUEST_NOT_OPEN")
  ) {
    return jsonResponse(req, 409, { error: msg, message: "Resource state conflict." });
  }
  if (code === "22023" || code === "22P02" || msg.includes("INVALID_")) {
    return jsonResponse(req, 400, { error: msg, message: "Invalid input parameters." });
  }
  return jsonResponse(req, 500, { error: "BACKEND_ERROR", message: "Could not complete request." });
}

export const ALLOWED_CITIES = new Set(["athens", "thessaloniki"]);
export const ALLOWED_CATEGORIES = new Set([
  "cleaning",
  "plumbing",
  "electrical",
  "moving",
  "painting",
  "repairs",
]);
export const ALLOWED_BOOKING_STATUSES = new Set([
  "confirmed",
  "scheduled",
  "in_progress",
  "completed",
  "cancelled",
]);

export function assertNoClientSpoofedIds(body: Record<string, unknown>): string | null {
  for (const forbidden of ["user_id", "customer_id", "provider_id", "roles"]) {
    if (forbidden in body) {
      return forbidden;
    }
  }
  return null;
}

export function isUuid(value: unknown): value is string {
  return (
    typeof value === "string" &&
    /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value)
  );
}

export function isIsoDate(value: unknown): value is string {
  return typeof value === "string" && /^\d{4}-\d{2}-\d{2}$/.test(value);
}

export async function readJsonBody(req: Request): Promise<Record<string, unknown> | null> {
  try {
    const parsed = await req.json();
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      return parsed as Record<string, unknown>;
    }
    return null;
  } catch {
    return null;
  }
}
