import pandas as pd

ARCHIVO = "dataset_fittrack_v1_final.xlsx"

# Dataset limpio que utilizará el modelo
df = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ENTRENAMIENTO"
)

# Hoja maestra: solamente recuperaremos el ID del ejercicio
df_maestro = pd.read_excel(
    ARCHIVO,
    sheet_name="DATASET_ML_COMPLETO"
)

# Variables predictoras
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

# X = características
X = df[COLUMNAS_X]

# y = variable objetivo
y = df["PRIORIDAD_FINAL"]

# groups se utilizará SOLO para separar ejercicios
groups = df_maestro["ID_EJERCICIO"]

print("\n=== VARIABLES PREDICTORAS X ===")
print(X.columns.tolist())

print("\n=== DIMENSION X ===")
print(X.shape)

print("\n=== DIMENSION y ===")
print(y.shape)

print("\n=== TOTAL DE EJERCICIOS DIFERENTES ===")
print(groups.nunique())

print("\n=== PRIMEROS ID DE EJERCICIO ===")
print(groups.head(12).tolist())

print("\n=== DISTRIBUCION DE y ===")
print(y.value_counts())