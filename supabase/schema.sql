create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text not null,
  display_name text not null default '',
  role text not null default 'rider',
  emt_code text not null default upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8)),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.profiles add column if not exists role text not null default 'rider';
alter table public.profiles add column if not exists emt_code text not null default upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 8));
alter table public.profiles add column if not exists phone_number text;
alter table public.profiles add column if not exists organization text;
alter table public.profiles add column if not exists vehicle_id text;
create unique index if not exists profiles_emt_code_key on public.profiles (emt_code);

create table if not exists public.crashes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  lat double precision not null,
  lng double precision not null,
  speed_kmh real not null default 0,
  acceleration real not null default 0,
  status text not null default 'unacknowledged',
  created_at timestamptz not null default now()
);

create table if not exists public.emergency_contacts (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  phone_number text not null,
  label text not null default 'Emergency contact',
  created_at timestamptz not null default now(),
  unique (user_id, phone_number)
);

create table if not exists public.rider_emt_links (
  id uuid primary key default gen_random_uuid(),
  rider_id uuid not null references public.profiles(id) on delete cascade,
  emt_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'active',
  created_at timestamptz not null default now(),
  unique (rider_id, emt_id)
);

create table if not exists public.crash_broadcasts (
  id uuid primary key default gen_random_uuid(),
  crash_id uuid not null references public.crashes(id) on delete cascade,
  rider_id uuid not null references public.profiles(id) on delete cascade,
  emt_id uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'pending',
  response_status text not null default 'pending',
  created_at timestamptz not null default now(),
  acknowledged_at timestamptz,
  responder_note text,
  unique (crash_id, emt_id)
);

alter table public.crash_broadcasts add column if not exists response_status text not null default 'pending';
alter table public.crash_broadcasts add column if not exists responder_note text;

alter table public.profiles enable row level security;
alter table public.crashes enable row level security;
alter table public.emergency_contacts enable row level security;
alter table public.rider_emt_links enable row level security;
alter table public.crash_broadcasts enable row level security;

drop policy if exists "Users can read own profile" on public.profiles;
create policy "Users can read own profile"
on public.profiles for select
using (auth.uid() = id);

drop policy if exists "Users can insert own profile" on public.profiles;
create policy "Users can insert own profile"
on public.profiles for insert
with check (auth.uid() = id);

drop policy if exists "Users can update own profile" on public.profiles;
create policy "Users can update own profile"
on public.profiles for update
using (auth.uid() = id)
with check (auth.uid() = id);

drop policy if exists "Users can read own crashes" on public.crashes;
create policy "Users can read own crashes"
on public.crashes for select
using (auth.uid() = user_id);

drop policy if exists "Users can insert own crashes" on public.crashes;
create policy "Users can insert own crashes"
on public.crashes for insert
with check (auth.uid() = user_id);

drop policy if exists "Users can read own contacts" on public.emergency_contacts;
create policy "Users can read own contacts"
on public.emergency_contacts for select
using (auth.uid() = user_id);

drop policy if exists "Users can insert own contacts" on public.emergency_contacts;
create policy "Users can insert own contacts"
on public.emergency_contacts for insert
with check (auth.uid() = user_id);

drop policy if exists "Users can update own contacts" on public.emergency_contacts;
create policy "Users can update own contacts"
on public.emergency_contacts for update
using (auth.uid() = user_id)
with check (auth.uid() = user_id);

drop policy if exists "Users can delete own contacts" on public.emergency_contacts;
create policy "Users can delete own contacts"
on public.emergency_contacts for delete
using (auth.uid() = user_id);

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (id, email, display_name)
  values (
    new.id,
    coalesce(new.email, ''),
    coalesce(new.raw_user_meta_data ->> 'display_name', '')
  )
  on conflict (id) do update
  set
    email = excluded.email,
    display_name = excluded.display_name,
    updated_at = now();
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
after insert on auth.users
for each row execute function public.handle_new_user();

drop policy if exists "Riders can read own EMT links" on public.rider_emt_links;
create policy "Riders can read own EMT links"
on public.rider_emt_links for select
using (auth.uid() = rider_id or auth.uid() = emt_id);

drop policy if exists "Riders can insert own EMT links" on public.rider_emt_links;
create policy "Riders can insert own EMT links"
on public.rider_emt_links for insert
with check (auth.uid() = rider_id);

drop policy if exists "Riders can delete own EMT links" on public.rider_emt_links;
create policy "Riders can delete own EMT links"
on public.rider_emt_links for delete
using (auth.uid() = rider_id);

drop policy if exists "Users can read assigned broadcasts" on public.crash_broadcasts;
create policy "Users can read assigned broadcasts"
on public.crash_broadcasts for select
using (auth.uid() = rider_id or auth.uid() = emt_id);

drop policy if exists "EMTs can acknowledge own broadcasts" on public.crash_broadcasts;
create policy "EMTs can acknowledge own broadcasts"
on public.crash_broadcasts for update
using (auth.uid() = emt_id)
with check (auth.uid() = emt_id);

create or replace function public.link_emt_by_code(target_emt_code text)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  target_emt_id uuid;
  link_id uuid;
begin
  select id
  into target_emt_id
  from public.profiles
  where upper(emt_code) = upper(target_emt_code)
  limit 1;

  if target_emt_id is null then
    raise exception 'No user found for that EMT code';
  end if;

  if target_emt_id = auth.uid() then
    raise exception 'You cannot link your own account';
  end if;

  insert into public.rider_emt_links (rider_id, emt_id)
  values (auth.uid(), target_emt_id)
  on conflict (rider_id, emt_id) do update
  set status = 'active'
  returning id into link_id;

  return link_id;
end;
$$;

create or replace function public.get_my_emt_code()
returns text
language sql
security definer
set search_path = public
as $$
  select emt_code from public.profiles where id = auth.uid();
$$;

create or replace function public.broadcast_crash_to_linked_emts()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.crash_broadcasts (crash_id, rider_id, emt_id)
  select new.id, new.user_id, links.emt_id
  from public.rider_emt_links links
  where links.rider_id = new.user_id
    and links.status = 'active'
  on conflict (crash_id, emt_id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_crash_created_broadcast on public.crashes;
create trigger on_crash_created_broadcast
after insert on public.crashes
for each row execute function public.broadcast_crash_to_linked_emts();

create or replace function public.get_my_profile()
returns table (
  id uuid,
  email text,
  display_name text,
  role text,
  emt_code text,
  phone_number text,
  organization text,
  vehicle_id text
)
language sql
security definer
set search_path = public
as $$
  select
    profiles.id,
    profiles.email,
    profiles.display_name,
    profiles.role,
    profiles.emt_code,
    profiles.phone_number,
    profiles.organization,
    profiles.vehicle_id
  from public.profiles
  where profiles.id = auth.uid();
$$;

create or replace function public.get_my_broadcasts()
returns table (
  broadcast_id uuid,
  crash_id uuid,
  rider_id uuid,
  rider_name text,
  rider_email text,
  rider_phone text,
  lat double precision,
  lng double precision,
  speed_kmh real,
  acceleration real,
  crash_status text,
  broadcast_status text,
  response_status text,
  created_at timestamptz,
  acknowledged_at timestamptz
)
language sql
security definer
set search_path = public
as $$
  select
    broadcasts.id as broadcast_id,
    crashes.id as crash_id,
    crashes.user_id as rider_id,
    profiles.display_name as rider_name,
    profiles.email as rider_email,
    profiles.phone_number as rider_phone,
    crashes.lat,
    crashes.lng,
    crashes.speed_kmh,
    crashes.acceleration,
    crashes.status as crash_status,
    broadcasts.status as broadcast_status,
    broadcasts.response_status,
    crashes.created_at,
    broadcasts.acknowledged_at
  from public.crash_broadcasts broadcasts
  join public.crashes crashes on crashes.id = broadcasts.crash_id
  join public.profiles profiles on profiles.id = crashes.user_id
  where broadcasts.emt_id = auth.uid()
  order by crashes.created_at desc
  limit 50;
$$;

create or replace function public.update_broadcast_response(
  target_broadcast_id uuid,
  target_response_status text,
  target_note text default null
)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  update public.crash_broadcasts
  set
    status = case
      when target_response_status in ('acknowledged', 'on_the_way', 'resolved') then 'acknowledged'
      else status
    end,
    response_status = target_response_status,
    responder_note = target_note,
    acknowledged_at = case
      when acknowledged_at is null and target_response_status in ('acknowledged', 'on_the_way', 'resolved') then now()
      else acknowledged_at
    end
  where id = target_broadcast_id
    and emt_id = auth.uid();

  if not found then
    raise exception 'Broadcast not found';
  end if;
end;
$$;
