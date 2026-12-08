// Supabase Edge Function: kirim pesan WA darurat ke kontak darurat milik user yang login.
//
// Deploy:
//   supabase functions deploy send-emergency-wa
//   supabase secrets set FONNTE_TOKEN=xxxxx
//
// Contoh ini memakai Fonnte (https://fonnte.com). Ganti blok "kirim" bila memakai provider lain
// (mis. WhatsApp Cloud API) — cek dokumentasi provider untuk format request/response terbaru.
// Nomor tujuan SELALU diambil dari tabel profiles milik pemanggil, bukan dari body request.
import { createClient } from "jsr:@supabase/supabase-js@2";

const RATE_LIMIT_MS = 3 * 60 * 1000; // maks 1 pesan terkirim / 3 menit / user

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });

Deno.serve(async (req) => {
  if (req.method !== "POST") return json({ error: "method not allowed" }, 405);

  const supabase = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: req.headers.get("Authorization") ?? "" } } },
  );

  const { data: { user }, error: userErr } = await supabase.auth.getUser();
  if (userErr || !user) return json({ error: "unauthorized" }, 401);

  let message = "";
  try {
    message = String((await req.json())?.message ?? "").trim();
  } catch {
    return json({ error: "invalid json" }, 400);
  }
  if (!message || message.length > 1000) return json({ error: "invalid message" }, 400);

  const { data: profile, error: profErr } = await supabase
    .from("profiles")
    .select("emergency_contact_phone")
    .eq("id", user.id)
    .single();
  const phone = profile?.emergency_contact_phone as string | undefined;
  if (profErr || !phone) return json({ error: "no emergency contact" }, 422);

  const since = new Date(Date.now() - RATE_LIMIT_MS).toISOString();
  const { count } = await supabase
    .from("emergency_alerts")
    .select("id", { count: "exact", head: true })
    .eq("user_id", user.id)
    .eq("status", "sent")
    .gte("created_at", since);
  if ((count ?? 0) > 0) return json({ error: "rate limited" }, 429);

  // ---- kirim (Fonnte) ----
  let ok = false;
  try {
    const form = new FormData();
    form.append("target", phone);
    form.append("message", message);
    const res = await fetch("https://api.fonnte.com/send", {
      method: "POST",
      headers: { Authorization: Deno.env.get("FONNTE_TOKEN") ?? "" },
      body: form,
    });
    const result = await res.json().catch(() => ({}));
    ok = res.ok && result?.status !== false;
  } catch (_) {
    ok = false;
  }

  await supabase.from("emergency_alerts").insert({
    user_id: user.id,
    sent_to: phone,
    message,
    status: ok ? "sent" : "failed",
  });

  return ok ? json({ ok: true }) : json({ error: "provider failed" }, 502);
});
