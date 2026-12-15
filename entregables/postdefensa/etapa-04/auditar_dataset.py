from datetime import datetime
from hashlib import sha256
import json
from pathlib import Path
import sys

import pandas as pd
import sklearn
from sklearn.metrics import mutual_info_score

OUT = Path(__file__).resolve().parent
ROOT = OUT.parents[2]
STAGE2 = OUT.parent / "experimentos-ml"
BOOK = ROOT / "fittrack-ml/dataset_fittrack_v1_final.xlsx"
MODEL = ROOT / "fittrack-ml/modelos/modelo_prioridad_fittrack.joblib"
CLEAN = STAGE2 / "DATASET-DEPURADO-EXPERIMENTAL.csv"
TARGET = "PRIORIDAD_FINAL"


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def main():
    original = pd.read_excel(BOOK, sheet_name="DATASET_ENTRENAMIENTO")
    master = pd.read_excel(BOOK, sheet_name="DATASET_ML_COMPLETO").dropna(subset=["ID_REGISTRO"])
    clean = pd.read_csv(CLEAN)
    cols = original.columns.tolist()
    features = [col for col in cols if col != TARGET]
    assert original.equals(master[cols].reset_index(drop=True))
    assert clean[cols].equals(original.apply(lambda v: v.str.strip().str.upper().str.replace(r"\s+", "_", regex=True)))
    assert clean.ID_REGISTRO.equals(master.ID_REGISTRO.reset_index(drop=True))
    assert clean.ID_EJERCICIO.equals(master.ID_EJERCICIO.reset_index(drop=True))
    clean["PROCEDENCIA"] = "DATASET_1_SINTETICO"
    clean["ORIGEN_ETIQUETA"] = master.REQUIERE_REVISION.map({
        "SI": "RUBRICA_CON_REVISION_DOCUMENTADA", "NO": "RUBRICA_BASE"})
    clean["PRIORIDAD_RUBRICA"] = master.PRIORIDAD_SUGERIDA
    clean["REVISION_EXTERNA"] = "SIN_EVIDENCIA"
    assert clean.ORIGEN_ETIQUETA.notna().all()
    artifact = OUT / "DATASET-EXPERIMENTAL-V4.csv"
    clean.to_csv(artifact, index=False)

    for key, filename in [("GRUPO_MUSCULAR", "COBERTURA-MUSCULAR"), ("GRUPO_ESTRUCTURAL", "COBERTURA-ESTRUCTURAL")]:
        counts = pd.crosstab(clean[key], clean[TARGET])
        counts["filas"] = counts.sum(axis=1)
        counts["estructuras"] = clean.groupby(key).GRUPO_ESTRUCTURAL.nunique()
        counts["ejercicios"] = clean.groupby(key).ID_EJERCICIO.nunique()
        counts.sort_values("filas").to_csv(OUT / f"{filename}.csv")
    pd.crosstab([clean.OBJETIVO, clean.NIVEL_EXPERIENCIA], clean[TARGET]).to_csv(OUT / "COBERTURA-OBJETIVO-NIVEL.csv")
    history = pd.read_csv(STAGE2 / "DIVISION-RESERVA.csv", usecols=["ID_REGISTRO", "particion"])
    dev = clean.merge(history, on="ID_REGISTRO", validate="one_to_one").query("particion == 'desarrollo'")
    pd.DataFrame([{"predictor": x, "categorias_desarrollo": dev[x].nunique(),
                   "informacion_mutua_nats": mutual_info_score(dev[x], dev[TARGET])}
                  for x in features]).sort_values("informacion_mutua_nats").to_csv(OUT / "ASOCIACION-MARGINAL.csv", index=False)
    pred = pd.read_csv(STAGE2 / "PREDICCIONES-RESERVA.csv")
    errors = pred.query("real != predicha").merge(clean, on="ID_REGISTRO", validate="one_to_one")
    assert errors.real.equals(errors[TARGET])
    errors.to_csv(OUT / "ERRORES-HISTORICOS-RESERVA.csv", index=False)

    # Same saved internal folds and conditions in stage 2. No new fits or predictions.
    cmp = pd.read_csv(STAGE2 / "RESULTADOS-COMPARATIVOS.csv")
    metrics = ["accuracy", "precision_macro", "recall_macro", "balanced_accuracy", "f1_macro",
               *(f"{m}_{c}" for m in ("precision", "recall") for c in ("BAJA", "MEDIA", "ALTA"))]
    combined = cmp.groupby("modelo")[metrics].agg(["mean", "std"])
    combined.columns = ["_".join(col) for col in combined.columns]
    combined.insert(0, "evaluacion", "CV_INTERNA_AGRUPADA_ETAPA_2_REUTILIZADA")
    combined.assign(folds=cmp.groupby("modelo").size()).to_csv(OUT / "RESULTADOS-COMPARATIVOS.csv")
    manifest = {
        "version": "v4-procedencia-1",
        "generado": datetime.now().astimezone().isoformat(timespec="seconds"),
        "filas": len(clean), "filas_nuevas": 0,
        "combinaciones": len(clean[features].drop_duplicates()),
        "estructuras": clean.GRUPO_ESTRUCTURAL.nunique(),
        "columnas_para_ajuste": features, "etiqueta": TARGET,
        "clases": clean[TARGET].value_counts().to_dict(),
        "origen_etiqueta": clean.ORIGEN_ETIQUETA.value_counts().to_dict(),
        "revisiones_que_cambiaron_clase": int(clean[TARGET].ne(clean.PRIORIDAD_RUBRICA).sum()),
        "evaluaciones_externas_acreditadas": 0,
        "python": sys.version.split()[0], "pandas": pd.__version__, "sklearn": sklearn.__version__,
        "sha256": {path.name: digest(path) for path in (BOOK, MODEL, CLEAN, artifact)}
    }
    (OUT / "VERSIONES-Y-HASHES.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(manifest, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()

