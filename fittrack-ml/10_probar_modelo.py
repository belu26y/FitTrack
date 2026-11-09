import pandas as pd
import joblib


RUTA_MODELO = "modelos/modelo_prioridad_fittrack.joblib"


# =========================================================
# 1. CARGAR MODELO
# =========================================================

modelo = joblib.load(RUTA_MODELO)

print("\n=== MODELO CARGADO CORRECTAMENTE ===")


# =========================================================
# 2. SIMULAR UN EJERCICIO CANDIDATO
# =========================================================

ejercicio = pd.DataFrame(
    [
        {
            "OBJETIVO": "HIPERTROFIA",
            "NIVEL_EXPERIENCIA": "PRINCIPIANTE",
            "GRUPO_MUSCULAR": "ESPALDA",
            "TIPO_EJERCICIO": "COMPUESTO",
            "DIFICULTAD_EJERCICIO": "BASICA",
            "PATRON_MOVIMIENTO": "TIRON_HORIZONTAL",
            "MODALIDAD": "MAQUINA",
            "LATERALIDAD": "BILATERAL",
            "DEMANDA_ESTABILIDAD": "BAJA",
        }
    ]
)


# =========================================================
# 3. HACER PREDICCION
# =========================================================

prediccion = modelo.predict(ejercicio)[0]


print("\n=== DATOS DE ENTRADA ===")

print(ejercicio.to_string(index=False))


print("\n=== PRIORIDAD PREDICHA ===")

print(prediccion)