import {
  ALLOWED_BOOKING_STATUSES,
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

  const bookingId = body.booking_id;
  const nextStatus = typeof body.next_status === "string" ? body.next_status.trim() : "";

  if (!isUuid(bookingId)) {
    return jsonResponse(req, 400, { error: "INVALID_BOOKING_ID" });
  }
  if (!ALLOWED_BOOKING_STATUSES.has(nextStatus)) {
    return jsonResponse(req, 400, { error: "INVALID_STATUS_TRANSITION" });
  }

  const { data, error } = await auth.supabase.rpc("transition_booking_status_atomic", {
    p_booking_id: bookingId,
    p_next_status: nextStatus,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 200, { booking: data });
});
