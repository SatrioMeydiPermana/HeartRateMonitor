"""
Generator data SINTETIS untuk melatih prototipe.

PENTING: tidak ada dataset berlabel dari sensor AD8232 Anda di sini, jadi label dibuat dari
aturan fisiologis sederhana (lihat `_label`) + jitter ambang. Model hanya akan menyerupai
aturan ini. Untuk model yang bermakna, kumpulkan data nyata berlabel lalu latih dengan
`python train_model.py --csv data_anda.csv`.
"""
import numpy as np
from hr_features import CLASSES, FEATURES, max_hr

WINDOW = 15  # titik BPM (1 Hz) per window

# ---- Referensi detak jantung ISTIRAHAT (dari tabel yang diberikan pengguna) ----
# Hanya dipakai agar BPM istirahat sintetis realistis per umur. Tabel ini TIDAK mendefinisikan
# EXERCISE/DANGER (itu % Max HR) dan tidak boleh dipakai untuk menilai BPM saat beraktivitas.
CHILD_REST = [(6, 12, 70, 120), (13, 17, 60, 100)]          # (umur_min, umur_max, bpm_min, bpm_max)
# Dewasa: tiap kelompok umur = daftar (bpm_min, bpm_max) kategori Athlete..Poor; Poor terbuka (+20)
ADULT_REST = [
    (18, 25, [(49, 55), (56, 61), (62, 65), (66, 69), (70, 73), (74, 81), (82, 102)]),
    (26, 35, [(49, 54), (55, 61), (62, 65), (66, 70), (71, 74), (75, 81), (82, 102)]),
    (36, 45, [(50, 56), (57, 62), (63, 66), (67, 70), (71, 75), (76, 82), (83, 103)]),
    (46, 55, [(50, 57), (58, 63), (64, 67), (68, 71), (72, 76), (77, 83), (84, 104)]),
    (56, 64, [(51, 56), (57, 61), (62, 67), (68, 71), (72, 75), (76, 81), (82, 102)]),
    (65, 120, [(50, 55), (56, 61), (62, 65), (66, 69), (70, 73), (74, 79), (80, 100)]),
]
CATEGORY_WEIGHTS = [0.05, 0.10, 0.20, 0.20, 0.20, 0.15, 0.10]   # Athlete..Poor (perkiraan populasi umum)


def resting_hr(age: int, rng) -> float:
    for lo_a, hi_a, lo, hi in CHILD_REST:
        if lo_a <= age <= hi_a:
            return float(rng.uniform(lo, hi))
    for lo_a, hi_a, bands in ADULT_REST:
        if lo_a <= age <= hi_a:
            lo, hi = bands[int(rng.choice(len(bands), p=CATEGORY_WEIGHTS))]
            return float(rng.uniform(lo, hi))
    return float(rng.uniform(60, 100))


def _label(ratio: float, rng) -> int:
    """Label HANYA dari rasio BPM/MaxHR (+ jitter ambang).
    Rekaman sensor asli menunjukkan BPM sangat berisik (std ~12 bpm saat diam) dan amplitudo ECG
    lebih mencerminkan gerakan/elektroda daripada intensitas, jadi std/delta BPM dan fitur ECG
    sengaja dibuat TIDAK informatif agar model tidak belajar dari artefak."""
    t_ex = rng.normal(0.70, 0.025)   # ambang NORMAL -> EXERCISE (jitter)
    t_dg = rng.normal(0.90, 0.015)   # ambang EXERCISE -> DANGER (jitter)
    if ratio >= t_dg:
        return 2                      # >90% MaxHR
    if ratio >= t_ex:
        return 1                      # 70-90% MaxHR
    return 0


def generate(n: int, seed: int = 42):
    rng = np.random.default_rng(seed)
    X = np.empty((n, len(FEATURES)), dtype=np.float32)
    y = np.empty(n, dtype=np.int64)
    for i in range(n):
        age = int(rng.integers(6, 76))
        mx = max_hr(age)
        if rng.random() < 0.45:
            mean = resting_hr(age, rng) + rng.uniform(0, 0.12) * mx      # istirahat s/d aktivitas ringan
        else:
            mean = rng.uniform(0.45, 1.02) * mx                           # aktivitas sedang s/d maksimal
        mean = float(np.clip(mean, 40, 215))
        ramp = rng.random() < 0.25
        irregular = rng.random() < 0.12
        trend = rng.normal(18, 8) if ramp else rng.normal(0, 4)
        noise = rng.uniform(8, 16) if irregular else rng.uniform(0.4, 8.0)   # BPM asli berisik
        s = mean + trend * np.linspace(-0.5, 0.5, WINDOW) + rng.normal(0, noise, WINDOW)
        s = np.clip(np.round(s), 30, 220)

        # ECG: acak, TIDAK bergantung pada kelas (rentang mengikuti rekaman asli: std ~100-2000, range <= 4095)
        ecg_std = float(np.exp(rng.uniform(np.log(100), np.log(1500))))
        ecg_range = float(np.clip(ecg_std * rng.normal(4.6, 0.8), 300, 4095))

        X[i] = [s.mean(), s.std(), s[-1] - s[0], s.mean() / mx, ecg_std, ecg_range]
        y[i] = _label(float(X[i, 3]), rng)
    return X, y


if __name__ == "__main__":
    X, y = generate(5000)
    print({c: int((y == k).sum()) for k, c in enumerate(CLASSES)})
