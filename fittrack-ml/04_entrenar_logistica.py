import pandas as pd

from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import OneHotEncoder
from sklearn.pipeline import Pipeline
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.metrics import (
    accuracy_score,
    classification_report,
    confusion_matrix,
    f1_score
)


ARCHIVO = "dataset_fittrack_v1_final.xlsx"


# =========================================================
# 1. CARGAR DATOS
# =========================================================

df = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ENTRENAMIENTO"
)

df_maestro = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ML_COMPLETO"
)


# =========================================================
# 2. DEFINIR VARIABLES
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

# Solo para separar los ejercicios.
# NO entra al modelo.
groups = df_maestro["ID_EJERCICIO"]


# =========================================================
# 3. DIVIDIR TRAIN / TEST
# =========================================================

sgkf = StratifiedGroupKFold(
    n_splits=5,
    shuffle=True,
    random_state=42
)

train_idx, test_idx = next(
    sgkf.split(X, y, groups)
)

X_train = X.iloc[train_idx]
X_test = X.iloc[test_idx]

y_train = y.iloc[train_idx]
y_test = y.iloc[test_idx]


# =========================================================
# 4. PREPROCESAMIENTO
# =========================================================

preprocesador = ColumnTransformer(
    transformers=[
        (
            "categoricas",
            OneHotEncoder(handle_unknown="ignore"),
            COLUMNAS_X
        )
    ]
)


# =========================================================
# 5. MODELO
# =========================================================

modelo = LogisticRegression(
    max_iter=2000,
    class_weight="balanced",
    random_state=42
)


pipeline = Pipeline(
    steps=[
        ("preprocesamiento", preprocesador),
        ("modelo", modelo)
    ]
)


# =========================================================
# 6. ENTRENAMIENTO
# =========================================================

print("\n=== ENTRENANDO MODELO ===")

pipeline.fit(X_train, y_train)

print("Entrenamiento finalizado correctamente.")


# =========================================================
# 7. PREDICCIONES
# =========================================================

y_pred = pipeline.predict(X_test)


# =========================================================
# 8. METRICAS
# =========================================================

accuracy = accuracy_score(y_test, y_pred)

f1_macro = f1_score(
    y_test,
    y_pred,
    average="macro"
)

f1_weighted = f1_score(
    y_test,
    y_pred,
    average="weighted"
)


print("\n=== RESULTADOS GENERALES ===")

print(f"Accuracy:    {accuracy:.4f}")
print(f"F1 Macro:    {f1_macro:.4f}")
print(f"F1 Weighted: {f1_weighted:.4f}")


print("\n=== REPORTE POR CLASE ===")

print(
    classification_report(
        y_test,
        y_pred,
        labels=["BAJA", "MEDIA", "ALTA"],
        digits=4,
        zero_division=0
    )
)


# =========================================================
# 9. MATRIZ DE CONFUSION
# =========================================================

matriz = confusion_matrix(
    y_test,
    y_pred,
    labels=["BAJA", "MEDIA", "ALTA"]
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


print("\n=== MATRIZ DE CONFUSION ===")

print(matriz_df)