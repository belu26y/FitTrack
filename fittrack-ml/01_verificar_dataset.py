import pandas as pd

ARCHIVO = "dataset_fittrack_v1_final.xlsx"
HOJA = "DATASET_ENTRENAMIENTO"

df = pd.read_excel(ARCHIVO, sheet_name=HOJA)

print("\n=== DIMENSIONES DEL DATASET ===")
print(df.shape)

print("\n=== COLUMNAS ===")
print(df.columns.tolist())

print("\n=== PRIMEROS 5 REGISTROS ===")
print(df.head())

print("\n=== VALORES NULOS ===")
print(df.isnull().sum())

print("\n=== DISTRIBUCION DE PRIORIDAD_FINAL ===")
print(df["PRIORIDAD_FINAL"].value_counts())

print("\n=== PORCENTAJES ===")
print(
    df["PRIORIDAD_FINAL"]
    .value_counts(normalize=True)
    .mul(100)
    .round(2)
)