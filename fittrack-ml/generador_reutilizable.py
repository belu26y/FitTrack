import pandas as pd
import joblib
from hashlib import sha256
from pathlib import Path


DIRECTORIO = Path(__file__).resolve().parent
ARCHIVO = DIRECTORIO / "dataset_fittrack_v1_final.xlsx"
RUTA_MODELO = DIRECTORIO / "modelos/modelo_prioridad_fittrack.joblib"
MODELO = {"modelo": "random_forest_prioridad", "version": sha256(RUTA_MODELO.read_bytes()).hexdigest(),
          "datasetSha256": sha256(ARCHIVO.read_bytes()).hexdigest()}


# =========================================================
# 1. CARGAR RECURSOS UNA SOLA VEZ
# =========================================================

modelo = joblib.load(RUTA_MODELO)

ejercicios = pd.read_excel(
    ARCHIVO,
    sheet_name="EJERCICIOS"
)

musculos = pd.read_excel(
    ARCHIVO,
    sheet_name="EJERCICIO_MUSCULOS"
)

equipamiento = pd.read_excel(
    ARCHIVO,
    sheet_name="EJERCICIO_EQUIPAMIENTO"
)

catalogos = pd.read_excel(
    ARCHIVO,
    sheet_name="CATALOGOS"
)


equipamiento_por_ejercicio = (
    equipamiento
    .groupby("ID_EJERCICIO")["EQUIPAMIENTO"]
    .apply(set)
    .to_dict()
)


# =========================================================
# 2. CONFIGURACION
# =========================================================

CANTIDAD_POR_TIEMPO = {
    30: 3,
    45: 4,
    60: 5,
    90: 6,
}


ORDEN_PRIORIDAD = {
    "ALTA": 3,
    "MEDIA": 2,
    "BAJA": 1,
}


# =========================================================
# 3. VALORES PERMITIDOS
#    Se obtienen directamente del Excel
# =========================================================

OBJETIVOS_VALIDOS = set(
    catalogos["OBJETIVO"]
    .dropna()
    .astype(str)
    .str.strip()
    .str.upper()
)

NIVELES_VALIDOS = set(
    catalogos["NIVEL_EXPERIENCIA"]
    .dropna()
    .astype(str)
    .str.strip()
    .str.upper()
)

MUSCULOS_VALIDOS = set(
    catalogos["GRUPO_MUSCULAR"]
    .dropna()
    .astype(str)
    .str.strip()
    .str.upper()
)

EQUIPAMIENTOS_VALIDOS = set(
    catalogos["EQUIPAMIENTO"]
    .dropna()
    .astype(str)
    .str.strip()
    .str.upper()
)


# =========================================================
# 4. FUNCIONES AUXILIARES
# =========================================================

def normalizar_texto(valor):

    if not isinstance(valor, str):

        raise ValueError(
            "El valor recibido debe ser texto."
        )

    return valor.strip().upper()


def validar_entradas(
    objetivo,
    nivel,
    musculo,
    tiempo,
    equipamiento_disponible,
):

    # -----------------------------------------------------
    # Objetivo
    # -----------------------------------------------------

    if objetivo not in OBJETIVOS_VALIDOS:

        raise ValueError(
            "Objetivo no válido. "
            f"Valores permitidos: "
            f"{sorted(OBJETIVOS_VALIDOS)}"
        )


    # -----------------------------------------------------
    # Nivel
    # -----------------------------------------------------

    if nivel not in NIVELES_VALIDOS:

        raise ValueError(
            "Nivel de experiencia no válido. "
            f"Valores permitidos: "
            f"{sorted(NIVELES_VALIDOS)}"
        )


    # -----------------------------------------------------
    # Musculo
    # -----------------------------------------------------

    if musculo not in MUSCULOS_VALIDOS:

        raise ValueError(
            "Grupo muscular no válido. "
            f"Valores permitidos: "
            f"{sorted(MUSCULOS_VALIDOS)}"
        )


    # -----------------------------------------------------
    # Tiempo
    # -----------------------------------------------------

    if tiempo not in CANTIDAD_POR_TIEMPO:

        raise ValueError(
            "Tiempo no válido. "
            "Los valores permitidos son: "
            "30, 45, 60 o 90 minutos."
        )


    # -----------------------------------------------------
    # Equipamiento
    # -----------------------------------------------------

    if equipamiento_disponible is None:

        raise ValueError(
            "El equipamiento disponible "
            "no puede ser None."
        )


    if not isinstance(
        equipamiento_disponible,
        (list, tuple, set)
    ):

        raise ValueError(
            "El equipamiento disponible debe "
            "enviarse como una lista."
        )


    equipamiento_invalido = (
        set(equipamiento_disponible)
        - EQUIPAMIENTOS_VALIDOS
    )


    if equipamiento_invalido:

        raise ValueError(
            "Se recibió equipamiento no válido: "
            f"{sorted(equipamiento_invalido)}"
        )


# =========================================================
# 5. FUNCION PRINCIPAL DE GENERACION
# =========================================================

def generar_rutina(
    objetivo,
    nivel,
    musculo,
    tiempo,
    equipamiento_disponible,
):

    # -----------------------------------------------------
    # Normalizar entradas de texto
    # -----------------------------------------------------

    objetivo = normalizar_texto(
        objetivo
    )

    nivel = normalizar_texto(
        nivel
    )

    musculo = normalizar_texto(
        musculo
    )


    # -----------------------------------------------------
    # Validar equipamiento y normalizarlo
    # -----------------------------------------------------

    if equipamiento_disponible is None:

        raise ValueError(
            "El equipamiento disponible "
            "no puede ser None."
        )


    if not isinstance(
        equipamiento_disponible,
        (list, tuple, set)
    ):

        raise ValueError(
            "El equipamiento disponible debe "
            "enviarse como una lista."
        )


    equipamiento_normalizado = set()


    for item in equipamiento_disponible:

        equipamiento_normalizado.add(
            normalizar_texto(item)
        )


    # -----------------------------------------------------
    # Validar entradas
    # -----------------------------------------------------

    validar_entradas(
        objetivo=objetivo,
        nivel=nivel,
        musculo=musculo,
        tiempo=tiempo,
        equipamiento_disponible=equipamiento_normalizado,
    )


    # -----------------------------------------------------
    # El peso corporal está siempre disponible
    # -----------------------------------------------------

    equipamiento_normalizado.add(
        "PESO_CORPORAL"
    )


    cantidad_ejercicios = (
        CANTIDAD_POR_TIEMPO[tiempo]
    )


    # -----------------------------------------------------
    # Filtrar por musculo principal
    # -----------------------------------------------------

    ids_musculo = musculos[
        (
            musculos["GRUPO_MUSCULAR"]
            == musculo
        )
        &
        (
            musculos["ROL"]
            == "PRINCIPAL"
        )
    ]["ID_EJERCICIO"]


    candidatos = ejercicios[
        ejercicios["ID_EJERCICIO"]
        .isin(ids_musculo)
    ].copy()


    # -----------------------------------------------------
    # Equipamiento requerido
    # -----------------------------------------------------

    candidatos[
        "EQUIPAMIENTO_REQUERIDO"
    ] = candidatos[
        "ID_EJERCICIO"
    ].apply(
        lambda id_ejercicio:
        equipamiento_por_ejercicio.get(
            id_ejercicio,
            set()
        )
    )


    # -----------------------------------------------------
    # Filtrar por equipamiento disponible
    # -----------------------------------------------------

    candidatos = candidatos[
        candidatos[
            "EQUIPAMIENTO_REQUERIDO"
        ].apply(
            lambda requerido:
            requerido.issubset(
                equipamiento_normalizado
            )
        )
    ].copy()


    # -----------------------------------------------------
    # Sin candidatos compatibles
    # -----------------------------------------------------

    if candidatos.empty:

        return pd.DataFrame()


    # -----------------------------------------------------
    # Construir entrada para ML
    # -----------------------------------------------------

    X_candidatos = pd.DataFrame(
        {
            "OBJETIVO":
                objetivo,

            "NIVEL_EXPERIENCIA":
                nivel,

            "GRUPO_MUSCULAR":
                musculo,

            "TIPO_EJERCICIO":
                candidatos[
                    "TIPO_EJERCICIO"
                ],

            "DIFICULTAD_EJERCICIO":
                candidatos[
                    "DIFICULTAD"
                ],

            "PATRON_MOVIMIENTO":
                candidatos[
                    "PATRON_MOVIMIENTO"
                ],

            "MODALIDAD":
                candidatos[
                    "MODALIDAD"
                ],

            "LATERALIDAD":
                candidatos[
                    "LATERALIDAD"
                ],

            "DEMANDA_ESTABILIDAD":
                candidatos[
                    "DEMANDA_ESTABILIDAD"
                ],
        }
    )


    # -----------------------------------------------------
    # Prediccion ML
    # -----------------------------------------------------

    candidatos[
        "PRIORIDAD_PREDICHA"
    ] = modelo.predict(
        X_candidatos
    )


    probabilidades = (
        modelo.predict_proba(
            X_candidatos
        )
    )


    for indice, clase in enumerate(
        modelo.classes_
    ):

        candidatos[
            f"PROB_{clase}"
        ] = probabilidades[:, indice]


    candidatos[
        "PROBABILIDAD_PRIORIDAD"
    ] = candidatos.apply(
        lambda fila:
        fila[
            f"PROB_"
            f"{fila['PRIORIDAD_PREDICHA']}"
        ],
        axis=1
    )


    # -----------------------------------------------------
    # Ordenar candidatos
    # -----------------------------------------------------

    candidatos[
        "ORDEN_PRIORIDAD"
    ] = candidatos[
        "PRIORIDAD_PREDICHA"
    ].map(
        ORDEN_PRIORIDAD
    )


    candidatos = candidatos.sort_values(
        by=[
            "ORDEN_PRIORIDAD",
            "PROBABILIDAD_PRIORIDAD"
        ],
        ascending=[
            False,
            False
        ]
    )


    # -----------------------------------------------------
    # Seleccionar ejercicios
    # -----------------------------------------------------

    seleccionados = []

    ids_seleccionados = set()


    # Solo se utilizan ALTA y MEDIA.
    # BAJA no se utiliza para rellenar.
    for prioridad in [
        "ALTA",
        "MEDIA"
    ]:

        candidatos_prioridad = (
            candidatos[
                candidatos[
                    "PRIORIDAD_PREDICHA"
                ]
                == prioridad
            ]
        )


        patrones_utilizados = set()


        # -------------------------------------------------
        # Primera pasada:
        # diversidad de patrones dentro de la prioridad
        # -------------------------------------------------

        for _, ejercicio in (
            candidatos_prioridad.iterrows()
        ):

            patron = ejercicio[
                "PATRON_MOVIMIENTO"
            ]


            if (
                patron
                not in patrones_utilizados
                and
                ejercicio[
                    "ID_EJERCICIO"
                ]
                not in ids_seleccionados
            ):

                seleccionados.append(
                    ejercicio
                )

                ids_seleccionados.add(
                    ejercicio[
                        "ID_EJERCICIO"
                    ]
                )

                patrones_utilizados.add(
                    patron
                )


            if (
                len(seleccionados)
                == cantidad_ejercicios
            ):

                break


        if (
            len(seleccionados)
            == cantidad_ejercicios
        ):

            break


        # -------------------------------------------------
        # Segunda pasada:
        # completar según ranking
        # -------------------------------------------------

        for _, ejercicio in (
            candidatos_prioridad.iterrows()
        ):

            if (
                ejercicio[
                    "ID_EJERCICIO"
                ]
                not in ids_seleccionados
            ):

                seleccionados.append(
                    ejercicio
                )

                ids_seleccionados.add(
                    ejercicio[
                        "ID_EJERCICIO"
                    ]
                )


            if (
                len(seleccionados)
                == cantidad_ejercicios
            ):

                break


        if (
            len(seleccionados)
            == cantidad_ejercicios
        ):

            break


    rutina = pd.DataFrame(
        seleccionados
    )


    # -----------------------------------------------------
    # Sin ejercicios recomendables
    # -----------------------------------------------------

    if rutina.empty:

        return pd.DataFrame()


    # -----------------------------------------------------
    # Series y repeticiones
    # -----------------------------------------------------

    if objetivo == "HIPERTROFIA":

        series = 3
        repeticiones = "8-12"


    elif objetivo == "FUERZA":

        series = 4
        repeticiones = "4-6"


    elif objetivo == (
        "RESISTENCIA_MUSCULAR"
    ):

        series = 3
        repeticiones = "12-20"


    rutina["SERIES"] = series

    rutina[
        "REPETICIONES"
    ] = repeticiones


    return rutina


# =========================================================
# 6. RESPUESTA ESTRUCTURADA
# =========================================================

def generar_respuesta_rutina(
    objetivo,
    nivel,
    musculo,
    tiempo,
    equipamiento_disponible,
):

    # -----------------------------------------------------
    # El tiempo se valida aquí también porque necesitamos
    # conocer la cantidad solicitada.
    # -----------------------------------------------------

    if tiempo not in CANTIDAD_POR_TIEMPO:

        raise ValueError(
            "Tiempo no válido. "
            "Los valores permitidos son: "
            "30, 45, 60 o 90 minutos."
        )


    cantidad_solicitada = (
        CANTIDAD_POR_TIEMPO[tiempo]
    )


    rutina = generar_rutina(
        objetivo=objetivo,
        nivel=nivel,
        musculo=musculo,
        tiempo=tiempo,
        equipamiento_disponible=equipamiento_disponible,
    )


    cantidad_generada = len(
        rutina
    )


    # -----------------------------------------------------
    # SIN CANDIDATOS
    # -----------------------------------------------------

    if cantidad_generada == 0:

        return {
            "estado":
                "SIN_CANDIDATOS",

            "cantidad_solicitada":
                cantidad_solicitada,

            "cantidad_generada":
                0,

            "mensaje":
                "No se encontraron ejercicios "
                "recomendables compatibles con "
                "las condiciones indicadas.",

            "rutina":
                rutina,
        }


    # -----------------------------------------------------
    # INCOMPLETA
    # -----------------------------------------------------

    if (
        cantidad_generada
        < cantidad_solicitada
    ):

        return {
            "estado":
                "INCOMPLETA",

            "cantidad_solicitada":
                cantidad_solicitada,

            "cantidad_generada":
                cantidad_generada,

            "mensaje":
                "No se encontraron suficientes "
                "ejercicios recomendables compatibles "
                "para completar la cantidad prevista.",

            "rutina":
                rutina,
        }


    # -----------------------------------------------------
    # COMPLETA
    # -----------------------------------------------------

    return {
        "estado":
            "COMPLETA",

        "cantidad_solicitada":
            cantidad_solicitada,

        "cantidad_generada":
            cantidad_generada,

        "mensaje":
            "La rutina básica orientativa fue "
            "generada correctamente.",

        "rutina":
            rutina,
    }


# =========================================================
# 7. PRUEBA DIRECTA
# =========================================================

if __name__ == "__main__":

    respuesta = generar_respuesta_rutina(
        objetivo="HIPERTROFIA",
        nivel="PRINCIPIANTE",
        musculo="ESPALDA",
        tiempo=45,
        equipamiento_disponible=[
            "MANCUERNAS",
            "BANCO",
            "POLEA",
            "MAQUINA",
        ],
    )


    print(
        "\n=== ESTADO DE LA GENERACION ==="
    )

    print(
        "Estado:",
        respuesta["estado"]
    )

    print(
        "Cantidad solicitada:",
        respuesta[
            "cantidad_solicitada"
        ]
    )

    print(
        "Cantidad generada:",
        respuesta[
            "cantidad_generada"
        ]
    )

    print(
        "Mensaje:",
        respuesta["mensaje"]
    )


    rutina = respuesta[
        "rutina"
    ]


    print(
        "\n=== RUTINA GENERADA ==="
    )


    if rutina.empty:

        print(
            "No existen ejercicios "
            "recomendables compatibles."
        )


    else:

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


        print(
            resultado.to_string(
                index=False,
                formatters={
                    "PROBABILIDAD_PRIORIDAD":
                        "{:.2f}%".format
                }
            )
        )
