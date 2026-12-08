"""
Rekam data ASLI dari sensor ESP32-C3 + AD8232 lewat BLE ke CSV berlabel (untuk train_model.py --csv).
Berjalan di laptop (bukan di aplikasi Android), jadi UI aplikasi tidak berubah.

  pip install bleak
  python record_data.py --age 20 --label NORMAL   --minutes 3 --session duduk1
  python record_data.py --age 20 --label EXERCISE --minutes 3 --session jogging1
  python record_data.py --age 20 --label DANGER   --minutes 1 --session sprint1

Satu baris CSV = satu window (15 detik BPM @1Hz + 300 sampel ECG terakhir), 1 baris / detik.
Kolom: mean_bpm,std_bpm,delta_bpm,hr_ratio,ecg_std,ecg_range,label,session
Gunakan --session berbeda untuk tiap rekaman: train_model.py memisahkan data uji per sesi
(window yang tumpang tindih dalam satu sesi tidak boleh bocor ke data uji).

Panduan label (label = KONDISI YANG ANDA JALANI saat merekam, bukan tebakan sistem):
  NORMAL   duduk, berdiri, jalan santai
  EXERCISE jogging, naik tangga cepat, olahraga sedang-berat
  DANGER   usaha maksimal hingga >90% Max HR (220 - umur). Lakukan HANYA bila sehat dan aman,
           berhenti jika pusing/nyeri dada/sesak. Data ini = kerja keras, BUKAN kondisi medis berbahaya.

Prototipe peringatan dini — BUKAN alat diagnosis medis.
"""
import argparse
import asyncio
import csv
import time
from collections import deque
from pathlib import Path

from bleak import BleakClient, BleakScanner

from hr_features import BPM_MAX, BPM_MIN, CLASSES, FEATURES, extract_features, max_hr
from synthetic_data import WINDOW  # panjang window (15)

# Harus sama dengan BleConfig di aplikasi / firmware
SERVICE_UUID = "4fa86970-43ac-11ed-b878-0242ac120002"
CHAR_UUID = "beb5483e-36e1-4688-b7f5-ea07361b26a8"
DEVICE_NAME = "ECG_Monitor_C3"


async def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--age", type=int, required=True)
    ap.add_argument("--label", choices=CLASSES, required=True)
    ap.add_argument("--session", required=True, help="nama unik rekaman, mis. jogging1")
    ap.add_argument("--minutes", type=float, default=3.0)
    ap.add_argument("--out", default="data_real.csv")
    ap.add_argument("--skip-seconds", type=float, default=20.0,
                    help="buang N detik pertama (masa transisi: BPM belum mengikuti aktivitas, label bisa salah)")
    args = ap.parse_args()

    state = {"bpm": 0, "t": 0.0}
    ecg = deque(maxlen=300)
    buf = ""

    def on_notify(_, data: bytearray):
        nonlocal buf
        buf += data.decode("utf-8", errors="ignore")
        *lines, buf = buf.split("\n")
        for ln in lines:
            parts = ln.strip().split(",")
            if len(parts) != 2:
                continue
            try:
                raw, bpm = int(parts[0]), int(parts[1])
            except ValueError:
                continue
            ecg.append(raw)
            if BPM_MIN <= bpm <= BPM_MAX:
                state["bpm"], state["t"] = bpm, time.monotonic()
            else:
                state["bpm"] = 0   # lead-off / belum terdeteksi

    print("Mencari sensor…")
    dev = await BleakScanner.find_device_by_filter(
        lambda d, ad: d.name == DEVICE_NAME or SERVICE_UUID in (ad.service_uuids or []), timeout=15
    )
    if dev is None:
        raise SystemExit("Sensor tidak ditemukan. Pastikan ESP32 menyala dan HP tidak sedang terhubung.")

    out = Path(args.out)
    new_file = not out.exists()
    rows = 0
    bpm_win = deque(maxlen=WINDOW)
    async with BleakClient(dev) as client:
        await client.start_notify(CHAR_UUID, on_notify)
        print(f"Terhubung. Merekam '{args.label}' selama {args.minutes} menit (Ctrl+C untuk berhenti). {args.skip_seconds:.0f} detik pertama tidak disimpan.")
        start = time.monotonic()
        end = start + args.minutes * 60
        warmup_until = start + args.skip_seconds
        with out.open("a", newline="") as f:
            w = csv.writer(f)
            if new_file:
                w.writerow(FEATURES + ["label", "session"])
            try:
                while time.monotonic() < end:
                    await asyncio.sleep(1.0)
                    fresh = state["bpm"] > 0 and time.monotonic() - state["t"] <= 3.0
                    if fresh:
                        bpm_win.append(state["bpm"])
                    else:
                        bpm_win.clear()          # lead-off: jangan campur window yang terputus
                    if time.monotonic() >= warmup_until and len(bpm_win) == WINDOW and len(ecg) >= 100:
                        feats = extract_features(list(bpm_win), list(ecg), args.age)
                        w.writerow([f"{v:.4f}" for v in feats] + [args.label, args.session])
                        f.flush()
                        rows += 1
                    status = f"BPM {state['bpm']:3d} | window {len(bpm_win):2d}/{WINDOW} | baris {rows}"
                    print(status, end="\r")
            except KeyboardInterrupt:
                pass
        await client.stop_notify(CHAR_UUID)
    print(f"\nSelesai: {rows} baris ditambahkan ke {out}  (Max HR umur {args.age} = {max_hr(args.age)})")


if __name__ == "__main__":
    asyncio.run(main())
