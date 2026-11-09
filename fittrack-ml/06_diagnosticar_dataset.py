import pandas as pd

from sklearn.model_selection import StratifiedGroupKFold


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

groups = df_maestro["ID_EJERCICIO"]


# =========================================================
# 2. COMBINACIONES UNICAS DE VARIABLES
# =========================================================

total_registros = len(X)

combinaciones_unicas = (
    X
    .drop_duplicates()
    .shape[0]
)

print("\n=== COMBINACIONES DE VARIABLES ===")

print("Total de registros:", total_registros)
print("Combinaciones X unicas:", combinaciones_unicas)
print(
    "Registros repetidos en cuanto a X:",
    total_registros - combinaciones_unicas
)


# =========================================================
# 3. VERIFICAR SI UNA MISMA X TIENE ETIQUETAS DISTINTAS
# =========================================================

df_revision = df[
    COLUMNAS_X + ["PRIORIDAD_FINAL"]
].copy()

conflictos = (
    df_revision
    .groupby(COLUMNAS_X)["PRIORIDAD_FINAL"]
    .nunique()
)

conflictos = conflictos[
    conflictos > 1
]


print("\n=== CONFLICTOS DE ETIQUETADO ===")

print(
    "Combinaciones X con mas de una PRIORIDAD_FINAL:",
    len(conflictos)
)


# =========================================================
# 4. COMPROBAR SOLAPAMIENTO EXACTO TRAIN / TEST
# =========================================================

cv = StratifiedGroupKFold(
    n_splits=5,
    shuffle=True,
    random_state=42
)


print("\n=== SOLAPAMIENTO DE COMBINACIONES X POR FOLD ===")


for numero_fold, (train_idx, test_idx) in enumerate(
    cv.split(X, y, groups),
    start=1
):

    X_train = X.iloc[train_idx]
    X_test = X.iloc[test_idx]

    claves_train = set(
        map(
            tuple,
            X_train.astype(str).to_numpy()
        )
    )

    claves_test = list(
        map(
            tuple,
            X_test.astype(str).to_numpy()
        )
    )

    filas_test_vistas = sum(
        clave in claves_train
        for clave in claves_test
    )

    porcentaje = (
        filas_test_vistas
        / len(claves_test)
        * 100
    )

    print(
        f"Fold {numero_fold}: "
        f"{filas_test_vistas}/{len(claves_test)} "
        f"filas de test tienen una combinacion X "
        f"ya presente en train "
        f"({porcentaje:.2f}%)"
    )