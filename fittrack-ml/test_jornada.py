import unittest

from fastapi.testclient import TestClient

from api_fittrack import app
from generador_reutilizable import ejercicios, musculos

client = TestClient(app)
GRUPOS = musculos.groupby("ID_EJERCICIO")
CANDIDATOS = [
    dict(id=int(row.ID_EJERCICIO[1:]), codigo=row.ID_EJERCICIO,
         dificultad={"BASICA": "PRINCIPIANTE", "INTERMEDIA": "INTERMEDIO", "AVANZADA": "AVANZADO"}[row.DIFICULTAD],
         principales=GRUPOS.get_group(row.ID_EJERCICIO).query("ROL == 'PRINCIPAL'").GRUPO_MUSCULAR.tolist(),
         secundarios=GRUPOS.get_group(row.ID_EJERCICIO).query("ROL == 'SECUNDARIO'").GRUPO_MUSCULAR.tolist())
    for row in ejercicios.itertuples()
]


class JornadaTests(unittest.TestCase):
    def jornada(self, objetivos, grupos, minutos, candidatos=CANDIDATOS, nivel="AVANZADO"):
        response = client.post("/api/v1/rutinas/jornada", json=dict(
            objetivos=objetivos, grupos=grupos, minutos=minutos, nivel=nivel, candidatos=candidatos))
        self.assertEqual(response.status_code, 200, response.text)
        result = response.json()
        self.assertTrue(result["ejercicios"])
        ids = [e["idEjercicio"] for e in result["ejercicios"]]
        self.assertEqual(len(ids), len(set(ids)))
        self.assertLessEqual(result["minutosEstimados"], minutos)
        self.assertLessEqual(len(ids), 10)
        catalog = {c["id"]: c for c in candidatos}
        self.assertTrue(all(set(grupos).intersection(catalog[i]["principales"] + catalog[i]["secundarios"]) for i in ids))
        return result

    def test_all_groups_with_dataset_candidates(self):
        for grupo in sorted({g for c in CANDIDATOS for g in c["principales"] + c["secundarios"]}):
            with self.subTest(grupo=grupo):
                self.assertFalse(self.jornada(["HIPERTROFIA"], [grupo], 45)["gruposSinCobertura"])

    def test_goals_include_domain_only_strategies(self):
        for goal in ["HIPERTROFIA", "FUERZA", "RESISTENCIA_MUSCULAR", "PERDER_PESO", "MEJORAR_CONDICION", "MANTENER_ACTIVIDAD"]:
            with self.subTest(goal=goal):
                result = self.jornada([goal], ["PECHO"], 45)
                self.assertEqual(result["modeloAplicado"], goal in {"HIPERTROFIA", "FUERZA", "RESISTENCIA_MUSCULAR"})

    def test_coverage_and_durations(self):
        for goals, groups, time in [
            (["HIPERTROFIA"], ["PECHO"], 45), (["FUERZA"], ["ESPALDA"], 90),
            (["HIPERTROFIA"], ["ESPALDA", "BICEPS"], 60),
            (["HIPERTROFIA"], ["CUADRICEPS", "GLUTEOS"], 75),
            (["HIPERTROFIA", "FUERZA"], ["PECHO", "HOMBROS", "TRICEPS"], 90),
            (["FUERZA"], ["PECHO", "TRICEPS"], 90),
            (["HIPERTROFIA"], ["ABDOMINALES"], 30), (["HIPERTROFIA"], ["ABDOMINALES"], 45),
        ]:
            with self.subTest(groups=groups, time=time):
                self.assertFalse(self.jornada(goals, groups, time)["gruposSinCobertura"])
        counts = [self.jornada(["HIPERTROFIA"], ["PECHO", "ESPALDA"], t)["cantidadGenerada"]
                  for t in [30,45,60,75,90,120]]
        self.assertEqual(counts, sorted(counts))
        self.assertGreater(counts[-1], counts[0])

    def test_legacy_is_partial_and_level_safe(self):
        candidates = [dict(id=999, codigo=None, dificultad="PRINCIPIANTE", principales=["ABDUCTORES"], secundarios=[]),
                      dict(id=1000, codigo=None, dificultad="AVANZADO", principales=["ABDUCTORES"], secundarios=[])]
        result = self.jornada(["HIPERTROFIA"], ["ABDUCTORES", "PECHO"], 45, candidates, "PRINCIPIANTE")
        self.assertEqual(result["cantidadGenerada"], 1)
        self.assertEqual(result["gruposSinCobertura"], ["PECHO"])
        self.assertFalse(result["modeloAplicado"])
        self.assertEqual(result["ejercicios"][0]["series"], 2)

    def test_contextual_preference_is_optional_and_never_a_predictor(self):
        from unittest.mock import patch
        from generador_reutilizable import modelo
        first = dict(CANDIDATOS[0], id=501)
        second = dict(first, id=502)
        groups = first["principales"]
        base = self.jornada(["HIPERTROFIA"], groups, 30, [first, second])
        self.assertEqual(base["ejercicios"][0]["idEjercicio"], 501)
        original = modelo.predict_proba
        def check(frame):
            self.assertEqual(len(frame.columns), 9)
            self.assertNotIn("preferencia", frame.columns)
            return original(frame)
        with patch.object(modelo, "predict_proba", side_effect=check):
            preferred = self.jornada(["HIPERTROFIA"], groups, 30, [first, dict(second, preferencia=1)])
        self.assertEqual(preferred["ejercicios"][0]["idEjercicio"], 502)
        self.assertEqual(base["version"], preferred["version"])
        invalid = client.post("/api/v1/rutinas/jornada", json=dict(objetivos=["HIPERTROFIA"], grupos=groups,
            minutos=30, nivel="AVANZADO", candidatos=[dict(first, preferencia=3)]))
        self.assertEqual(invalid.status_code, 422)

    def test_forest_contribution_with_identical_candidates(self):
        from unittest.mock import patch
        import numpy as np
        from generador_reutilizable import modelo

        from jornada import Jornada, construir

        request = Jornada(objetivos=["HIPERTROFIA"], grupos=["PECHO"], minutos=45,
                          nivel="AVANZADO", candidatos=CANDIDATOS)
        combined = construir(request)
        neutral = np.asarray([float(label == "MEDIA") for label in modelo.classes_])
        with patch.object(modelo, "predict_proba", side_effect=lambda rows: np.tile(neutral, (len(rows), 1))):
            rules = construir(request)

        order = [exercise["idEjercicio"] for exercise in combined["ejercicios"]]
        neutral_order = [exercise["idEjercicio"] for exercise in rules["ejercicios"]]
        self.assertNotEqual(order, neutral_order)
        self.assertEqual(combined["minutosEstimados"], rules["minutosEstimados"])
        self.assertEqual(combined["gruposSinCobertura"], rules["gruposSinCobertura"])
        print(f"PECHO/HIPERTROFIA: RF {order}; reglas con prioridad neutral {neutral_order}")

    def test_ranking_trace_matches_executed_choices_without_new_predictors(self):
        result = self.jornada(["HIPERTROFIA"], ["PECHO"], 45)
        self.assertEqual([e["idEjercicio"] for e in result["ejercicios"]],
                         [e["idEjercicio"] for e in result["trazaRanking"]])
        self.assertTrue(any(e["votosModelo"] for e in result["trazaRanking"]))
        domain = self.jornada(["MANTENER_ACTIVIDAD"], ["PECHO"], 45)
        self.assertTrue(all(not e["votosModelo"] for e in domain["trazaRanking"]))

    def test_2c_vs_2d1_same_context_preserves_ranking_restrictions_and_time(self):
        from fixtures.jornada_2c import construir as before, Jornada as BeforeInput
        from jornada import construir, Jornada
        for goal in ["HIPERTROFIA", "FUERZA", "MANTENER_ACTIVIDAD"]:
            for level in ["PRINCIPIANTE", "AVANZADO"]:
                # The same externally filtered candidates represent availability and explicit exclusions.
                candidates = [dict(c, preferencia=1 if n == 0 else 0)
                              for n, c in enumerate(CANDIDATOS[1:])]
                data = dict(objetivos=[goal], grupos=["PECHO", "ESPALDA"],
                            nivel=level, minutos=60, candidatos=candidates)
                old = before(BeforeInput(**data))
                new = construir(Jornada(**data))
                trace = new.pop("trazaRanking")
                self.assertEqual(old, new)
                self.assertEqual([e["idEjercicio"] for e in trace],
                                 [e["idEjercicio"] for e in new["ejercicios"]])
