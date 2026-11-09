import pandas as pd
import joblib

from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import OneHotEncoder
from sklearn.pipeline import Pipeline
from sklearn.ensemble import RandomForestClassifier


ARCHIVO = "dataset_fittrack_v1_final.xlsx"

RUTA_MODELO = "modelos/modelo_prioridad_fittrack.joblib"


# =========================================================
# 1. CARGAR DATASET
# =========================================================

df = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ENTRENAMIENTO"
)


# =========================================================
# 2. VARIABLES DEL MODELO
# =========================================================

COLUMNAS_X = [
    "OBJETIVO",
    "NIVEL_EXPERIENCIA",
    "GRUPO_MUSCULAR",
    "TIPO_EJERCICIO",
    "DIFICULTAD_EJERCICIO",
    "PATRON_MOVIMIENTO",
    "MODALIDAD",
    "LATERALIDAD",
    "DEMANDA_ESTABILIDAD",
]


X = df[COLUMNAS_X]

y = df["PRIORIDAD_FINAL"]


# =========================================================
# 3. PREPROCESAMIENTO
# =========================================================

preprocesador = ColumnTransformer(
    transformers=[
        (
            "categoricas",
            OneHotEncoder(
                handle_unknown="ignore"
            ),
            COLUMNAS_X
        )
    ]
)


# =========================================================
# 4. RANDOM FOREST FINAL
# =========================================================

modelo = RandomForestClassifier(
    n_estimators=300,
    class_weight="balanced",
    random_state=42,
    n_jobs=-1
)


pipeline = Pipeline(
    steps=[
        ("preprocesamiento", preprocesador),
        ("modelo", modelo)
    ]
)


# =========================================================
# 5. ENTRENAR CON LOS 900 REGISTROS
# =========================================================

print("\n=== ENTRENANDO MODELO FINAL ===")

pipeline.fit(
    X,
    y
)

print("Entrenamiento completado.")


# =========================================================
# 6. GUARDAR MODELO
# =========================================================

joblib.dump(
    pipeline,
    RUTA_MODELO
)


print("\n=== MODELO GUARDADO ===")
print(RUTA_MODELO)


# =========================================================
# 7. INFORMACION DEL MODELO
# =========================================================

print("\n=== INFORMACION ===")
print("Registros utilizados:", len(df))
print("Variables predictoras:", len(COLUMNAS_X))
print("Clases:", sorted(y.unique().tolist()))