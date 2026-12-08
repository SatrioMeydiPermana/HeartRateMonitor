"""
Ekstraksi fitur window — HARUS identik dengan ml/HeartRateFeatureExtractor.kt di aplikasi.

Urutan fitur (dipakai Python, scaler.json, dan Kotlin):
  0 mean_bpm   rata-rata BPM dalam window (1 titik / detik)
  1 std_bpm    standar deviasi populasi (ddof = 0) BPM
  2 delta_bpm  BPM terakhir - BPM pertama (perubahan/tren dalam window)
  3 hr_ratio   mean_bpm / MaxHR, MaxHR = 220 - umur
  4 ecg_std    standar deviasi populasi sinyal ECG mentah (ADC)
  5 ecg_range  max - min sinyal ECG mentah (ADC)
"""
import numpy as np

FEATURES = ["mean_bpm", "std_bpm", "delta_bpm", "hr_ratio", "ecg_std", "ecg_range"]
CLASSES = ["NORMAL", "EXERCISE", "DANGER"]  # urutan output model (indeks 0,1,2)

BPM_MIN, BPM_MAX = 30, 220
AGE_MIN, AGE_MAX = 5, 120
MIN_BPM_POINTS = 5
MIN_ECG_POINTS = 100


def max_hr(age: int) -> int:
    return max(220 - age, 1)


def extract_features(bpm_window, ecg_window, age: int) -> np.ndarray:
    bpm = np.asarray(bpm_window, dtype=np.float64)
    ecg = np.asarray(ecg_window, dtype=np.float64)
    if not (AGE_MIN <= age <= AGE_MAX):
        raise ValueError("umur di luar rentang")
    if len(bpm) < MIN_BPM_POINTS or len(ecg) < MIN_ECG_POINTS:
        raise ValueError("window terlalu pendek")
    if ((bpm < BPM_MIN) | (bpm > BPM_MAX)).any():
        raise ValueError("ada BPM di luar rentang valid")
    return np.array(
        [bpm.mean(), bpm.std(), bpm[-1] - bpm[0], bpm.mean() / max_hr(age),
         ecg.std(), ecg.max() - ecg.min()],
        dtype=np.float32,
    )
