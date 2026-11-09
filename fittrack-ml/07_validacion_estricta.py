import pandas as pd
import numpy as np

from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import OneHotEncoder
from sklearn.pipeline import Pipeline

from sklearn.linear_model import LogisticRegression
from sklearn.tree import DecisionTreeClassifier
from sklearn.ensemble import RandomForestClassifier

from sklearn.model_selection import StratifiedGroupKFold, cross_validate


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
# 3. CREAR GRUPOS ESTRUCTURALES
# =========================================================

# OBJETIVO y NIVEL_EXPERIENCIA cambian entre los 9 casos
# de un ejercicio.
#
# Estas columnas describen la estructura propia del ejercicio.

COLUMNAS_ESTRUCTURA = [
    "GRUPO_MUSCULAR",
    "TIPO_EJERCICIO",
    "DIFICULTAD_EJERCICIO",
    "PATRON_MOVIMIENTO",
    "MODALIDAD",
    "LATERALIDAD",
    "DEMANDA_ESTABILIDAD",
]


# Creamos una firma estructural.
# Ejercicios con exactamente las mismas características
# reciben el mismo grupo.

groups = (
    df[COLUMNAS_ESTRUCTURA]
    .astype(str)
    .agg(" | ".join, axis=1)
)


print("\n=== DIAGNOSTICO DE GRUPOS ===")
print("Ejercicios originales:", df_maestro["ID_EJERCICIO"].nunique())
print("Perfiles estructurales diferentes:", groups.nunique())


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
# 5. MODELOS
# =========================================================

modelos = {

    "Regresion Logistica": LogisticRegression(
        max_iter=2000,
        class_weight="balanced",
        random_state=42
    ),

    "Arbol de Decision": DecisionTreeClassifier(
        class_weight="balanced",
        random_state=42
    ),

    "Random Forest": RandomForestClassifier(
        n_estimators=300,
        class_weight="balanced",
        random_state=42,
        n_jobs=-1
    )
}


# =========================================================
# 6. VALIDACION CRUZADA ESTRICTA
# =========================================================

cv = StratifiedGroupKFold(
    n_splits=5,
    shuffle=True,
    random_state=42
)


resultados_finales = []


for nombre, modelo in modelos.items():

    pipeline = Pipeline(
        steps=[
            ("preprocesamiento", preprocesador),
            ("modelo", modelo)
        ]
    )

    resultados = cross_validate(
        pipeline,
        X,
        y,
        groups=groups,
        cv=cv,
        scoring={
            "accuracy": "accuracy",
            "f1_macro": "f1_macro",
            "f1_weighted": "f1_weighted"
        },
        n_jobs=-1
    )

    resultados_finales.append(
        {
            "MODELO": nombre,

            "ACCURACY_PROMEDIO":
                np.mean(resultados["test_accuracy"]),

            "ACCURACY_STD":
                np.std(resultados["test_accuracy"]),

            "F1_MACRO_PROMEDIO":
                np.mean(resultados["test_f1_macro"]),

            "F1_MACRO_STD":
                np.std(resultados["test_f1_macro"]),

            "F1_WEIGHTED_PROMEDIO":
                np.mean(resultados["test_f1_weighted"])
        }
    )


# =========================================================
# 7. RESULTADOS
# =========================================================

tabla = pd.DataFrame(resultados_finales)

tabla = tabla.sort_values(
    by="F1_MACRO_PROMEDIO",
    ascending=False
)


print("\n=== VALIDACION CRUZADA ESTRICTA ===")

print(
    tabla.to_string(
        index=False,
        formatters={
            "ACCURACY_PROMEDIO": "{:.4f}".format,
            "ACCURACY_STD": "{:.4f}".format,
            "F1_MACRO_PROMEDIO": "{:.4f}".format,
            "F1_MACRO_STD": "{:.4f}".format,
            "F1_WEIGHTED_PROMEDIO": "{:.4f}".format,
        }
    )
)