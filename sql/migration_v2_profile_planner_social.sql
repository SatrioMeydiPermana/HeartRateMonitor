-- ============================================================================
-- MIGRASI V2: profil (username, tanggal lahir, foto), jurnal, to-do, rekap harian,
-- pertemanan, dan chat. Jalankan SEKALI di Supabase SQL Editor (database lama).
-- Urutan: schema.sql -> migration_emergency_contact.sql -> file ini.
-- ============================================================================

-- ---------------------------------------------------------------- 1. PROFIL
alter table public.profiles
  add column if not exists birth_date date,
  add column if not exists username   text,
  add column if not exists avatar_url text;

-- Akun lama: beri username otomatis (user_xxxxxxxx), bisa diganti di halaman Profil.
update public.profiles
set username = 'user_' || substr(replace(id::text, '-', ''), 1, 8)
where username is null;

alter table public.profiles alter column username set not null;
alter table public.profiles drop constraint if exists profiles_username_format;
alter table public.profiles
  add constraint profiles_username_format check (username ~ '^[a-z0-9_]{3,20}$');
create unique index if not exists profiles_username_uniq on public.profiles (lower(username));

-- Umur di kolom `age` otomatis dihitung dari birth_date (app juga menghitung ulang di sisi client,
-- jadi umur tidak basi walau profil tidak pernah diedit).
create or replace function public.profiles_sync_age()
returns trigger language plpgsql as $$
begin
  if new.birth_date is not null then
    if new.birth_date > current_date then
      raise exception 'Tanggal lahir tidak valid';
    end if;
    new.age := date_part('year', age(current_date, new.birth_date))::int;
  end if;
  return new;
end;
$$;

drop trigger if exists profiles_sync_age_trg on public.profiles;
create trigger profiles_sync_age_trg
  before insert or update of birth_date on public.profiles
  for each row execute function public.profiles_sync_age();

-- Sign-up: baca birth_date + username dari metadata (fallback aman untuk app versi lama).
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
declare
  v_username text := lower(nullif(new.raw_user_meta_data->>'username', ''));
begin
  if v_username is null then
    v_username := 'user_' || substr(replace(new.id::text, '-', ''), 1, 8);
  end if;
  insert into public.profiles
    (id, age, birth_date, username, full_name, emergency_contact_name, emergency_contact_phone)
  values (
    new.id,
    (new.raw_user_meta_data->>'age')::int,
    nullif(new.raw_user_meta_data->>'birth_date', '')::date,
    v_username,
    coalesce(new.raw_user_meta_data->>'full_name', ''),
    nullif(new.raw_user_meta_data->>'emergency_contact_name', ''),
    nullif(new.raw_user_meta_data->>'emergency_contact_phone', '')
  );
  return new;
end;
$$;

-- Bucket foto profil (publik untuk dibaca; hanya pemilik yang boleh menulis ke folder uid-nya).
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', true, 1048576, array['image/jpeg'])
on conflict (id) do nothing;

drop policy if exists "avatar: baca" on storage.objects;
drop policy if exists "avatar: upload milik sendiri" on storage.objects;
drop policy if exists "avatar: ubah milik sendiri" on storage.objects;
drop policy if exists "avatar: hapus milik sendiri" on storage.objects;

create policy "avatar: baca" on storage.objects
  for select using (bucket_id = 'avatars');
create policy "avatar: upload milik sendiri" on storage.objects
  for insert to authenticated
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "avatar: ubah milik sendiri" on storage.objects
  for update to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text)
  with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);
create policy "avatar: hapus milik sendiri" on storage.objects
  for delete to authenticated
  using (bucket_id = 'avatars' and (storage.foldername(name))[1] = auth.uid()::text);

-- ---------------------------------------------------------------- 2. JURNAL & TO-DO
create table if not exists public.journal_entries (
  id         bigint generated always as identity primary key,
  user_id    uuid not null default auth.uid() references auth.users(id) on delete cascade,
  entry_date date not null,
  mood       smallint check (mood between 1 and 5),
  title      text,
  body       text not null check (char_length(btrim(body)) > 0),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists journal_entries_user_date on public.journal_entries (user_id, entry_date desc);

create table if not exists public.todos (
  id           bigint generated always as identity primary key,
  user_id      uuid not null default auth.uid() references auth.users(id) on delete cascade,
  title        text not null check (char_length(btrim(title)) between 1 and 200),
  for_date     date not null,
  done         boolean not null default false,
  completed_at timestamptz,
  created_at   timestamptz not null default now()
);
create index if not exists todos_user_date on public.todos (user_id, for_date desc);

create or replace function public.touch_journal_updated_at()
returns trigger language plpgsql as $$
begin new.updated_at := now(); return new; end;
$$;
drop trigger if exists journal_touch on public.journal_entries;
create trigger journal_touch before update on public.journal_entries
  for each row execute function public.touch_journal_updated_at();

create or replace function public.todo_set_completed_at()
returns trigger language plpgsql as $$
begin
  if new.done and not old.done then new.completed_at := now();
  elsif not new.done then new.completed_at := null;
  end if;
  return new;
end;
$$;
drop trigger if exists todo_completed_trg on public.todos;
create trigger todo_completed_trg before update of done on public.todos
  for each row execute function public.todo_set_completed_at();

alter table public.journal_entries enable row level security;
alter table public.todos enable row level security;

drop policy if exists "jurnal: milik sendiri" on public.journal_entries;
create policy "jurnal: milik sendiri" on public.journal_entries
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists "todo: milik sendiri" on public.todos;
create policy "todo: milik sendiri" on public.todos
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- ---------------------------------------------------------------- 3. REKAP HARIAN (detak jantung)
-- Satu baris log = rata-rata 10 detik, jadi detik per state = jumlah baris x 10 (dihitung di app).
create or replace function public.daily_hr_summary(p_from date, p_to date, p_tz text)
returns table (
  day date, samples int, avg_bpm numeric, min_bpm int, max_bpm int,
  normal_samples int, exercise_samples int, danger_samples int
)
language sql stable set search_path = public as $$
  select
    (l.created_at at time zone p_tz)::date,
    count(*)::int,
    round(avg(l.bpm_value), 1),
    min(l.bpm_value),
    max(l.bpm_value),
    (count(*) filter (where l.detected_state = 'NORMAL'))::int,
    (count(*) filter (where l.detected_state = 'EXERCISE'))::int,
    (count(*) filter (where l.detected_state = 'DANGER'))::int
  from public.heart_rate_logs l
  where l.user_id = auth.uid()
    and l.created_at >= (p_from::timestamp at time zone p_tz)
    and l.created_at <  ((p_to + 1)::timestamp at time zone p_tz)
  group by 1
  order by 1 desc;
$$;

-- ---------------------------------------------------------------- 4. PERTEMANAN & CHAT
create table if not exists public.friendships (
  id           bigint generated always as identity primary key,
  requester_id uuid not null references auth.users(id) on delete cascade,
  addressee_id uuid not null references auth.users(id) on delete cascade,
  status       text not null default 'pending' check (status in ('pending', 'accepted')),
  created_at   timestamptz not null default now(),
  check (requester_id <> addressee_id)
);
create unique index if not exists friendships_pair_uniq
  on public.friendships (least(requester_id, addressee_id), greatest(requester_id, addressee_id));
create index if not exists friendships_addressee on public.friendships (addressee_id);

create table if not exists public.messages (
  id          bigint generated always as identity primary key,
  sender_id   uuid not null references auth.users(id) on delete cascade,
  receiver_id uuid not null references auth.users(id) on delete cascade,
  body        text not null check (char_length(btrim(body)) between 1 and 2000),
  created_at  timestamptz not null default now(),
  read_at     timestamptz
);
create index if not exists messages_pair_a on public.messages (sender_id, receiver_id, created_at desc);
create index if not exists messages_pair_b on public.messages (receiver_id, sender_id, created_at desc);

create or replace function public.are_friends(a uuid, b uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.friendships f
    where f.status = 'accepted'
      and ((f.requester_id = a and f.addressee_id = b) or (f.requester_id = b and f.addressee_id = a))
  );
$$;

alter table public.friendships enable row level security;
alter table public.messages enable row level security;

-- Friendship: hanya BACA langsung; semua perubahan lewat fungsi di bawah (tidak bisa dimanipulasi client).
drop policy if exists "teman: baca milik sendiri" on public.friendships;
create policy "teman: baca milik sendiri" on public.friendships
  for select using (auth.uid() in (requester_id, addressee_id));

drop policy if exists "pesan: baca milik sendiri" on public.messages;
create policy "pesan: baca milik sendiri" on public.messages
  for select using (auth.uid() in (sender_id, receiver_id));

drop policy if exists "pesan: kirim ke teman" on public.messages;
create policy "pesan: kirim ke teman" on public.messages
  for insert with check (sender_id = auth.uid() and public.are_friends(sender_id, receiver_id));

-- Cari user: hanya data publik (username, nama, foto), prefix username min. 3 huruf.
-- Sengaja lewat fungsi agar kolom sensitif (umur, nomor kontak darurat) tidak pernah terbaca user lain.
create or replace function public.search_users(p_query text)
returns table (id uuid, username text, full_name text, avatar_url text)
language sql stable security definer set search_path = public as $$
  select p.id, p.username, p.full_name, p.avatar_url
  from public.profiles p
  where auth.uid() is not null
    and p.id <> auth.uid()
    and char_length(btrim(p_query)) >= 3
    and p.username like
      replace(replace(replace(lower(btrim(p_query)), '\', '\\'), '%', '\%'), '_', '\_') || '%'
  order by p.username
  limit 10;
$$;

create or replace function public.send_friend_request(p_target uuid)
returns void language plpgsql security definer set search_path = public as $$
declare me uuid := auth.uid();
begin
  if me is null then raise exception 'Belum login'; end if;
  if p_target = me then raise exception 'Tidak bisa menambahkan diri sendiri'; end if;
  if not exists (select 1 from public.profiles where id = p_target) then
    raise exception 'User tidak ditemukan';
  end if;
  -- Kalau dia sudah pernah minta ke kita, langsung jadi teman.
  update public.friendships set status = 'accepted'
   where requester_id = p_target and addressee_id = me and status = 'pending';
  if found then return; end if;
  insert into public.friendships (requester_id, addressee_id) values (me, p_target)
  on conflict do nothing;
end;
$$;

create or replace function public.respond_friend_request(p_id bigint, p_accept boolean)
returns void language plpgsql security definer set search_path = public as $$
begin
  if p_accept then
    update public.friendships set status = 'accepted'
     where id = p_id and addressee_id = auth.uid() and status = 'pending';
  else
    delete from public.friendships
     where id = p_id and addressee_id = auth.uid() and status = 'pending';
  end if;
end;
$$;

-- Hapus teman / batalkan permintaan yang kita kirim.
create or replace function public.remove_friendship(p_id bigint)
returns void language plpgsql security definer set search_path = public as $$
begin
  delete from public.friendships
   where id = p_id and auth.uid() in (requester_id, addressee_id);
end;
$$;

-- Daftar teman + permintaan, lengkap dengan pesan terakhir & jumlah belum dibaca.
create or replace function public.my_friendships()
returns table (
  friendship_id bigint, status text, incoming boolean,
  user_id uuid, username text, full_name text, avatar_url text,
  unread bigint, last_message text, last_message_at timestamptz
)
language sql stable security definer set search_path = public as $$
  select
    f.id, f.status, (f.addressee_id = auth.uid()),
    p.id, p.username, p.full_name, p.avatar_url,
    coalesce(u.cnt, 0), lm.body, lm.created_at
  from public.friendships f
  join public.profiles p
    on p.id = case when f.requester_id = auth.uid() then f.addressee_id else f.requester_id end
  left join lateral (
    select count(*) as cnt from public.messages m
    where m.sender_id = p.id and m.receiver_id = auth.uid() and m.read_at is null
  ) u on true
  left join lateral (
    select m.body, m.created_at from public.messages m
    where (m.sender_id = auth.uid() and m.receiver_id = p.id)
       or (m.sender_id = p.id and m.receiver_id = auth.uid())
    order by m.created_at desc limit 1
  ) lm on true
  where auth.uid() in (f.requester_id, f.addressee_id)
  order by lm.created_at desc nulls last, p.username;
$$;

create or replace function public.get_conversation(p_other uuid, p_limit int default 200)
returns setof public.messages
language sql stable set search_path = public as $$
  select * from (
    select m.* from public.messages m
    where (m.sender_id = auth.uid() and m.receiver_id = p_other)
       or (m.sender_id = p_other and m.receiver_id = auth.uid())
    order by m.created_at desc
    limit p_limit
  ) t order by t.created_at asc;
$$;

create or replace function public.mark_conversation_read(p_other uuid)
returns void language sql security definer set search_path = public as $$
  update public.messages set read_at = now()
   where receiver_id = auth.uid() and sender_id = p_other and read_at is null;
$$;

-- Realtime untuk tabel pesan (RLS tetap berlaku: user hanya menerima pesan miliknya).
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'messages'
  ) then
    alter publication supabase_realtime add table public.messages;
  end if;
end $$;

-- Fungsi SECURITY DEFINER tidak boleh dipanggil user anonim.
revoke execute on function public.search_users(text) from public, anon;
revoke execute on function public.send_friend_request(uuid) from public, anon;
revoke execute on function public.respond_friend_request(bigint, boolean) from public, anon;
revoke execute on function public.remove_friendship(bigint) from public, anon;
revoke execute on function public.my_friendships() from public, anon;
revoke execute on function public.mark_conversation_read(uuid) from public, anon;
revoke execute on function public.are_friends(uuid, uuid) from public, anon;
grant execute on function public.search_users(text) to authenticated;
grant execute on function public.send_friend_request(uuid) to authenticated;
grant execute on function public.respond_friend_request(bigint, boolean) to authenticated;
grant execute on function public.remove_friendship(bigint) to authenticated;
grant execute on function public.my_friendships() to authenticated;
grant execute on function public.mark_conversation_read(uuid) to authenticated;
grant execute on function public.are_friends(uuid, uuid) to authenticated;
