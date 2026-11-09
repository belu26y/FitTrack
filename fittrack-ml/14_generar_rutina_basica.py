import pandas as pd
import joblib


ARCHIVO = "dataset_fittrack_v1_final.xlsx"
RUTA_MODELO = "modelos/modelo_prioridad_fittrack.joblib"


# =========================================================
# 1. DATOS SIMULADOS DEL USUARIO
# =========================================================

OBJETIVO_USUARIO = "HIPERTROFIA"
NIVEL_USUARIO = "PRINCIPIANTE"
MUSCULO_SOLICITADO = "ESPALDA"
TIEMPO_DISPONIBLE = 45

EQUIPAMIENTO_DISPONIBLE = {
    "PESO_CORPORAL",
    "MANCUERNAS",
    "BANCO",
    "POLEA",
    "MAQUINA",
}


# =========================================================
# 2. CANTIDAD DE EJERCICIOS SEGUN TIEMPO
# =========================================================

CANTIDAD_POR_TIEMPO = {
    30: 3,
    45: 4,
    60: 5,
    90: 6,
}

cantidad_ejercicios = CANTIDAD_POR_TIEMPO[
    TIEMPO_DISPONIBLE
]


# =========================================================
# 3. CARGAR MODELO Y CATALOGOS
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


# =========================================================
# 4. FILTRAR POR MUSCULO PRINCIPAL
# =========================================================

ids_musculo = musculos[
    (musculos["GRUPO_MUSCULAR"] == MUSCULO_SOLICITADO)
    &
    (musculos["ROL"] == "PRINCIPAL")
]["ID_EJERCICIO"]


candidatos = ejercicios[
    ejercicios["ID_EJERCICIO"].isin(ids_musculo)
].copy()


# =========================================================
# 5. FILTRAR POR EQUIPAMIENTO
# =========================================================

equipamiento_por_ejercicio = (
    equipamiento
    .groupby("ID_EJERCICIO")["EQUIPAMIENTO"]
    .apply(set)
    .to_dict()
)


candidatos["EQUIPAMIENTO_REQUERIDO"] = (
    candidatos["ID_EJERCICIO"]
    .apply(
        lambda id_ejercicio:
        equipamiento_por_ejercicio.get(
            id_ejercicio,
            set()
        )
    )
)


candidatos = candidatos[
    candidatos["EQUIPAMIENTO_REQUERIDO"]
    .apply(
        lambda requerido:
        requerido.issubset(
            EQUIPAMIENTO_DISPONIBLE
        )
    )
].copy()


# =========================================================
# 6. PREPARAR VARIABLES PARA EL MODELO
# =========================================================

X_candidatos = pd.DataFrame(
    {
        "OBJETIVO":
            OBJETIVO_USUARIO,

        "NIVEL_EXPERIENCIA":
            NIVEL_USUARIO,

        "GRUPO_MUSCULAR":
            MUSCULO_SOLICITADO,

        "TIPO_EJERCICIO":
            candidatos["TIPO_EJERCICIO"],

        "DIFICULTAD_EJERCICIO":
            candidatos["DIFICULTAD"],

        "PATRON_MOVIMIENTO":
            candidatos["PATRON_MOVIMIENTO"],

        "MODALIDAD":
            candidatos["MODALIDAD"],

        "LATERALIDAD":
            candidatos["LATERALIDAD"],

        "DEMANDA_ESTABILIDAD":
            candidatos["DEMANDA_ESTABILIDAD"],
    }
)


# =========================================================
# 7. PREDICCION Y PROBABILIDADES
# =========================================================

candidatos["PRIORIDAD_PREDICHA"] = (
    modelo.predict(X_candidatos)
)


probabilidades = modelo.predict_proba(
    X_candidatos
)


for indice, clase in enumerate(modelo.classes_):

    candidatos[
        f"PROB_{clase}"
    ] = probabilidades[:, indice]


def obtener_probabilidad_predicha(fila):

    return fila[
        f"PROB_{fila['PRIORIDAD_PREDICHA']}"
    ]


candidatos["PROBABILIDAD_PRIORIDAD"] = (
    candidatos.apply(
        obtener_probabilidad_predicha,
        axis=1
    )
)


# =========================================================
# 8. ORDENAR CANDIDATOS
# =========================================================

ORDEN_PRIORIDAD = {
    "ALTA": 3,
    "MEDIA": 2,
    "BAJA": 1,
}


candidatos["ORDEN_PRIORIDAD"] = (
    candidatos["PRIORIDAD_PREDICHA"]
    .map(ORDEN_PRIORIDAD)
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


# =========================================================
# 9. SELECCIONAR EJERCICIOS
#    RESPETANDO PRIORIDAD Y DIVERSIDAD
# =========================================================

seleccionados = []

ids_seleccionados = set()


# Procesamos las prioridades en orden:
# ALTA -> MEDIA -> BAJA

for prioridad in ["ALTA", "MEDIA", "BAJA"]:

    candidatos_prioridad = candidatos[
        candidatos["PRIORIDAD_PREDICHA"]
        == prioridad
    ]

    patrones_utilizados_prioridad = set()


    # -----------------------------------------------------
    # Primera pasada:
    # dentro de la misma prioridad,
    # preferir patrones diferentes.
    # -----------------------------------------------------

    for _, ejercicio in candidatos_prioridad.iterrows():

        patron = ejercicio["PATRON_MOVIMIENTO"]

        if (
            patron not in patrones_utilizados_prioridad
            and
            ejercicio["ID_EJERCICIO"]
            not in ids_seleccionados
        ):

            seleccionados.append(ejercicio)

            ids_seleccionados.add(
                ejercicio["ID_EJERCICIO"]
            )

            patrones_utilizados_prioridad.add(
                patron
            )

        if len(seleccionados) == cantidad_ejercicios:
            break


    if len(seleccionados) == cantidad_ejercicios:
        break


    # -----------------------------------------------------
    # Segunda pasada:
    # si todavía faltan ejercicios,
    # completar con los mejores de esa prioridad.
    # -----------------------------------------------------

    for _, ejercicio in candidatos_prioridad.iterrows():

        if (
            ejercicio["ID_EJERCICIO"]
            not in ids_seleccionados
        ):

            seleccionados.append(ejercicio)

            ids_seleccionados.add(
                ejercicio["ID_EJERCICIO"]
            )

        if len(seleccionados) == cantidad_ejercicios:
            break


    if len(seleccionados) == cantidad_ejercicios:
        break


rutina = pd.DataFrame(seleccionados)


# =========================================================
# 10. REGLAS BASICAS DE SERIES Y REPETICIONES
# =========================================================

if OBJETIVO_USUARIO == "HIPERTROFIA":

    series = 3
    repeticiones = "8-12"

elif OBJETIVO_USUARIO == "FUERZA":

    series = 4
    repeticiones = "4-6"

else:

    series = 3
    repeticiones = "12-20"


rutina["SERIES"] = series
rutina["REPETICIONES"] = repeticiones


# =========================================================
# 11. MOSTRAR RUTINA
# =========================================================

print("\n=== PERFIL ===")

print("Objetivo:", OBJETIVO_USUARIO)
print("Nivel:", NIVEL_USUARIO)
print("Musculo:", MUSCULO_SOLICITADO)
print("Tiempo:", TIEMPO_DISPONIBLE, "minutos")


print("\n=== RUTINA BASICA ORIENTATIVA ===")


resultado = rutina[
    [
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