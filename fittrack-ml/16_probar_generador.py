import pandas as pd

from generador_reutilizable import generar_rutina


ARCHIVO = "dataset_fittrack_v1_final.xlsx"


# =========================================================
# 1. OBTENER TODO EL EQUIPAMIENTO DEL CATALOGO
# =========================================================

catalogos = pd.read_excel(
    ARCHIVO,
    sheet_name="CATALOGOS"
)


equipamiento_completo = (
    catalogos["EQUIPAMIENTO"]
    .dropna()
    .tolist()
)


# =========================================================
# 2. CASOS DE PRUEBA
# =========================================================

casos = [

    {
        "nombre":
            "Caso 1 - Principiante hipertrofia espalda",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "ESPALDA",

        "tiempo":
            45,

        "equipamiento":
            equipamiento_completo,
    },

    {
        "nombre":
            "Caso 2 - Avanzado fuerza pecho",

        "objetivo":
            "FUERZA",

        "nivel":
            "AVANZADO",

        "musculo":
            "PECHO",

        "tiempo":
            60,

        "equipamiento":
            equipamiento_completo,
    },

    {
        "nombre":
            "Caso 3 - Intermedio resistencia cuadriceps",

        "objetivo":
            "RESISTENCIA_MUSCULAR",

        "nivel":
            "INTERMEDIO",

        "musculo":
            "CUADRICEPS",

        "tiempo":
            30,

        "equipamiento":
            equipamiento_completo,
    },

    {
        "nombre":
            "Caso 4 - Principiante hipertrofia gluteos",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "GLUTEOS",

        "tiempo":
            45,

        "equipamiento":
            equipamiento_completo,
    },

    {
        "nombre":
            "Caso 5 - Sin equipamiento disponible - Espalda",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "ESPALDA",

        "tiempo":
            45,

        "equipamiento":
            [],
    },

    {
        "nombre":
            "Caso 6 - Sin equipamiento disponible - Abdominales",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "ABDOMINALES",

        "tiempo":
            30,

        "equipamiento":
            [],
    },
]


# =========================================================
# 3. EJECUTAR CASOS
# =========================================================

for caso in casos:

    print("\n")
    print("=" * 75)
    print(caso["nombre"])
    print("=" * 75)

    rutina = generar_rutina(
        objetivo=caso["objetivo"],
        nivel=caso["nivel"],
        musculo=caso["musculo"],
        tiempo=caso["tiempo"],
        equipamiento_disponible=caso["equipamiento"],
    )


    # -----------------------------------------------------
    # Caso sin ejercicios compatibles
    # -----------------------------------------------------

    if rutina.empty:

        print(
            "RESULTADO: "
            "No existen ejercicios compatibles."
        )

        continue


    # -----------------------------------------------------
    # Preparar resultado
    # -----------------------------------------------------

    resultado = rutina[
        [
            "ID_EJERCICIO",
            "NOMBRE_EJERCICIO",
            "PATRON_MOVIMIENTO",
            "DIFICULTAD",
            "PRIORIDAD_PREDICHA",
            "PROBABILIDAD_PRIORIDAD",
            "SERIES",
            "REPETICIONES",
        ]
    ].copy()


    resultado[
        "PROBABILIDAD_PRIORIDAD"
    ] *= 100


    # -----------------------------------------------------
    # Mostrar rutina
    # -----------------------------------------------------

    print(
        resultado.to_string(
            index=False,
            formatters={
                "PROBABILIDAD_PRIORIDAD":
                    "{:.2f}%".format
            }
        )
    )


    # -----------------------------------------------------
    # Verificaciones
    # -----------------------------------------------------

    print(
        "\nCantidad generada:",
        len(resultado)
    )


    print(
        "IDs duplicados:",
        resultado[
            "ID_EJERCICIO"
        ].duplicated().sum()
    )