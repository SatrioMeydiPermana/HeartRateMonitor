"""
Latih klasifier ringan NORMAL / EXERCISE / DANGER lalu export ke TensorFlow Lite.

Output (default ke ../app/src/main/assets):
  hr_state_model.tflite   input float32 [1,6] (fitur SUDAH dinormalisasi) -> output float32 [1,3] softmax
  hr_state_scaler.json    {features, classes, mean, scale}  -> dibaca HeartRateStateClassifier.kt

Default: HANYA data asli hasil rekaman sensor (record_data.py):
  python train_model.py --csv data_real.csv
CSV wajib punya kolom: mean_bpm,std_bpm,delta_bpm,hr_ratio,ecg_std,ecg_range,label
(label = NORMAL | EXERCISE | DANGER). Kolom opsional `session` -> data uji dipisah per sesi.
Data sintetis hanya untuk uji pipeline dan harus diminta eksplisit: --synthetic.

Prototipe peringatan dini — BUKAN alat diagnosis medis.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler

from hr_features import CLASSES, FEATURES
from synthetic_data import generate

DEFAULT_OUT = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets"


VALID_RANGES = {
    "mean_bpm": (30, 220), "std_bpm": (0, 100), "delta_bpm": (-150, 150),
    "hr_ratio": (0.1, 1.6), "ecg_std": (0, 2100), "ecg_range": (0, 4095),
}
MIN_ROWS_PER_CLASS = 100
MIN_SESSIONS = 3


def load_data(csv_path, n_synth, seed):
    """Return X, y, groups (groups=None bila tidak ada kolom session)."""
    if csv_path is None:
        X, y = generate(n_synth, seed)
        return X, y, None
    import pandas as pd
    df = pd.read_csv(csv_path)
    missing = [c for c in FEATURES + ["label"] if c not in df.columns]
    if missing:
        raise SystemExit(f"Kolom CSV kurang: {missing}")
    # Tolak data di luar rentang fisik sensor (BPM 30-220, ADC 12-bit 0-4095, dst.)
    invalid = pd.Series(False, index=df.index)
    for col, (lo, hi) in VALID_RANGES.items():
        invalid |= ~df[col].between(lo, hi)
    if invalid.any():
        per_label = df[invalid]["label"].value_counts().to_dict()
        raise SystemExit(
            f"{int(invalid.sum())} dari {len(df)} baris di luar rentang wajar sensor {per_label}.\n"
            "CSV rusak (bukan hasil record_data.py?). Hapus file ini lalu rekam ulang."
        )
    bad = sorted(set(df["label"]) - set(CLASSES))
    if bad:
        raise SystemExit(f"Label tidak dikenal: {bad}")
    X = df[FEATURES].to_numpy(dtype=np.float32)
    y = df["label"].map({c: i for i, c in enumerate(CLASSES)}).to_numpy()
    counts = {c: int((y == i).sum()) for i, c in enumerate(CLASSES)}
    print("Jumlah baris per kelas:", counts)
    short = [c for c, n in counts.items() if n < MIN_ROWS_PER_CLASS]
    if short:
        raise SystemExit(f"Data terlalu sedikit untuk kelas {short} (min {MIN_ROWS_PER_CLASS} baris). Rekam lagi.")
    groups = df["session"].astype(str).to_numpy() if "session" in df.columns else None
    if groups is not None and len(set(groups)) < MIN_SESSIONS:
        raise SystemExit(f"Butuh minimal {MIN_SESSIONS} sesi rekaman berbeda agar bisa dievaluasi dengan jujur.")
    return X, y, groups


def build_model(n_features, n_classes):
    import tensorflow as tf
    return tf.keras.Sequential([
        tf.keras.layers.Input(shape=(n_features,)),
        tf.keras.layers.Dense(16, activation="relu"),
        tf.keras.layers.Dense(8, activation="relu"),
        tf.keras.layers.Dense(n_classes, activation="softmax"),
    ])


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--csv", default=None, help="data asli dari record_data.py")
    ap.add_argument("--synthetic", action="store_true", help="HANYA untuk uji pipeline, bukan model final")
    ap.add_argument("--n-synthetic", type=int, default=30000)
    ap.add_argument("--epochs", type=int, default=80)
    ap.add_argument("--seed", type=int, default=42)
    ap.add_argument("--out-dir", default=str(DEFAULT_OUT))
    args = ap.parse_args()

    import tensorflow as tf
    tf.keras.utils.set_random_seed(args.seed)

    if args.csv is None and not args.synthetic:
        raise SystemExit("Butuh data asli: jalankan record_data.py lalu `python train_model.py --csv data_real.csv`.")
    if args.synthetic:
        print("PERINGATAN: memakai data SINTETIS — hanya untuk uji pipeline, JANGAN dipakai sebagai model final.")

    X, y, groups = load_data(args.csv, args.n_synthetic, args.seed)
    if groups is not None:   # pisah per sesi: window yang tumpang tindih tidak bocor ke data uji
        from sklearn.model_selection import GroupShuffleSplit
        tr, te = next(GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=args.seed).split(X, y, groups))
        X_tr, X_te, y_tr, y_te = X[tr], X[te], y[tr], y[te]
    else:
        X_tr, X_te, y_tr, y_te = train_test_split(X, y, test_size=0.2, stratify=y, random_state=args.seed)

    scaler = StandardScaler().fit(X_tr)
    mean = scaler.mean_.astype(np.float32)
    scale = scaler.scale_.astype(np.float32)
    scale[scale == 0] = 1.0  # hindari bagi nol
    Xs_tr, Xs_te = (X_tr - mean) / scale, (X_te - mean) / scale

    # DANGER paling penting -> bobot lebih besar agar recall-nya tinggi
    class_weight = {0: 1.0, 1: 1.2, 2: 2.0}

    model = build_model(len(FEATURES), len(CLASSES))
    model.compile(optimizer="adam", loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    model.fit(
        Xs_tr, y_tr, validation_split=0.15, epochs=args.epochs, batch_size=128,
        class_weight=class_weight, verbose=2,
        callbacks=[tf.keras.callbacks.EarlyStopping(patience=8, restore_best_weights=True)],
    )

    pred = model.predict(Xs_te, verbose=0).argmax(axis=1)
    print("\n=== Evaluasi pada data uji ===")
    print(classification_report(y_te, pred, target_names=CLASSES, digits=3))
    print("Confusion matrix (baris=benar, kolom=prediksi):")
    print(confusion_matrix(y_te, pred))

    # ---- Export TFLite ----
    out = Path(args.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    tflite = tf.lite.TFLiteConverter.from_keras_model(model).convert()
    (out / "hr_state_model.tflite").write_bytes(tflite)
    (out / "hr_state_scaler.json").write_text(json.dumps({
        "features": FEATURES,
        "classes": CLASSES,
        "mean": [float(v) for v in mean],
        "scale": [float(v) for v in scale],
        "min": [float(v) for v in X_tr.min(axis=0)],
        "max": [float(v) for v in X_tr.max(axis=0)],
    }, indent=2))

    # ---- Cek paritas Keras vs TFLite ----
    interp = tf.lite.Interpreter(model_content=tflite)
    interp.allocate_tensors()
    i_in, i_out = interp.get_input_details()[0], interp.get_output_details()[0]
    worst = 0.0
    for row in Xs_te[:200].astype(np.float32):
        interp.set_tensor(i_in["index"], row[None, :])
        interp.invoke()
        worst = max(worst, float(np.abs(interp.get_tensor(i_out["index"])[0] - model.predict(row[None, :], verbose=0)[0]).max()))
    print(f"\nSelisih maks Keras vs TFLite: {worst:.2e}")
    print(f"Tersimpan di: {out}  ({len(tflite)/1024:.1f} KB)")


if __name__ == "__main__":
    main()
