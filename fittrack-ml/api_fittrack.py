from hmac import compare_digest
import os

from fastapi import Depends, FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from generador_reutilizable import MODELO, generar_respuesta_rutina


def autenticar_ml(x_fittrack_ml_key: str = Header(default="")):
    esperada = os.environ.get("FITTRACK_ML_API_KEY", "")
    if not esperada and os.environ.get("RENDER") == "true":
        raise HTTPException(status_code=503, detail="Servicio ML no configurado.")
    if esperada and not compare_digest(esperada.encode(), x_fittrack_ml_key.encode()):
        raise HTTPException(status_code=401, detail="Credencial ML inválida.")


# =========================================================
# 1. CREAR APLICACION FASTAPI
# =========================================================

app = FastAPI(
    title="FitTrack - Servicio de Recomendacion",
    description=(
        "Servicio REST para la generacion de rutinas "
        "basicas orientativas asistidas por Machine Learning."
    ),
    version="1.0.0",
)


# =========================================================
# 2. MODELO DE ENTRADA
# =========================================================

class SolicitudRutina(BaseModel):

    objetivo: str

    nivel: str

    musculo: str

    tiempo: int

    equipamiento: list[str] = Field(
        default_factory=list
    )


# =========================================================
# 3. ENDPOINT DE SALUD
# =========================================================

@app.get("/api/v1/salud")
def verificar_salud():

    return {
        **MODELO,
        "estado": "OK",
        "servicio": "FitTrack ML",
        "mensaje": "El servicio se encuentra disponible."
    }


# =========================================================
# 4. ENDPOINT PARA GENERAR RUTINA
# =========================================================

@app.post("/api/v1/rutinas/generar", dependencies=[Depends(autenticar_ml)])
def generar_rutina_api(
    solicitud: SolicitudRutina
):

    try:

        respuesta = generar_respuesta_rutina(
            objetivo=solicitud.objetivo,
            nivel=solicitud.nivel,
            musculo=solicitud.musculo,
            tiempo=solicitud.tiempo,
            equipamiento_disponible=solicitud.equipamiento,
        )


        rutina_df = respuesta["rutina"]

        ejercicios_respuesta = []


        # -------------------------------------------------
        # Convertir DataFrame a respuesta JSON
        # -------------------------------------------------

        if not rutina_df.empty:

            for _, fila in rutina_df.iterrows():

                ejercicios_respuesta.append(
                    {
                        "id_ejercicio":
                            str(
                                fila[
                                    "ID_EJERCICIO"
                                ]
                            ),

                        "nombre":
                            str(
                                fila[
                                    "NOMBRE_EJERCICIO"
                                ]
                            ),

                        "patron_movimiento":
                            str(
                                fila[
                                    "PATRON_MOVIMIENTO"
                                ]
                            ),

                        "dificultad":
                            str(
                                fila[
                                    "DIFICULTAD"
                                ]
                            ),

                        "prioridad":
                            str(
                                fila[
                                    "PRIORIDAD_PREDICHA"
                                ]
                            ),

                        "probabilidad_estimada":
                            round(
                                float(
                                    fila[
                                        "PROBABILIDAD_PRIORIDAD"
                                    ]
                                )
                                * 100,
                                2
                            ),

                        "series":
                            int(
                                fila[
                                    "SERIES"
                                ]
                            ),

                        "repeticiones":
                            str(
                                fila[
                                    "REPETICIONES"
                                ]
                            ),
                    }
                )


        # -------------------------------------------------
        # Respuesta final
        # -------------------------------------------------

        return {
            **MODELO,
            "estado":
                respuesta["estado"],

            "cantidad_solicitada":
                respuesta[
                    "cantidad_solicitada"
                ],

            "cantidad_generada":
                respuesta[
                    "cantidad_generada"
                ],

            "mensaje":
                respuesta["mensaje"],

            "rutina":
                ejercicios_respuesta,
        }


    except ValueError as error:

        raise HTTPException(
            status_code=400,
            detail=str(error)
        )

from jornada import Jornada, construir


@app.post("/api/v1/rutinas/jornada", dependencies=[Depends(autenticar_ml)])
def generar_jornada(solicitud: Jornada):
    try:
        return construir(solicitud)
    except ValueError as error:
        raise HTTPException(status_code=400, detail=str(error))
