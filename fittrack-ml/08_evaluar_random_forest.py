import pandas as pd

from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import OneHotEncoder
from sklearn.pipeline import Pipeline
from sklearn.ensemble import RandomForestClassifier

from sklearn.model_selection import (
    StratifiedGroupKFold,
    cross_val_predict
)

from sklearn.metrics import (
    accuracy_score,
    f1_score,
    classification_report,
    confusion_matrix
)


ARCHIVO = "dataset_fittrack_v1_final.xlsx"


# =========================================================
# 1. CARGAR DATOS
# =========================================================

df = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ENTRENAMIENTO"
)


# =========================================================
# 2. VARIABLES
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

COLUMNAS_ESTRUCTURA = [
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
# 3. GRUPOS ESTRUCTURALES
# =========================================================

groups = (
    df[COLUMNAS_ESTRUCTURA]
    .astype(str)
    .agg(" | ".join, axis=1)
)


# =========================================================
# 4. PIPELINE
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
# 5. VALIDACION CRUZADA ESTRICTA
# =========================================================

cv = StratifiedGroupKFold(
    n_splits=5,
    shuffle=True,
    random_state=42
)


print("\n=== GENERANDO PREDICCIONES ===")

y_pred = cross_val_predict(
    pipeline,
    X,
    y,
    groups=groups,
    cv=cv,
    n_jobs=-1
)


# =========================================================
# 6. METRICAS GLOBALES
# =========================================================

accuracy = accuracy_score(
    y,
    y_pred
)

f1_macro = f1_score(
    y,
    y_pred,
    average="macro"
)

f1_weighted = f1_score(
    y,
    y_pred,
    average="weighted"
)


print("\n=== RESULTADOS RANDOM FOREST ===")

print(f"Accuracy global:    {accuracy:.4f}")
print(f"F1 Macro global:    {f1_macro:.4f}")
print(f"F1 Weighted global: {f1_weighted:.4f}")


# =========================================================
# 7. REPORTE POR CLASE
# =========================================================

print("\n=== REPORTE POR CLASE ===")

print(
    classification_report(
        y,
        y_pred,
        labels=[
            "BAJA",
            "MEDIA",
            "ALTA"
        ],
        digits=4,
        zero_division=0
    )
)


# =========================================================
# 8. MATRIZ DE CONFUSION
# =========================================================

matriz = confusion_matrix(
    y,
    y_pred,
    labels=[
        "BAJA",
        "MEDIA",
        "ALTA"
    ]
)


matriz_df = pd.DataFrame(
    matriz,
    index=[
        "REAL_BAJA",
        "REAL_MEDIA",
        "REAL_ALTA"
    ],
    columns=[
        "PRED_BAJA",
        "PRED_MEDIA",
        "PRED_ALTA"
    ]
)


print("\n=== MATRIZ DE CONFUSION GLOBAL ===")

print(matriz_df)


# =========================================================
# 9. CASOS INCORRECTOS
# =========================================================

errores = df.copy()

errores["PREDICCION"] = y_pred

errores = errores[
    errores["PRIORIDAD_FINAL"]
    != errores["PREDICCION"]
]


print("\n=== TOTAL DE ERRORES ===")

print(len(errores))


print("\n=== CASOS MAL CLASIFICADOS ===")

print(
    errores[
        COLUMNAS_X
        + [
            "PRIORIDAD_FINAL",
            "PREDICCION"
        ]
    ].to_string(index=False)
)