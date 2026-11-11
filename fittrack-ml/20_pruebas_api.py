import unittest
from hashlib import sha256
from pathlib import Path

from fastapi.testclient import TestClient

from api_fittrack import app


client = TestClient(app)


class TestApiFitTrack(unittest.TestCase):
    def test_abdominales_con_banco_predicador(self):
        payload = dict(objetivo="HIPERTROFIA", nivel="AVANZADO", musculo="CORE",
                       tiempo=45, equipamiento=["BANCO_PREDICADOR"])
        invalid = client.post("/api/v1/rutinas/generar", json=payload)
        self.assertEqual(invalid.status_code, 400)
        self.assertIn("Grupo muscular no válido", invalid.json()["detail"])
        payload["musculo"] = "ABDOMINALES"
        valid = client.post("/api/v1/rutinas/generar", json=payload)
        self.assertEqual(valid.status_code, 200)
        self.assertEqual(valid.json()["estado"], "INCOMPLETA")
        self.assertEqual(valid.json()["cantidad_generada"], 3)

    # =====================================================
    # 1. HEALTH CHECK
    # =====================================================

    def test_01_salud(self):

        response = client.get(
            "/api/v1/salud"
        )

        self.assertEqual(
            response.status_code,
            200
        )

        data = response.json()

        self.assertEqual(
            data["estado"],
            "OK"
        )

        self.assertEqual(
            data["servicio"],
            "FitTrack ML"
        )
        self.assertEqual(data["modelo"], "random_forest_prioridad")
        artifact = Path(__file__).parent / "modelos" / "modelo_prioridad_fittrack.joblib"
        self.assertEqual(data["version"], sha256(artifact.read_bytes()).hexdigest())


    # =====================================================
    # 2. RUTINA COMPLETA
    # =====================================================

    def test_02_rutina_completa(self):

        payload = {
            "objetivo": "HIPERTROFIA",
            "nivel": "PRINCIPIANTE",
            "musculo": "ESPALDA",
            "tiempo": 45,
            "equipamiento": [
                "MANCUERNAS",
                "BANCO",
                "POLEA",
                "MAQUINA"
            ]
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            200
        )

        data = response.json()

        self.assertEqual(
            data["estado"],
            "COMPLETA"
        )

        self.assertEqual(
            data["cantidad_solicitada"],
            4
        )

        self.assertEqual(
            data["cantidad_generada"],
            4
        )

        self.assertEqual(
            len(data["rutina"]),
            4
        )


    # =====================================================
    # 3. RUTINA INCOMPLETA
    # =====================================================

    def test_03_rutina_incompleta(self):

        payload = {
            "objetivo": "HIPERTROFIA",
            "nivel": "PRINCIPIANTE",
            "musculo": "ABDOMINALES",
            "tiempo": 30,
            "equipamiento": []
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            200
        )

        data = response.json()

        self.assertEqual(
            data["estado"],
            "INCOMPLETA"
        )

        self.assertEqual(
            data["cantidad_solicitada"],
            3
        )

        self.assertEqual(
            data["cantidad_generada"],
            2
        )


    # =====================================================
    # 4. SIN CANDIDATOS
    # =====================================================

    def test_04_sin_candidatos(self):

        payload = {
            "objetivo": "HIPERTROFIA",
            "nivel": "PRINCIPIANTE",
            "musculo": "ESPALDA",
            "tiempo": 45,
            "equipamiento": []
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            200
        )

        data = response.json()

        self.assertEqual(
            data["estado"],
            "SIN_CANDIDATOS"
        )

        self.assertEqual(
            data["cantidad_generada"],
            0
        )

        self.assertEqual(
            data["rutina"],
            []
        )


    # =====================================================
    # 5. OBJETIVO INVALIDO
    # =====================================================

    def test_05_objetivo_invalido(self):

        payload = {
            "objetivo": "BAJAR_PESO",
            "nivel": "PRINCIPIANTE",
            "musculo": "ESPALDA",
            "tiempo": 45,
            "equipamiento": [
                "MANCUERNAS",
                "BANCO"
            ]
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            400
        )

        data = response.json()

        self.assertIn(
            "Objetivo no válido",
            data["detail"]
        )


    # =====================================================
    # 6. NORMALIZACION
    # =====================================================

    def test_06_normalizacion(self):

        payload = {
            "objetivo": "  hipertrofia  ",
            "nivel": "principiante",
            "musculo": "espalda",
            "tiempo": 45,
            "equipamiento": [
                "mancuernas",
                "banco",
                "polea",
                "maquina"
            ]
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            200
        )

        data = response.json()

        self.assertEqual(
            data["estado"],
            "COMPLETA"
        )


    # =====================================================
    # 7. TIEMPO INVALIDO
    # =====================================================

    def test_07_tiempo_invalido(self):

        payload = {
            "objetivo": "HIPERTROFIA",
            "nivel": "PRINCIPIANTE",
            "musculo": "ESPALDA",
            "tiempo": 37,
            "equipamiento": []
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        self.assertEqual(
            response.status_code,
            400
        )


    # =====================================================
    # 8. CAMPO OBLIGATORIO AUSENTE
    # =====================================================

    def test_08_campo_obligatorio_ausente(self):

        payload = {
            "objetivo": "HIPERTROFIA",
            "nivel": "PRINCIPIANTE",
            "tiempo": 45,
            "equipamiento": []
        }

        response = client.post(
            "/api/v1/rutinas/generar",
            json=payload
        )

        # FastAPI/Pydantic rechaza el request
        # antes de ejecutar nuestra función.
        self.assertEqual(
            response.status_code,
            422
        )


if __name__ == "__main__":

    unittest.main(
        verbosity=2
    )
