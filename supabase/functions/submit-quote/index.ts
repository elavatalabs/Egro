import {
  assertNoClientSpoofedIds,
  buildCorsHeaders,
  isUuid,
  jsonResponse,
  mapPgError,
  readJsonBody,
  requireAuthenticatedUser,
} from "../_shared/http.ts";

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
  const amountCents = Number(body.amount_cents);
  const estimatedHoursRaw = body.estimated_hours;
  const estimatedHours =
    estimatedHoursRaw === null || estimatedHoursRaw === undefined || estimatedHoursRaw === ""
      ? null
      : Number(estimatedHoursRaw);
  const message = typeof body.message === "string" ? body.message.trim() : "";

  if (!isUuid(requestId)) {
    return jsonResponse(req, 400, { error: "INVALID_REQUEST_ID" });
  }
  if (!Number.isInteger(amountCents) || amountCents < 100 || amountCents > 5000000) {
    return jsonResponse(req, 400, { error: "INVALID_AMOUNT" });
  }
  if (
    estimatedHours !== null &&
    (!Number.isFinite(estimatedHours) || estimatedHours <= 0 || estimatedHours > 500)
  ) {
    return jsonResponse(req, 400, { error: "INVALID_HOURS" });
  }
  if (message.length < 4 || message.length > 1000) {
    return jsonResponse(req, 400, { error: "INVALID_MESSAGE" });
  }

  const { data, error } = await auth.supabase.rpc("submit_quote_atomic", {
    p_request_id: requestId,
    p_amount_cents: amountCents,
    p_estimated_hours: estimatedHours,
    p_message: message,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 201, { quote: data });
});
