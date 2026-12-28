import {
  ALLOWED_CATEGORIES,
  ALLOWED_CITIES,
  buildCorsHeaders,
  jsonResponse,
  mapPgError,
  readJsonBody,
  requireAuthenticatedUser,
} from "../_shared/http.ts";

// Returns ONLY privacy-safe coarse listings matching the authenticated provider's city & categories.
// Never returns customer_id, private_address_note, email, or phone.
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response(null, { status: 204, headers: buildCorsHeaders(req) });
  }
  if (req.method !== "POST") {
    return jsonResponse(req, 405, { error: "METHOD_NOT_ALLOWED" });
  }

  const auth = await requireAuthenticatedUser(req);
  if (auth instanceof Response) return auth;

  const body = (await readJsonBody(req)) ?? {};
  const cityCode = typeof body.city_code === "string" && body.city_code.length > 0
    ? body.city_code.trim()
    : null;
  const categoryCode = typeof body.category_code === "string" && body.category_code.length > 0
    ? body.category_code.trim()
    : null;

  if (cityCode && !ALLOWED_CITIES.has(cityCode)) {
    return jsonResponse(req, 400, { error: "INVALID_CITY" });
  }
  if (categoryCode && !ALLOWED_CATEGORIES.has(categoryCode)) {
    return jsonResponse(req, 400, { error: "INVALID_CATEGORY" });
  }

  const { data, error } = await auth.supabase.rpc("list_eligible_requests_for_provider", {
    p_city_code: cityCode,
    p_category_code: categoryCode,
  });

  if (error) return mapPgError(req, error);
  return jsonResponse(req, 200, { eligible_requests: data ?? [] });
});
