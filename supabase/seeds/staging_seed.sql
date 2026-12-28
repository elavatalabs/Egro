-- =============================================================================
-- TEST-ONLY STAGING SEED (NEVER LOAD IN PRODUCTION)
-- =============================================================================
-- Prerequisites:
-- 1. Create two staging Auth users manually via Supabase Studio or Auth API:
--      Customer: customer-staging@example.invalid
--      Provider: provider-staging@example.invalid
-- 2. Replace the UUID placeholders below with their actual staging auth.users IDs.
-- 3. Run manually in the STAGING SQL Editor ONLY.
-- =============================================================================

-- Ensure this guard prevents accidental execution without explicit acknowledgement:
do $$
begin
  if current_setting('ergo.allow_staging_seed', true) is distinct from 'yes' then
    raise exception 'Refusing to load staging seed. Run: SET ergo.allow_staging_seed = ''yes''; first on STAGING only.';
  end if;
end $$;

-- Example provider profile (replace UUID before executing on staging):
-- insert into public.provider_profiles (
--   id, business_name, bio, city_code, neighborhoods, categories, callout_fee_eur_cents, is_available
-- ) values (
--   '00000000-0000-0000-0000-000000000002',
--   'Kolonaki Home Repairs (Staging Test)',
--   'Test-only staging provider record for Athens plumbing and repairs.',
--   'athens',
--   array['Kolonaki', 'Pangrati'],
--   array['plumbing', 'repairs'],
--   3500,
--   true
-- ) on conflict (id) do nothing;
--
-- update public.profiles
-- set roles = array['customer', 'provider']::text[]
-- where id = '00000000-0000-0000-0000-000000000002';
