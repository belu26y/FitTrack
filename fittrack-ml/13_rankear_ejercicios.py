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

EQUIPAMIENTO_DISPONIBLE = {
    "PESO_CORPORAL",
    "MANCUERNAS",
    "BANCO",
    "POLEA",
    "MAQUINA",
}


# =========================================================
# 2. CARGAR MODELO
# =========================================================

modelo = joblib.load(RUTA_MODELO)


# =========================================================
# 3. CARGAR CATALOGOS
# =========================================================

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

ejercicios_musculo = musculos[
    (musculos["GRUPO_MUSCULAR"] == MUSCULO_SOLICITADO)
    &
    (musculos["ROL"] == "PRINCIPAL")
]["ID_EJERCICIO"]


candidatos = ejercicios[
    ejercicios["ID_EJERCICIO"].isin(
        ejercicios_musculo
    )
].copy()


# =========================================================
# 5. OBTENER EQUIPAMIENTO REQUERIDO
# =========================================================

equipamiento_por_ejercicio = (
    equipamiento
    .groupby("ID_EJERCICIO")["EQUIPAMIENTO"]
    .apply(set)
    .to_dict()
)


def obtener_equipamiento(id_ejercicio):

    return equipamiento_por_ejercicio.get(
        id_ejercicio,
        set()
    )


candidatos["EQUIPAMIENTO_REQUERIDO"] = (
    candidatos["ID_EJERCICIO"]
    .apply(obtener_equipamiento)
)


# =========================================================
# 6. FILTRAR POR EQUIPAMIENTO DISPONIBLE
# =========================================================

def tiene_equipamiento(requerido):

    return requerido.issubset(
        EQUIPAMIENTO_DISPONIBLE
    )


candidatos = candidatos[
    candidatos["EQUIPAMIENTO_REQUERIDO"]
    .apply(tiene_equipamiento)
].copy()


# =========================================================
# 7. CONSTRUIR ENTRADA PARA EL MODELO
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
# 8. PREDICCIONES
# =========================================================

predicciones = modelo.predict(
    X_candidatos
)

probabilidades = modelo.predict_proba(
    X_candidatos
)


candidatos["PRIORIDAD_PREDICHA"] = (
    predicciones
)


# =========================================================
# 9. PROBABILIDADES POR CLASE
# =========================================================

for indice, clase in enumerate(
    modelo.classes_
):

    candidatos[
        f"PROB_{clase}"
    ] = probabilidades[:, indice]


# =========================================================
# 10. PUNTAJE PARA ORDENAR DENTRO DE LA CLASE
# =========================================================

def probabilidad_predicha(fila):

    clase = fila[
        "PRIORIDAD_PREDICHA"
    ]

    return fila[
        f"PROB_{clase}"
    ]


candidatos[
    "PROBABILIDAD_PRIORIDAD"
] = candidatos.apply(
    probabilidad_predicha,
    axis=1
)


# =========================================================
# 11. ORDEN DE PRIORIDAD
# =========================================================

orden_prioridad = {
    "ALTA": 3,
    "MEDIA": 2,
    "BAJA": 1,
}


candidatos[
    "ORDEN_PRIORIDAD"
] = candidatos[
    "PRIORIDAD_PREDICHA"
].map(
    orden_prioridad
)


# =========================================================
# 12. RANKING FINAL
# =========================================================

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
# 13. MOSTRAR RESULTADOS
# =========================================================

print("\n=== CONTEXTO DEL USUARIO ===")

print(
    "Objetivo:",
    OBJETIVO_USUARIO
)

print(
    "Nivel:",
    NIVEL_USUARIO
)

print(
    "Musculo:",
    MUSCULO_SOLICITADO
)

print(
    "Equipamiento disponible:",
    sorted(EQUIPAMIENTO_DISPONIBLE)
)


print("\n=== CANDIDATOS COMPATIBLES ===")

print(
    "Total:",
    len(candidatos)
)


resultado = candidatos[
    [
        "ID_EJERCICIO",
        "NOMBRE_EJERCICIO",
        "DIFICULTAD",
        "EQUIPAMIENTO_REQUERIDO",
        "PRIORIDAD_PREDICHA",
        "PROBABILIDAD_PRIORIDAD",
        "PROB_ALTA",
        "PROB_MEDIA",
        "PROB_BAJA",
    ]
].copy()


resultado[
    "PROBABILIDAD_PRIORIDAD"
] *= 100

resultado[
    "PROB_ALTA"
] *= 100

resultado[
    "PROB_MEDIA"
] *= 100

resultado[
    "PROB_BAJA"
] *= 100


print(
    "\n=== RANKING DE EJERCICIOS ==="
)

print(
    resultado.to_string(
        index=False,
        formatters={
            "PROBABILIDAD_PRIORIDAD":
                "{:.2f}%".format,

            "PROB_ALTA":
                "{:.2f}%".format,

            "PROB_MEDIA":
                "{:.2f}%".format,

            "PROB_BAJA":
                "{:.2f}%".format,
        }
    )
)