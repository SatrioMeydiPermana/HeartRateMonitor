-- Jalankan di Supabase SQL Editor

create table public.profiles (
  id        uuid primary key references auth.users(id) on delete cascade,
  age       int  not null check (age between 5 and 120),
  full_name text not null,
  -- kontak darurat (nomor WA format 628xxxxxxxxx). Nullable agar akun lama tetap valid;
  -- aplikasi mewajibkannya saat registrasi.
  emergency_contact_name  text,
  emergency_contact_phone text check (emergency_contact_phone ~ '^628[0-9]{8,11}$')
);

create table public.heart_rate_logs (
  id             bigint generated always as identity primary key,
  user_id        uuid not null references auth.users(id) on delete cascade,
  bpm_value      int  not null check (bpm_value between 20 and 250),
  detected_state text not null,
  created_at     timestamptz not null default now()
);
create index on public.heart_rate_logs (user_id, created_at desc);

-- Row Level Security
alter table public.profiles enable row level security;
alter table public.heart_rate_logs enable row level security;

create policy "profil: baca milik sendiri" on public.profiles
  for select using (auth.uid() = id);
create policy "profil: ubah milik sendiri" on public.profiles
  for update using (auth.uid() = id);

create policy "log: baca milik sendiri" on public.heart_rate_logs
  for select using (auth.uid() = user_id);
create policy "log: insert milik sendiri" on public.heart_rate_logs
  for insert with check (auth.uid() = user_id);

-- Profil dibuat otomatis dari metadata saat sign-up.
-- Dengan trigger ini register tetap jalan walau "Confirm email" aktif
-- (saat itu belum ada session sehingga insert dari client akan ditolak RLS).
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

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Audit + pembatas laju pesan darurat (ditulis oleh Edge Function send-emergency-wa
-- memakai JWT user, jadi RLS berlaku).
create table public.emergency_alerts (
  id         bigint generated always as identity primary key,
  user_id    uuid not null references auth.users(id) on delete cascade,
  sent_to    text not null,
  message    text not null,
  status     text not null check (status in ('sent', 'failed')),
  created_at timestamptz not null default now()
);
create index on public.emergency_alerts (user_id, created_at desc);
alter table public.emergency_alerts enable row level security;
create policy "alert: baca milik sendiri" on public.emergency_alerts
  for select using (auth.uid() = user_id);
create policy "alert: insert milik sendiri" on public.emergency_alerts
  for insert with check (auth.uid() = user_id);
