-- Ergó Staging MVP — Migration 0001: Initial Schema
-- Safe to apply on a fresh staging Supabase Postgres database.
-- No personal records, no production secrets, no payment tables.

create extension if not exists pgcrypto;

-- 1. Reference Catalogs
create table if not exists public.service_areas (
  code text primary key check (code in ('athens', 'thessaloniki')),
  name_en text not null,
  name_el text not null,
  neighborhoods text[] not null check (cardinality(neighborhoods) > 0)
);

insert into public.service_areas (code, name_en, name_el, neighborhoods) values
  (
    'athens',
    'Athens',
    'Αθήνα',
    array['Kolonaki', 'Pangrati', 'Marousi', 'Kifisia', 'Glyfada', 'Piraeus', 'Peristeri', 'Nea Smyrni']
  ),
  (
    'thessaloniki',
    'Thessaloniki',
    'Θεσσαλονίκη',
    array['Center', 'Kalamaria', 'Toumba', 'Panorama', 'Evosmos', 'Stavroupoli']
  )
on conflict (code) do update set
  name_en = excluded.name_en,
  name_el = excluded.name_el,
  neighborhoods = excluded.neighborhoods;

create table if not exists public.service_categories (
  code text primary key check (code in ('cleaning', 'plumbing', 'electrical', 'moving', 'painting', 'repairs')),
  name_en text not null,
  name_el text not null,
  sort_order integer not null
);

insert into public.service_categories (code, name_en, name_el, sort_order) values
  ('cleaning',   'Cleaning',   'Καθαρισμός',     1),
  ('plumbing',   'Plumbing',   'Υδραυλικά',      2),
  ('electrical', 'Electrical', 'Ηλεκτρολογικά',  3),
  ('moving',     'Moving',     'Μετακομίσεις',   4),
  ('painting',   'Painting',   'Βαψίματα',       5),
  ('repairs',    'Repairs',    'Επισκευές',      6)
on conflict (code) do update set
  name_en = excluded.name_en,
  name_el = excluded.name_el,
  sort_order = excluded.sort_order;

-- 2. User Profiles (1:1 with auth.users; roles granted server-side only)
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  full_name text not null default '' check (char_length(full_name) <= 120),
  roles text[] not null default array['customer']::text[]
    check (roles <@ array['customer', 'provider']::text[] and cardinality(roles) >= 1),
  preferred_locale text not null default 'en' check (preferred_locale in ('en', 'el')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 3. Provider Skill Profiles
create table if not exists public.provider_profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  business_name text not null check (char_length(trim(business_name)) between 2 and 120),
  bio text not null default '' check (char_length(bio) <= 600),
  city_code text not null references public.service_areas(code),
  neighborhoods text[] not null check (cardinality(neighborhoods) >= 1),
  categories text[] not null check (
    cardinality(categories) >= 1
    and categories <@ array['cleaning', 'plumbing', 'electrical', 'moving', 'painting', 'repairs']::text[]
  ),
  callout_fee_eur_cents integer not null check (callout_fee_eur_cents between 100 and 500000),
  is_available boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_provider_profiles_city_available
  on public.provider_profiles (city_code, is_available);
create index if not exists idx_provider_profiles_categories_gin
  on public.provider_profiles using gin (categories);

-- 4. Service Requests (private_address_note is strictly participants-only)
create table if not exists public.service_requests (
  id uuid primary key default gen_random_uuid(),
  customer_id uuid not null references auth.users(id) on delete cascade,
  category_code text not null references public.service_categories(code),
  city_code text not null references public.service_areas(code),
  neighborhood text not null check (char_length(trim(neighborhood)) between 2 and 80),
  title text not null check (char_length(trim(title)) between 4 and 120),
  scope_summary text not null check (char_length(trim(scope_summary)) between 12 and 1200),
  private_address_note text not null default '' check (char_length(private_address_note) <= 300),
  preferred_date date not null,
  budget_min_cents integer not null check (budget_min_cents >= 100),
  budget_max_cents integer not null check (budget_max_cents >= budget_min_cents and budget_max_cents <= 5000000),
  status text not null default 'open' check (status in ('open', 'booked', 'cancelled')),
  accepted_quote_id uuid null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_service_requests_customer
  on public.service_requests (customer_id, created_at desc);
create index if not exists idx_service_requests_eligible
  on public.service_requests (city_code, category_code, status, created_at desc);

-- 5. Quotes (one active quote per provider per request)
create table if not exists public.quotes (
  id uuid primary key default gen_random_uuid(),
  request_id uuid not null references public.service_requests(id) on delete cascade,
  provider_id uuid not null references public.provider_profiles(id) on delete cascade,
  amount_cents integer not null check (amount_cents between 100 and 5000000),
  estimated_hours numeric(5, 1) null check (estimated_hours is null or (estimated_hours > 0 and estimated_hours <= 500)),
  message text not null check (char_length(trim(message)) between 4 and 1000),
  status text not null default 'pending' check (status in ('pending', 'accepted', 'rejected', 'withdrawn')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (request_id, provider_id)
);

create index if not exists idx_quotes_request on public.quotes (request_id, created_at desc);
create index if not exists idx_quotes_provider on public.quotes (provider_id, created_at desc);

-- Deferred FK from service_requests.accepted_quote_id to quotes.id
do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'fk_service_requests_accepted_quote'
  ) then
    alter table public.service_requests
      add constraint fk_service_requests_accepted_quote
      foreign key (accepted_quote_id) references public.quotes(id) on delete set null;
  end if;
end $$;

-- 6. Bookings (UNIQUE(request_id) enforces single winning quote at DB level)
create table if not exists public.bookings (
  id uuid primary key default gen_random_uuid(),
  reference_code text not null unique,
  request_id uuid not null unique references public.service_requests(id) on delete restrict,
  quote_id uuid not null unique references public.quotes(id) on delete restrict,
  customer_id uuid not null references auth.users(id) on delete restrict,
  provider_id uuid not null references public.provider_profiles(id) on delete restrict,
  agreed_amount_cents integer not null check (agreed_amount_cents between 100 and 5000000),
  status text not null default 'confirmed'
    check (status in ('confirmed', 'scheduled', 'in_progress', 'completed', 'cancelled')),
  status_history jsonb not null default '[]'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_bookings_customer on public.bookings (customer_id, created_at desc);
create index if not exists idx_bookings_provider on public.bookings (provider_id, created_at desc);

-- 7. Updated-at trigger helper
create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists trg_profiles_updated_at on public.profiles;
create trigger trg_profiles_updated_at before update on public.profiles
  for each row execute function public.set_updated_at();

drop trigger if exists trg_provider_profiles_updated_at on public.provider_profiles;
create trigger trg_provider_profiles_updated_at before update on public.provider_profiles
  for each row execute function public.set_updated_at();

drop trigger if exists trg_service_requests_updated_at on public.service_requests;
create trigger trg_service_requests_updated_at before update on public.service_requests
  for each row execute function public.set_updated_at();

drop trigger if exists trg_quotes_updated_at on public.quotes;
create trigger trg_quotes_updated_at before update on public.quotes
  for each row execute function public.set_updated_at();

drop trigger if exists trg_bookings_updated_at on public.bookings;
create trigger trg_bookings_updated_at before update on public.bookings
  for each row execute function public.set_updated_at();

-- 8. Safe profile provisioning on Auth user creation (always starts as 'customer')
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_name text;
begin
  v_name := coalesce(nullif(trim(new.raw_user_meta_data ->> 'full_name'), ''), split_part(new.email, '@', 1));
  insert into public.profiles (id, full_name, roles, preferred_locale)
  values (
    new.id,
    left(v_name, 120),
    array['customer']::text[],
    case when (new.raw_user_meta_data ->> 'preferred_locale') = 'el' then 'el' else 'en' end
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();
