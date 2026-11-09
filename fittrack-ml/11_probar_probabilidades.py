import pandas as pd
import joblib


RUTA_MODELO = "modelos/modelo_prioridad_fittrack.joblib"


# =========================================================
# 1. CARGAR MODELO
# =========================================================

modelo = joblib.load(RUTA_MODELO)

print("\n=== MODELO CARGADO CORRECTAMENTE ===")


# =========================================================
# 2. CASO DE PRUEBA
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
# 3. PREDICCION
# =========================================================

prediccion = modelo.predict(ejercicio)[0]

probabilidades = modelo.predict_proba(ejercicio)[0]

clases = modelo.classes_


# =========================================================
# 4. MOSTRAR RESULTADOS
# =========================================================

print("\n=== PRIORIDAD PREDICHA ===")
print(prediccion)


print("\n=== PROBABILIDADES ESTIMADAS ===")

for clase, probabilidad in zip(clases, probabilidades):

    print(
        f"{clase}: "
        f"{probabilidad * 100:.2f}%"
    )