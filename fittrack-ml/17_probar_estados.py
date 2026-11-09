from generador_reutilizable import generar_respuesta_rutina


# =========================================================
# CASOS DE PRUEBA
# =========================================================

casos = [

    {
        "nombre":
            "CASO 1 - RUTINA COMPLETA",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "ESPALDA",

        "tiempo":
            45,

        "equipamiento":
            [
                "MANCUERNAS",
                "BANCO",
                "POLEA",
                "MAQUINA",
            ],
    },

    {
        "nombre":
            "CASO 2 - RUTINA INCOMPLETA",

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

    {
        "nombre":
            "CASO 3 - SIN CANDIDATOS",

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
]


# =========================================================
# EJECUTAR CASOS
# =========================================================

for caso in casos:

    print("\n")
    print("=" * 70)
    print(caso["nombre"])
    print("=" * 70)


    respuesta = generar_respuesta_rutina(
        objetivo=caso["objetivo"],
        nivel=caso["nivel"],
        musculo=caso["musculo"],
        tiempo=caso["tiempo"],
        equipamiento_disponible=caso["equipamiento"],
    )


    print(
        "Estado:",
        respuesta["estado"]
    )

    print(
        "Cantidad solicitada:",
        respuesta["cantidad_solicitada"]
    )

    print(
        "Cantidad generada:",
        respuesta["cantidad_generada"]
    )

    print(
        "Mensaje:",
        respuesta["mensaje"]
    )


    rutina = respuesta["rutina"]


    if rutina.empty:

        print(
            "\nNo se generaron ejercicios."
        )

        continue


    print(
        "\nEjercicios generados:"
    )


    resultado = rutina[
        [
            "ID_EJERCICIO",
            "NOMBRE_EJERCICIO",
            "PRIORIDAD_PREDICHA",
        ]
    ].copy()


    print(
        resultado.to_string(
            index=False
        )
    )