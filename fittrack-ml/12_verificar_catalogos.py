import pandas as pd


ARCHIVO = "dataset_fittrack_v1_final.xlsx"


HOJAS = [
    "EJERCICIOS",
    "EJERCICIO_MUSCULOS",
    "EJERCICIO_EQUIPAMIENTO",
]


for hoja in HOJAS:

    df = pd.read_excel(
        ARCHIVO,
        sheet_name=hoja
    )

    print("\n" + "=" * 60)
    print(f"HOJA: {hoja}")
    print("=" * 60)

    print("\nCOLUMNAS:")
    print(df.columns.tolist())

    print("\nDIMENSIONES:")
    print(df.shape)

    print("\nPRIMEROS 5 REGISTROS:")
    print(df.head().to_string(index=False))