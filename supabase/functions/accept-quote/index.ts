import {
  assertNoClientSpoofedIds,
  buildCorsHeaders,
  isUuid,
  jsonResponse,
  mapPgError,
  readJsonBody,
  requireAuthenticatedUser,
} from "../_shared/http.ts";

// Atomic quote acceptance: delegates to transactional Postgres RPC accept_quote_atomic
// which locks the service_request row FOR UPDATE so two competing acceptances never double-book.
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: buildCorsHeaders(req) });
  }
  if (req.method !== "POST") {
    return jsonResponse(req, 405, { error: "METHOD_NOT_ALLOWED" });
  }

  const auth = await requireAuthenticatedUser(req);
  if (auth instanceof Response) return auth;

  const body = await readJsonBody(req);
  if (!body) return jsonResponse(req, 400, { error: "INVALID_JSON" });

  const spoofed = assertNoClientSpoofedIds(body);
  if (spoofed) {
    return jsonResponse(req, 400, {
      error: "FORBIDDEN_FIELD",
      message: `Client must not supply '${spoofed}'.`,
    });
  }

  const requestId = body.request_id;
  const quoteId = body.quote_id;

  if (!isUuid(requestId) || !isUuid(quoteId)) {
    return jsonResponse(req, 400, { error: "INVALID_IDS" });
  }

  const { data, error } = await auth.supabase.rpc("accept_quote_atomic", {
    p_request_id: requestId,
    p_quote_id: quoteId,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 200, { booking: data });
});
