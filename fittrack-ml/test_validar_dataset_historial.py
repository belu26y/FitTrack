"""Pruebas del auditor con filas alteradas en memoria; nunca escribe Excel."""

import importlib.util
from datetime import date
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch


SPEC = importlib.util.spec_from_file_location(
    "validator", Path(__file__).with_name("21_validar_dataset_historial.py"))
validator = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(validator)


class ValidationTests(unittest.TestCase):
    def audit_user(self, sheet=None, changes=None, row_index=1, user_index=0):
        audit = validator.Audit()
        source, _ = audit.workbook(validator.ROOT / "dataset_fittrack_v1_final.xlsx", set())
        muscles = {r[0]: r[1] for r in source["EJERCICIO_MUSCULOS"][1:] if r[2] == "PRINCIPAL"}
        audit.catalog = {r[0]: {"NOMBRE_EJERCICIO": r[1], "GRUPO_PRINCIPAL": muscles[r[0]]}
                         for r in source["EJERCICIOS"][1:]}
        path = validator.DATA / validator.EXPECTED[user_index]
        sheets, epoch = audit.workbook(path, set())
        if sheet:
            rows = sheets[sheet]
            row = list(rows[row_index])
            for field, value in changes.items():
                row[rows[0].index(field)] = value
            rows[row_index] = tuple(row)
        with patch.object(audit, "workbook", return_value=(sheets, epoch)):
            audit.user(path, date(2026, 12, 21), {"INTERMEDIO"}, {"HIPERTROFIA", "FUERZA"})
        return audit

    def test_real_user(self):
        audit = self.audit_user()
        self.assertEqual(audit.errors, [])
        self.assertEqual(audit.stats["sesiones"], 125)
        self.assertEqual(audit.stats["series"], 1766)
        self.assertEqual(audit.stats["adicionales"], 8)
        self.assertTrue(all(w.startswith("INFORMATIVA:") for w in audit.warnings))

    def test_additional_requires_complete_plan_in_original_positions(self):
        base = {1: "E044", 2: "E009"}
        planned = [{"ORDEN": order, "ID_EJERCICIO": eid, "SUSTITUCION": "NO"}
                   for order, eid in base.items()]
        extra = {"ORDEN": 3, "ID_EJERCICIO": "E061", "SUSTITUCION": "NO"}
        self.assertTrue(validator.is_additional(extra, base, planned + [extra]))
        other_extra = {**extra, "ID_EJERCICIO": "E073"}
        self.assertTrue(validator.is_additional(other_extra, base, planned + [other_extra]))
        self.assertFalse(validator.is_additional(extra, base, planned[1:] + [extra]))
        shifted = [{**planned[0], "ORDEN": 4}, planned[1], extra]
        self.assertFalse(validator.is_additional(extra, base, shifted))
        self.assertFalse(validator.is_additional({**extra, "SUSTITUCION": "SI"}, base, planned + [extra]))
        self.assertFalse(validator.is_additional({**extra, "ORDEN": 2}, base, planned + [extra]))
        self.assertFalse(validator.is_additional(extra, {}, [extra]))
        self.assertFalse(validator.is_additional(planned[0], base, planned))

    def test_unplanned_replacement_still_warns(self):
        audit = self.audit_user("EJECUCIONES", {"ID_EJERCICIO": "E073",
                                                "NOMBRE_EJERCICIO": "Curl de bíceps en polea baja",
                                                "GRUPO_PRINCIPAL": "BICEPS"})
        self.assertTrue(any("sin evidencia suficiente" in warning for warning in audit.warnings))
        self.assertEqual(audit.stats["adicionales"], 8)

    def test_mateo_preserves_two_completed_and_one_cancelled(self):
        audit = self.audit_user(user_index=1)
        self.assertEqual(audit.errors, [])
        self.assertEqual(audit.stats["COMPLETADA"], 93)
        self.assertEqual(audit.stats["CANCELADA"], 1)
        self.assertEqual(audit.users[0]["weekly"]["2026-10-26"], 2)
        self.assertTrue(all(w.startswith("INFORMATIVA:") for w in audit.warnings))
        self.assertTrue(audit.warnings[0].startswith("INFORMATIVA:"))

    def test_full_dataset_totals_and_additional_evidence(self):
        audit = validator.Audit()
        with patch.object(audit, "report"):
            self.assertEqual(audit.run(), 0)
        self.assertEqual(audit.errors, [])
        self.assertTrue(all(w.startswith("INFORMATIVA:") for w in audit.warnings))
        self.assertEqual(len(audit.users), 10)
        for key, expected in {"COMPLETADA": 802, "CANCELADA": 3, "mediciones": 53,
                              "ejecuciones": 3508, "series": 10830, "adicionales": 49}.items():
            self.assertEqual(audit.stats[key], expected)
        self.assertEqual(audit.unknown, set())
        self.assertEqual(audit.mismatches, set())
        self.assertEqual(len(audit.exercise_ids), 30)
        self.assertEqual({r["ejercicio"] for r in audit.additionals}, {"E061"})
        self.assertEqual(validator.Counter(r["usuario"] for r in audit.additionals),
                         {"U001": 8, "U002": 10, "U003": 2, "U004": 6, "U005": 5,
                          "U006": 5, "U008": 6, "U009": 4, "U010": 3})

    def test_series_dates_and_numeric_boundaries(self):
        from openpyxl.utils.datetime import CALENDAR_WINDOWS_1900
        self.assertEqual(validator.as_date(37329, CALENDAR_WINDOWS_1900), date(2002, 3, 14))
        self.assertEqual(validator.series({"S1_CARGA_KG": 0, "S1_REPS": 10,
                                          "S2_CARGA_KG": None, "S2_REPS": None}), [(1, 0, 10)])
        for invalid in (float("nan"), float("inf"), True, "10"):
            self.assertFalse(validator.number(invalid))
        with self.assertRaises(ValueError):
            validator.as_date("2026-02-30")

    def test_zero_load_is_valid(self):
        audit = self.audit_user("EJECUCIONES", {"S1_CARGA_KG": 0,
                                                "VOLUMEN_TOTAL_EJERCICIO_KG": 840})
        self.assertEqual(audit.errors, [])

    def test_invalid_execution_rows_fail(self):
        cases = [({"ID_EJERCICIO": "E999"}, "desconocido"),
                 ({"NOMBRE_EJERCICIO": "Otro"}, "NOMBRE_EJERCICIO"),
                 ({"GRUPO_PRINCIPAL": "OTRO"}, "GRUPO_PRINCIPAL"),
                 ({"ID_SESION": "S99999"}, "sesión inexistente"),
                 ({"ID_USUARIO": "U999"}, "usuario inválido"),
                 ({"ORDEN": 0}, "orden inválido"),
                 ({"S1_REPS": None}, "incompletas"),
                 ({"S1_CARGA_KG": None}, "incompletas"),
                 ({"S1_CARGA_KG": float("nan")}, "no finitas"),
                 ({"S1_REPS": -1}, "negativas"),
                 ({"SUSTITUCION": "TAL_VEZ"}, "sustitución no identificable")]
        for changes, message in cases:
            with self.subTest(changes=changes):
                audit = self.audit_user("EJECUCIONES", changes)
                self.assertTrue(any(message in error for error in audit.errors), audit.errors)

    def test_cancelled_and_future_sessions_fail(self):
        audit = self.audit_user("SESIONES", {"ESTADO": "CANCELADA"})
        self.assertTrue(any("CANCELADA contiene series" in error for error in audit.errors))
        audit = self.audit_user("SESIONES", {"FECHA": date(2026, 12, 22)})
        self.assertTrue(any("posterior a fecha máxima" in error for error in audit.errors))

    def test_pattern_catalog(self):
        audit = self.audit_user("PATRONES_ESPERADOS", {"RESULTADO_ESPERADO": "INVENTADO"})
        self.assertTrue(any("estado conceptual inválido" in error for error in audit.errors))

    def test_missing_and_corrupt_files_fail(self):
        with TemporaryDirectory() as temporary:
            with patch.object(validator, "DATA", Path(temporary)):
                audit = validator.Audit()
                with patch.object(audit, "report"):
                    self.assertEqual(audit.run(), 1)
                self.assertTrue(any("faltantes" in error for error in audit.errors))
            corrupt = Path(temporary) / "corrupt.xlsx"
            corrupt.write_bytes(b"invalid zip")
            audit = validator.Audit()
            self.assertEqual(audit.workbook(corrupt, set()), ({}, None))
            self.assertTrue(audit.errors)


if __name__ == "__main__":
    unittest.main()
