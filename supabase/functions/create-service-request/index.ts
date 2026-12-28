import {
  ALLOWED_CATEGORIES,
  ALLOWED_CITIES,
  assertNoClientSpoofedIds,
  buildCorsHeaders,
  isIsoDate,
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

  const categoryCode = typeof body.category_code === "string" ? body.category_code.trim() : "";
  const cityCode = typeof body.city_code === "string" ? body.city_code.trim() : "";
  const neighborhood = typeof body.neighborhood === "string" ? body.neighborhood.trim() : "";
  const title = typeof body.title === "string" ? body.title.trim() : "";
  const scopeSummary = typeof body.scope_summary === "string" ? body.scope_summary.trim() : "";
  const privateAddressNote =
    typeof body.private_address_note === "string" ? body.private_address_note.trim() : "";
  const preferredDate = body.preferred_date;
  const budgetMinCents = Number(body.budget_min_cents);
  const budgetMaxCents = Number(body.budget_max_cents);

  if (!ALLOWED_CATEGORIES.has(categoryCode)) {
    return jsonResponse(req, 400, { error: "INVALID_CATEGORY" });
  }
  if (!ALLOWED_CITIES.has(cityCode)) {
    return jsonResponse(req, 400, { error: "INVALID_CITY" });
  }
  if (neighborhood.length < 2 || neighborhood.length > 80) {
    return jsonResponse(req, 400, { error: "INVALID_AREA" });
  }
  if (title.length < 4 || title.length > 120) {
    return jsonResponse(req, 400, { error: "INVALID_TITLE" });
  }
  if (scopeSummary.length < 12 || scopeSummary.length > 1200) {
    return jsonResponse(req, 400, { error: "INVALID_DESCRIPTION" });
  }
  if (!isIsoDate(preferredDate)) {
    return jsonResponse(req, 400, { error: "INVALID_DATE" });
  }
  if (
    !Number.isInteger(budgetMinCents) ||
    !Number.isInteger(budgetMaxCents) ||
    budgetMinCents < 100 ||
    budgetMaxCents < budgetMinCents ||
    budgetMaxCents > 5000000
  ) {
    return jsonResponse(req, 400, { error: "INVALID_BUDGET" });
  }

  const { data, error } = await auth.supabase.rpc("create_service_request_atomic", {
    p_category_code: categoryCode,
    p_city_code: cityCode,
    p_neighborhood: neighborhood,
    p_title: title,
    p_scope_summary: scopeSummary,
    p_private_address_note: privateAddressNote,
    p_preferred_date: preferredDate,
    p_budget_min_cents: budgetMinCents,
    p_budget_max_cents: budgetMaxCents,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 201, { request: data });
});
