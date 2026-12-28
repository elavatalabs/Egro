import {
  ALLOWED_CATEGORIES,
  ALLOWED_CITIES,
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

  let query = auth.supabase
    .from("provider_profiles")
    .select("id, business_name, bio, city_code, neighborhoods, categories, callout_fee_eur_cents, is_available, updated_at")
    .eq("is_available", true)
    .order("updated_at", { ascending: false });

  if (cityCode) {
    query = query.eq("city_code", cityCode);
  }
  if (categoryCode) {
    query = query.contains("categories", [categoryCode]);
  }

  const { data, error } = await query;
  if (error) return mapPgError(req, error);

  return jsonResponse(req, 200, { providers: data ?? [] });
});
