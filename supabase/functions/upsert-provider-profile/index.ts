import {
  ALLOWED_CATEGORIES,
  ALLOWED_CITIES,
  assertNoClientSpoofedIds,
  buildCorsHeaders,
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

  const businessName = typeof body.business_name === "string" ? body.business_name.trim() : "";
  const bio = typeof body.bio === "string" ? body.bio.trim() : "";
  const cityCode = typeof body.city_code === "string" ? body.city_code.trim() : "";
  const neighborhoods = Array.isArray(body.neighborhoods)
    ? body.neighborhoods.filter((n): n is string => typeof n === "string" && n.trim().length > 0)
    : [];
  const categories = Array.isArray(body.categories)
    ? body.categories.filter((c): c is string => typeof c === "string" && ALLOWED_CATEGORIES.has(c))
    : [];
  const calloutFeeCents = Number(body.callout_fee_eur_cents);
  const isAvailable = typeof body.is_available === "boolean" ? body.is_available : true;

  if (businessName.length < 2 || businessName.length > 120) {
    return jsonResponse(req, 400, { error: "INVALID_BUSINESS_NAME" });
  }
  if (!ALLOWED_CITIES.has(cityCode)) {
    return jsonResponse(req, 400, { error: "INVALID_CITY" });
  }
  if (neighborhoods.length === 0) {
    return jsonResponse(req, 400, { error: "INVALID_NEIGHBORHOODS" });
  }
  if (categories.length === 0) {
    return jsonResponse(req, 400, { error: "INVALID_CATEGORIES" });
  }
  if (!Number.isInteger(calloutFeeCents) || calloutFeeCents < 100 || calloutFeeCents > 500000) {
    return jsonResponse(req, 400, { error: "INVALID_CALLOUT_FEE" });
  }

  const { data, error } = await auth.supabase.rpc("upsert_provider_profile_atomic", {
    p_business_name: businessName,
    p_bio: bio,
    p_city_code: cityCode,
    p_neighborhoods: neighborhoods,
    p_categories: categories,
    p_callout_fee_eur_cents: calloutFeeCents,
    p_is_available: isAvailable,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 200, { provider_profile: data });
});
