from copy import deepcopy
from datetime import timedelta
import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from ampliar_historial import generate, date
from exportar_experiencias import DATASET, MODEL, export


def fixtures():
    example = {"id_sesion": 101, "id_usuario": 201, "id_solicitud": 301, "id_recomendado": 401,
               "autorizado": True, "revocado": False, "modelo": MODEL, "dataset": DATASET,
               "ejecucion": "REALIZADO", "estrellas": 4, "valor": "ADECUADO", "revision": "ACEPTADO",
               "prioridad": "MEDIA", "fundamento": "COMPATIBILIDAD_CON_AJUSTES",
               "predictores": {"OBJETIVO": "FUERZA", "NIVEL_EXPERIENCIA": "INTERMEDIO",
                   "GRUPO_MUSCULAR": "PECHO", "TIPO_EJERCICIO": "COMPUESTO", "DIFICULTAD_EJERCICIO": "INTERMEDIA",
                   "PATRON_MOVIMIENTO": "EMPUJE_HORIZONTAL", "MODALIDAD": "PESO_LIBRE",
                   "LATERALIDAD": "BILATERAL", "DEMANDA_ESTABILIDAD": "MEDIA"}}
    rows = [example]
    for n, overrides in enumerate([
        {"autorizado": False}, {"revocado": True}, {"revision": "PENDIENTE"},
        {"predictores": None}, {"ejecucion": "SUSTITUIDO"}, {"id_usuario": 204},
        {"predictores": dict(example["predictores"], GRUPO_MUSCULAR="ESPALDA")},
        {"predictores": dict(example["predictores"], GRUPO_MUSCULAR="ESPALDA"), "prioridad": "BAJA",
         "fundamento": "COMPATIBILIDAD_LIMITADA"},
    ], 1):
        rows.append(dict(deepcopy(example), **overrides, id_sesion=101+n))
    return rows


class ExperimentalTests(unittest.TestCase):
    def test_exportacion_aisla_y_seudonimiza_y_agrupa(self):
        rows = fixtures()
        rows[0]["correo"] = "sentinel@example.test"
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            a = export(rows, root/"a", "fixture-v1", "fixture", "fixture-local-only-not-a-real-secret")
            b = export(rows, root/"b", "fixture-v1", "fixture", "fixture-local-only-not-a-real-secret")
            self.assertEqual(a["sha256"], b["sha256"])
            self.assertEqual(a["filas"], 1)
            self.assertEqual(a["estructuras"], 1)
            self.assertEqual(a["exclusiones"]["sin_autorizacion_vigente"], 2)
            self.assertEqual(a["exclusiones"]["duplicados_vector_etiqueta"], 1)
            self.assertEqual(a["exclusiones"]["conflicto_etiquetas"], 2)
            trace = json.loads((root/"a/PROCEDENCIA-CANDIDATO.json").read_text())
            self.assertEqual(len(trace[0]["personas"]), 2)
            for path in (root/"a").iterdir():
                payload = path.read_text()
                self.assertNotIn("sentinel",payload)
                self.assertNotIn("id_usuario",payload)
                if path.name in a["sha256"]:
                    self.assertEqual(hashlib.sha256(path.read_bytes()).hexdigest(),a["sha256"][path.name])

    def test_historial_extremos_constancia_y_cancelacion(self):
        today = date.today()
        data = generate(today)
        self.assertEqual(generate(today), data)
        self.assertEqual(len(data["perfiles"]), 9)
        cancelled = next(row for row in data["sesiones"] if row["estado"] == "CANCELADA")
        self.assertNotIn(cancelled["id"], {x["sesion"] for x in data["ejecuciones"]})
        constancy = {x["fecha"] for x in data["sesiones"] if x["estado"] == "COMPLETADA" and x["perfil"] == "S05-05"}
        self.assertTrue(all((today-timedelta(days=n)).isoformat() in constancy for n in (11,12,13)))
        time = [x for x in data["ejecuciones"] if x["ejercicio"] == "E099"]
        self.assertEqual([x["segundos_por_serie"] for x in time], [20,24,28,32])
        self.assertTrue(all(x["volumen_kg_rep"] is None for x in time))


if __name__ == "__main__":
    unittest.main()
