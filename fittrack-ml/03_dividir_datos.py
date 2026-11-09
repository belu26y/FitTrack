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

# El ID se usa SOLO para separar grupos.
# NO se utiliza como variable predictora.
groups = df_maestro["ID_EJERCICIO"]


# =========================================================
# 3. DIVISIÓN ESTRATIFICADA POR EJERCICIO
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

groups_train = groups.iloc[train_idx]
groups_test = groups.iloc[test_idx]


# =========================================================
# 4. VERIFICACIONES
# =========================================================

print("\n=== DIMENSIONES ===")
print("X_train:", X_train.shape)
print("X_test :", X_test.shape)
print("y_train:", y_train.shape)
print("y_test :", y_test.shape)


print("\n=== EJERCICIOS DIFERENTES ===")
print("Entrenamiento:", groups_train.nunique())
print("Prueba:", groups_test.nunique())


ejercicios_comunes = set(groups_train) & set(groups_test)

print("\n=== EJERCICIOS PRESENTES EN AMBOS CONJUNTOS ===")
print(len(ejercicios_comunes))


print("\n=== DISTRIBUCION TRAIN ===")
print(y_train.value_counts())
print()
print(
    y_train
    .value_counts(normalize=True)
    .mul(100)
    .round(2)
)


print("\n=== DISTRIBUCION TEST ===")
print(y_test.value_counts())
print()
print(
    y_test
    .value_counts(normalize=True)
    .mul(100)
    .round(2)
)