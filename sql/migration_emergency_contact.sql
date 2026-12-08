-- Migrasi untuk database yang SUDAH dibuat dengan schema.sql versi lama.
-- Jalankan sekali di Supabase SQL Editor.

alter table public.profiles
  add column if not exists emergency_contact_name  text,
  add column if not exists emergency_contact_phone text;

alter table public.profiles
  drop constraint if exists profiles_emergency_contact_phone_check;
alter table public.profiles
  add constraint profiles_emergency_contact_phone_check
  check (emergency_contact_phone ~ '^628[0-9]{8,11}$');

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id, age, full_name, emergency_contact_name, emergency_contact_phone)
  values (
    new.id,
    (new.raw_user_meta_data->>'age')::int,
    coalesce(new.raw_user_meta_data->>'full_name', ''),
    nullif(new.raw_user_meta_data->>'emergency_contact_name', ''),
    nullif(new.raw_user_meta_data->>'emergency_contact_phone', '')
  );
  return new;
end;
$$;

create table if not exists public.emergency_alerts (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references auth.users(id) on delete cascade,
  sent_to    text not null,
  message    text not null,
  status     text not null check (status in ('sent', 'failed')),
  created_at timestamptz not null default now()
);
create index if not exists emergency_alerts_user_created_idx
  on public.emergency_alerts (user_id, created_at desc);
alter table public.emergency_alerts enable row level security;
drop policy if exists "alert: baca milik sendiri" on public.emergency_alerts;
create policy "alert: baca milik sendiri" on public.emergency_alerts
  for select using (auth.uid() = user_id);
drop policy if exists "alert: insert milik sendiri" on public.emergency_alerts;
create policy "alert: insert milik sendiri" on public.emergency_alerts
  for insert with check (auth.uid() = user_id);
