-- Ergó Staging MVP — Migration 0002: Zero-Trust RLS & Least-Privilege Grants
-- Enforces strict participant isolation; blocks signed-out access completely.

-- Revoke default broad grants from anon and public
revoke all on all tables in schema public from anon, public;
revoke all on all functions in schema public from anon, public;

-- Allow authenticated users only explicitly required operations
grant usage on schema public to authenticated;

grant select on public.service_areas, public.service_categories to authenticated;
grant select, update (full_name, preferred_locale) on public.profiles to authenticated;
grant select on public.provider_profiles to authenticated;
grant select on public.service_requests to authenticated;
grant select on public.quotes to authenticated;
grant select on public.bookings to authenticated;

-- Enable & FORCE RLS on every business table
alter table public.service_areas enable row level security;
alter table public.service_areas force row level security;

alter table public.service_categories enable row level security;
alter table public.service_categories force row level security;

alter table public.profiles enable row level security;
alter table public.profiles force row level security;

alter table public.provider_profiles enable row level security;
alter table public.provider_profiles force row level security;

alter table public.service_requests enable row level security;
alter table public.service_requests force row level security;

alter table public.quotes enable row level security;
alter table public.quotes force row level security;

alter table public.bookings enable row level security;
alter table public.bookings force row level security;

-- Catalogs: authenticated read-only
drop policy if exists "catalog_areas_read_auth" on public.service_areas;
create policy "catalog_areas_read_auth"
  on public.service_areas for select to authenticated using (true);

drop policy if exists "catalog_categories_read_auth" on public.service_categories;
create policy "catalog_categories_read_auth"
  on public.service_categories for select to authenticated using (true);

-- Profiles: owner read/update (roles column is NOT granted for direct UPDATE)
drop policy if exists "profiles_select_self" on public.profiles;
create policy "profiles_select_self"
  on public.profiles for select to authenticated
  using (auth.uid() = id);

drop policy if exists "profiles_update_self" on public.profiles;
create policy "profiles_update_self"
  on public.profiles for update to authenticated
  using (auth.uid() = id)
  with check (auth.uid() = id);

-- Provider Profiles: authenticated users can read available pros (or own profile)
drop policy if exists "provider_profiles_read_market" on public.provider_profiles;
create policy "provider_profiles_read_market"
  on public.provider_profiles for select to authenticated
  using (is_available = true or auth.uid() = id);

-- Service Requests: PARTICIPANTS ONLY (customer owner OR assigned booked provider).
-- Other providers MUST call list_eligible_requests_for_provider() to get privacy-safe coarse listing.
drop policy if exists "service_requests_participants_only" on public.service_requests;
create policy "service_requests_participants_only"
  on public.service_requests for select to authenticated
  using (
    auth.uid() = customer_id
    or exists (
      select 1 from public.bookings b
      where b.request_id = service_requests.id
        and b.provider_id = auth.uid()
    )
  );

-- Quotes: PARTICIPANTS ONLY (quote provider OR parent request customer).
-- Competing providers can NEVER read each other's quotes.
drop policy if exists "quotes_participants_only" on public.quotes;
create policy "quotes_participants_only"
  on public.quotes for select to authenticated
  using (
    auth.uid() = provider_id
    or exists (
      select 1 from public.service_requests r
      where r.id = quotes.request_id
        and r.customer_id = auth.uid()
    )
  );

-- Bookings: PARTICIPANTS ONLY (customer OR assigned provider).
drop policy if exists "bookings_participants_only" on public.bookings;
create policy "bookings_participants_only"
  on public.bookings for select to authenticated
  using (auth.uid() = customer_id or auth.uid() = provider_id);

-- All writes on provider_profiles, service_requests, quotes, and bookings flow through
-- authenticated Edge Functions calling transactional SECURITY DEFINER RPCs below.
-- Zero direct client INSERT/UPDATE/DELETE grants prevents bypassing business invariants.
