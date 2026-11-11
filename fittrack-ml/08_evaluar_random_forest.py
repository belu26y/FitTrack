import pandas as pd
import joblib
from sklearn.base import clone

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

etiquetas = ["BAJA", "MEDIA", "ALTA"]
particiones = list(cv.split(X, y, groups))
print("Tamaños train/test por fold:", [(len(a), len(b)) for a, b in particiones])
for train, test in particiones:
    assert set(groups.iloc[train]).isdisjoint(groups.iloc[test])

def reportar(nombre, real, pred):
    print(f"\n=== {nombre} ===")
    print(classification_report(real, pred, labels=etiquetas, digits=4, zero_division=0))
    print(confusion_matrix(real, pred, labels=etiquetas))


maestro = pd.read_excel(ARCHIVO, sheet_name="DATASET_ML_COMPLETO").dropna(subset=["ID_EJERCICIO"])
assert maestro[COLUMNAS_X + ["PRIORIDAD_FINAL"]].reset_index(drop=True).equals(df[COLUMNAS_X + ["PRIORIDAD_FINAL"]])
train, test = next(cv.split(X, y, maestro["ID_EJERCICIO"]))
print("Split histórico por ID (03/05):", len(train), len(test))
print("Estructuras compartidas en split histórico:", len(set(groups.iloc[train]) & set(groups.iloc[test])))
reportar(
    "Hold-out histórico por ID de ejercicio",
    y.iloc[test],
    clone(pipeline).fit(X.iloc[train], y.iloc[train]).predict(X.iloc[test]),
)
train, test = particiones[0]
reportar(
    "Primer fold como hold-out agrupado (no independiente de la CV)",
    y.iloc[test],
    clone(pipeline).fit(X.iloc[train], y.iloc[train]).predict(X.iloc[test]),
)
reportar(
    "Artefacto publicado sobre sus propios datos de entrenamiento",
    y,
    joblib.load("modelos/modelo_prioridad_fittrack.joblib").predict(X),
)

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
