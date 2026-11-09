from generador_reutilizable import generar_respuesta_rutina


casos = [

    {
        "nombre":
            "Caso válido con minúsculas y espacios",

        "objetivo":
            "  hipertrofia  ",

        "nivel":
            "principiante",

        "musculo":
            "espalda",

        "tiempo":
            45,

        "equipamiento":
            [
                "mancuernas",
                "banco",
                "polea",
                "maquina",
            ],
    },

    {
        "nombre":
            "Objetivo inválido",

        "objetivo":
            "BAJAR_PESO",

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
            "Nivel inválido",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "EXPERTO",

        "musculo":
            "ESPALDA",

        "tiempo":
            45,

        "equipamiento":
            [],
    },

    {
        "nombre":
            "Musculo inválido",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "BRAZOS",

        "tiempo":
            45,

        "equipamiento":
            [],
    },

    {
        "nombre":
            "Tiempo inválido",

        "objetivo":
            "HIPERTROFIA",

        "nivel":
            "PRINCIPIANTE",

        "musculo":
            "ESPALDA",

        "tiempo":
            37,

        "equipamiento":
            [],
    },

    {
        "nombre":
            "Equipamiento inválido",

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
                "NAVE_ESPACIAL"
            ],
    },
]


for caso in casos:

    print("\n")
    print("=" * 70)
    print(caso["nombre"])
    print("=" * 70)


    try:

        respuesta = generar_respuesta_rutina(
            objetivo=caso["objetivo"],
            nivel=caso["nivel"],
            musculo=caso["musculo"],
            tiempo=caso["tiempo"],
            equipamiento_disponible=caso["equipamiento"],
        )


        print(
            "RESULTADO: ACEPTADO"
        )

        print(
            "Estado:",
            respuesta["estado"]
        )

        print(
            "Cantidad generada:",
            respuesta[
                "cantidad_generada"
            ]
        )


    except ValueError as error:

        print(
            "RESULTADO: RECHAZADO"
        )

        print(
            "Motivo:",
            error
        )