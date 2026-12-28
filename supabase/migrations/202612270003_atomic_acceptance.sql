-- Ergó Staging MVP — Migration 0003: Transactional Business RPCs & Atomic Quote Acceptance
-- Every function validates auth.uid() directly, sets search_path = public, and never trusts client user IDs.

-- 1. Upsert Provider Skill Profile & grant 'provider' role to the authenticated account
create or replace function public.upsert_provider_profile_atomic(
  p_business_name text,
  p_bio text,
  p_city_code text,
  p_neighborhoods text[],
  p_categories text[],
  p_callout_fee_eur_cents integer,
  p_is_available boolean default true
)
returns public.provider_profiles
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_allowed_neighborhoods text[];
  v_result public.provider_profiles;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  if p_business_name is null or char_length(trim(p_business_name)) < 2 then
    raise exception 'INVALID_BUSINESS_NAME' using errcode = '22023';
  end if;

  select neighborhoods into v_allowed_neighborhoods
  from public.service_areas
  where code = p_city_code;

  if v_allowed_neighborhoods is null then
    raise exception 'INVALID_CITY' using errcode = '22023';
  end if;

  if p_neighborhoods is null or cardinality(p_neighborhoods) = 0
     or not (p_neighborhoods <@ v_allowed_neighborhoods) then
    raise exception 'INVALID_NEIGHBORHOODS' using errcode = '22023';
  end if;

  if p_categories is null or cardinality(p_categories) = 0
     or not (p_categories <@ array['cleaning','plumbing','electrical','moving','painting','repairs']::text[]) then
    raise exception 'INVALID_CATEGORIES' using errcode = '22023';
  end if;

  if p_callout_fee_eur_cents is null or p_callout_fee_eur_cents < 100 or p_callout_fee_eur_cents > 500000 then
    raise exception 'INVALID_CALLOUT_FEE' using errcode = '22023';
  end if;

  insert into public.provider_profiles (
    id, business_name, bio, city_code, neighborhoods, categories, callout_fee_eur_cents, is_available
  ) values (
    v_uid,
    trim(p_business_name),
    left(coalesce(trim(p_bio), ''), 600),
    p_city_code,
    p_neighborhoods,
    p_categories,
    p_callout_fee_eur_cents,
    coalesce(p_is_available, true)
  )
  on conflict (id) do update set
    business_name = excluded.business_name,
    bio = excluded.bio,
    city_code = excluded.city_code,
    neighborhoods = excluded.neighborhoods,
    categories = excluded.categories,
    callout_fee_eur_cents = excluded.callout_fee_eur_cents,
    is_available = excluded.is_available
  returning * into v_result;

  -- Safely authorize provider role on the user's profile
  insert into public.profiles (id, roles)
  values (v_uid, array['customer', 'provider']::text[])
  on conflict (id) do update set
    roles = case
      when 'provider' = any(public.profiles.roles) then public.profiles.roles
      else array_append(public.profiles.roles, 'provider')
    end;

  return v_result;
end;
$$;

-- 2. Create Service Request
create or replace function public.create_service_request_atomic(
  p_category_code text,
  p_city_code text,
  p_neighborhood text,
  p_title text,
  p_scope_summary text,
  p_private_address_note text,
  p_preferred_date date,
  p_budget_min_cents integer,
  p_budget_max_cents integer
)
returns public.service_requests
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_allowed_neighborhoods text[];
  v_result public.service_requests;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  select neighborhoods into v_allowed_neighborhoods
  from public.service_areas
  where code = p_city_code;

  if v_allowed_neighborhoods is null or not (p_neighborhood = any(v_allowed_neighborhoods)) then
    raise exception 'INVALID_AREA' using errcode = '22023';
  end if;

  if not exists (select 1 from public.service_categories where code = p_category_code) then
    raise exception 'INVALID_CATEGORY' using errcode = '22023';
  end if;

  if p_preferred_date is null or p_preferred_date < current_date - 1 then
    raise exception 'INVALID_DATE' using errcode = '22023';
  end if;

  if p_budget_min_cents < 100 or p_budget_max_cents < p_budget_min_cents then
    raise exception 'INVALID_BUDGET' using errcode = '22023';
  end if;

  insert into public.service_requests (
    customer_id, category_code, city_code, neighborhood,
    title, scope_summary, private_address_note, preferred_date,
    budget_min_cents, budget_max_cents, status
  ) values (
    v_uid,
    p_category_code,
    p_city_code,
    p_neighborhood,
    trim(p_title),
    trim(p_scope_summary),
    left(coalesce(trim(p_private_address_note), ''), 300),
    p_preferred_date,
    p_budget_min_cents,
    p_budget_max_cents,
    'open'
  )
  returning * into v_result;

  return v_result;
end;
$$;

-- 3. Privacy-Safe Eligible Request Listing for Providers
-- NEVER returns private_address_note, customer_id, or customer email/name.
create or replace function public.list_eligible_requests_for_provider(
  p_city_code text default null,
  p_category_code text default null
)
returns table (
  request_id uuid,
  category_code text,
  city_code text,
  neighborhood text,
  title text,
  scope_summary text,
  preferred_date date,
  budget_min_cents integer,
  budget_max_cents integer,
  created_at timestamptz,
  already_quoted boolean
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_provider public.provider_profiles;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  select * into v_provider
  from public.provider_profiles
  where id = v_uid;

  if v_provider.id is null then
    raise exception 'PROVIDER_PROFILE_REQUIRED' using errcode = '42501';
  end if;

  return query
  select
    r.id as request_id,
    r.category_code,
    r.city_code,
    r.neighborhood,
    r.title,
    r.scope_summary,
    r.preferred_date,
    r.budget_min_cents,
    r.budget_max_cents,
    r.created_at,
    exists (
      select 1 from public.quotes q
      where q.request_id = r.id and q.provider_id = v_uid
    ) as already_quoted
  from public.service_requests r
  where r.status = 'open'
    and r.customer_id <> v_uid
    and r.city_code = v_provider.city_code
    and r.category_code = any(v_provider.categories)
    and (p_city_code is null or r.city_code = p_city_code)
    and (p_category_code is null or r.category_code = p_category_code)
  order by r.created_at desc;
end;
$$;

-- 4. Submit Quote (validates provider eligibility & prevents self-quoting)
create or replace function public.submit_quote_atomic(
  p_request_id uuid,
  p_amount_cents integer,
  p_estimated_hours numeric default null,
  p_message text default ''
)
returns public.quotes
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_provider public.provider_profiles;
  v_req public.service_requests;
  v_quote public.quotes;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  select * into v_provider from public.provider_profiles where id = v_uid;
  if v_provider.id is null then
    raise exception 'PROVIDER_PROFILE_REQUIRED' using errcode = '42501';
  end if;

  select * into v_req from public.service_requests where id = p_request_id for share;
  if v_req.id is null then
    raise exception 'REQUEST_NOT_FOUND' using errcode = 'P0002';
  end if;

  if v_req.status <> 'open' then
    raise exception 'REQUEST_NOT_OPEN' using errcode = 'P0001';
  end if;

  if v_req.customer_id = v_uid then
    raise exception 'CANNOT_QUOTE_OWN_REQUEST' using errcode = '42501';
  end if;

  if v_req.city_code <> v_provider.city_code
     or not (v_req.category_code = any(v_provider.categories)) then
    raise exception 'NOT_ELIGIBLE_FOR_REQUEST' using errcode = '42501';
  end if;

  if p_amount_cents < 100 or p_amount_cents > 5000000 then
    raise exception 'INVALID_AMOUNT' using errcode = '22023';
  end if;

  if p_message is null or char_length(trim(p_message)) < 4 then
    raise exception 'INVALID_MESSAGE' using errcode = '22023';
  end if;

  insert into public.quotes (request_id, provider_id, amount_cents, estimated_hours, message, status)
  values (p_request_id, v_uid, p_amount_cents, p_estimated_hours, trim(p_message), 'pending')
  on conflict (request_id, provider_id) do update set
    amount_cents = excluded.amount_cents,
    estimated_hours = excluded.estimated_hours,
    message = excluded.message
  where public.quotes.status = 'pending'
  returning * into v_quote;

  if v_quote.id is null then
    raise exception 'QUOTE_ALREADY_FINALIZED' using errcode = 'P0001';
  end if;

  return v_quote;
end;
$$;

-- 5. ATOMIC QUOTE ACCEPTANCE (prevents double-booking under concurrent requests)
create or replace function public.accept_quote_atomic(
  p_request_id uuid,
  p_quote_id uuid
)
returns public.bookings
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_req public.service_requests;
  v_quote public.quotes;
  v_booking public.bookings;
  v_ref text;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  -- Serialize competing acceptance attempts for the same request
  select * into v_req
  from public.service_requests
  where id = p_request_id
  for update;

  if v_req.id is null then
    raise exception 'REQUEST_NOT_FOUND' using errcode = 'P0002';
  end if;

  if v_req.customer_id <> v_uid then
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if v_req.status <> 'open' or v_req.accepted_quote_id is not null then
    raise exception 'QUOTE_ALREADY_ACCEPTED' using errcode = '23505';
  end if;

  select * into v_quote
  from public.quotes
  where id = p_quote_id and request_id = p_request_id
  for update;

  if v_quote.id is null then
    raise exception 'QUOTE_NOT_FOUND' using errcode = 'P0002';
  end if;

  if v_quote.status <> 'pending' then
    raise exception 'QUOTE_NOT_PENDING' using errcode = '23505';
  end if;

  -- Mark winning quote accepted; reject all other open quotes atomically
  update public.quotes
  set status = 'accepted'
  where id = p_quote_id;

  update public.quotes
  set status = 'rejected'
  where request_id = p_request_id
    and id <> p_quote_id
    and status = 'pending';

  update public.service_requests
  set status = 'booked',
      accepted_quote_id = p_quote_id
  where id = p_request_id;

  v_ref := 'ERG-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8));

  insert into public.bookings (
    reference_code,
    request_id,
    quote_id,
    customer_id,
    provider_id,
    agreed_amount_cents,
    status,
    status_history
  ) values (
    v_ref,
    p_request_id,
    p_quote_id,
    v_req.customer_id,
    v_quote.provider_id,
    v_quote.amount_cents,
    'confirmed',
    jsonb_build_array(
      jsonb_build_object(
        'status', 'confirmed',
        'actor_role', 'customer',
        'at', now()
      )
    )
  )
  returning * into v_booking;

  return v_booking;
end;
$$;

-- 6. Booking Status Transitions (strict state machine & participant role check)
create or replace function public.transition_booking_status_atomic(
  p_booking_id uuid,
  p_next_status text
)
returns public.bookings
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_booking public.bookings;
  v_actor_role text;
  v_allowed boolean := false;
begin
  if v_uid is null then
    raise exception 'UNAUTHORIZED' using errcode = '28000';
  end if;

  select * into v_booking
  from public.bookings
  where id = p_booking_id
  for update;

  if v_booking.id is null then
    raise exception 'BOOKING_NOT_FOUND' using errcode = 'P0002';
  end if;

  if v_uid = v_booking.provider_id then
    v_actor_role := 'provider';
  elsif v_uid = v_booking.customer_id then
    v_actor_role := 'customer';
  else
    raise exception 'FORBIDDEN' using errcode = '42501';
  end if;

  if v_booking.status = 'confirmed' and p_next_status = 'scheduled' and v_actor_role = 'provider' then
    v_allowed := true;
  elsif v_booking.status = 'scheduled' and p_next_status = 'in_progress' and v_actor_role = 'provider' then
    v_allowed := true;
  elsif v_booking.status = 'in_progress' and p_next_status = 'completed' then
    v_allowed := true;
  elsif v_booking.status in ('confirmed', 'scheduled', 'in_progress') and p_next_status = 'cancelled' then
    v_allowed := true;
  end if;

  if not v_allowed then
    raise exception 'INVALID_STATUS_TRANSITION' using errcode = '22023';
  end if;

  update public.bookings
  set status = p_next_status,
      status_history = status_history || jsonb_build_array(
        jsonb_build_object(
          'status', p_next_status,
          'actor_role', v_actor_role,
          'at', now()
        )
      )
  where id = p_booking_id
  returning * into v_booking;

  return v_booking;
end;
$$;

-- Restrict RPC execution strictly to authenticated users (never anon/public)
revoke all on function public.upsert_provider_profile_atomic(text, text, text, text[], text[], integer, boolean) from anon, public;
revoke all on function public.create_service_request_atomic(text, text, text, text, text, text, date, integer, integer) from anon, public;
revoke all on function public.list_eligible_requests_for_provider(text, text) from anon, public;
revoke all on function public.submit_quote_atomic(uuid, integer, numeric, text) from anon, public;
revoke all on function public.accept_quote_atomic(uuid, uuid) from anon, public;
revoke all on function public.transition_booking_status_atomic(uuid, text) from anon, public;

grant execute on function public.upsert_provider_profile_atomic(text, text, text, text[], text[], integer, boolean) to authenticated;
grant execute on function public.create_service_request_atomic(text, text, text, text, text, text, date, integer, integer) to authenticated;
grant execute on function public.list_eligible_requests_for_provider(text, text) to authenticated;
grant execute on function public.submit_quote_atomic(uuid, integer, numeric, text) to authenticated;
grant execute on function public.accept_quote_atomic(uuid, uuid) to authenticated;
grant execute on function public.transition_booking_status_atomic(uuid, text) to authenticated;
