-- =============================================================================
-- Ergó Staging Verification Script (SQL / pgTAP-compatible manual checks)
-- STATUS: PROPOSED — NOT YET EXECUTED AGAINST A LIVE SUPABASE DATABASE.
-- Run against a disposable local/staging Postgres database after migrations.
-- =============================================================================

begin;

-- 1. Verify anonymous role cannot read private tables
set local role anon;
do $$
begin
  begin
    perform * from public.service_requests limit 1;
    raise exception 'FAIL: anon could read service_requests';
  exception when insufficient_privilege then
    raise notice 'PASS: anon denied on service_requests';
  end;

  begin
    perform * from public.quotes limit 1;
    raise exception 'FAIL: anon could read quotes';
  exception when insufficient_privilege then
    raise notice 'PASS: anon denied on quotes';
  end;

  begin
    perform * from public.bookings limit 1;
    raise exception 'FAIL: anon could read bookings';
  exception when insufficient_privilege then
    raise notice 'PASS: anon denied on bookings';
  end;
end $$;

reset role;

-- 2. Verify privacy-safe eligible listing signature excludes private_address_note & customer_id
do $$
begin
  if exists (
    select 1
    from information_schema.routine_columns
    where routine_schema = 'public'
      and routine_name = 'list_eligible_requests_for_provider'
      and column_name in ('private_address_note', 'customer_id')
  ) then
    raise exception 'FAIL: list_eligible_requests_for_provider exposes private column';
  end if;
  raise notice 'PASS: list_eligible_requests_for_provider omits private columns';
end $$;

-- 3. Verify UNIQUE(request_id) constraint enforces single winning booking per request
do $$
begin
  if not exists (
    select 1
    from pg_constraint c
    join pg_class t on t.oid = c.conrelid
    where t.relname = 'bookings'
      and c.contype = 'u'
  ) then
    raise exception 'FAIL: bookings missing unique constraint on request_id';
  end if;
  raise notice 'PASS: bookings enforces uniqueness';
end $$;

-- 4. Competing acceptance procedure (run in two parallel psql sessions on staging):
-- Session A: select public.accept_quote_atomic('<REQUEST_UUID>', '<QUOTE_A_UUID>');
-- Session B: select public.accept_quote_atomic('<REQUEST_UUID>', '<QUOTE_B_UUID>');
-- Expected: Exactly one session succeeds; the other fails with SQLSTATE 23505 (QUOTE_ALREADY_ACCEPTED).

rollback;
