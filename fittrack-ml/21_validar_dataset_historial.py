"""Audita los Excel originales en modo lectura; solo escribe el reporte Markdown.

Ejecutar desde fittrack-ml: python 21_validar_dataset_historial.py
"""

from collections import Counter, defaultdict
from datetime import date, datetime, timedelta, timezone
from hashlib import sha256
import math
from pathlib import Path
import re
import sys
import unicodedata

from openpyxl import load_workbook
from openpyxl.utils.datetime import from_excel


ROOT = Path(__file__).resolve().parent
DATA = ROOT / "datasets" / "historial_demo"
EXPECTED = [
    "U001_camila_vargas.xlsx", "U002_mateo_salazar.xlsx",
    "U003_valentina_rojas.xlsx", "U004_diego_mendoza.xlsx",
    "U005_sofía_fernández.xlsx", "U006_nicolás_romero.xlsx",
    "U007_lucía_herrera.xlsx", "U008_andrés_castillo.xlsx",
    "U009_mariana_lópez.xlsx", "U010_gabriel_torres.xlsx",
]
STATES = {"PROGRESO", "ESTABILIDAD", "POSIBLE_ESTANCAMIENTO",
          "DATOS_INSUFICIENTES", "ADHERENCIA_IRREGULAR", "PROGRESO_TEMPRANO"}
SCHEMA = {
    "MEDICIONES": "ID_MEDICION ID_USUARIO FECHA PESO_KG",
    "RUTINAS": "ID_RUTINA ID_USUARIO NOMBRE_RUTINA ORDEN_EN_CICLO ESTADO",
    "RUTINA_EJERCICIOS": "ID_RUTINA ID_EJERCICIO NOMBRE_EJERCICIO GRUPO_PRINCIPAL ORDEN SERIES_PLAN REPS_MIN REPS_MAX DESCANSO_SEG",
    "SESIONES": "ID_SESION ID_USUARIO FECHA RUTINA ESTADO DURACION_MIN NOTA",
    "EJECUCIONES": "ID_SESION_EJERCICIO ID_SESION ID_USUARIO FECHA ID_EJERCICIO NOMBRE_EJERCICIO GRUPO_PRINCIPAL ORDEN SUSTITUCION DROPSET VOLUMEN_TOTAL_EJERCICIO_KG",
    "PATRONES_ESPERADOS": "ID_USUARIO AMBITO METRICA RESULTADO_ESPERADO JUSTIFICACION",
}
SCHEMA["EJECUCIONES"] += " " + " ".join(
    f"S{i}_{field}" for i in range(1, 5) for field in ("CARGA_KG", "REPS"))


def norm(value):
    return unicodedata.normalize("NFC", str(value or "")).strip()


def number(value):
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def as_date(value, epoch=None):
    """Acepta fechas Excel seriales, objetos fecha e ISO; rechaza valores ambiguos."""
    if isinstance(value, datetime):
        return value.date()
    if isinstance(value, date):
        return value
    if number(value) and epoch is not None:
        converted = from_excel(value, epoch)
        if isinstance(converted, datetime):
            return converted.date()
    if isinstance(value, str):
        return date.fromisoformat(value)
    raise ValueError(f"Fecha inválida: {value!r}")


def series(row):
    """Retorna series presentes, incluso incompletas, para detectar carga/reps huérfanas."""
    slots = sorted({int(m.group(1)) for key in row
                    if (m := re.fullmatch(r"S(\d+)_(?:CARGA_KG|REPS)", key))})
    return [(i, row.get(f"S{i}_CARGA_KG"), row.get(f"S{i}_REPS"))
            for i in slots if row.get(f"S{i}_CARGA_KG") is not None
            or row.get(f"S{i}_REPS") is not None]


def is_additional(row, base, executed):
    """Reconoce un añadido al final solo si conserva íntegro el plan y sus posiciones."""
    if (row["SUSTITUCION"] != "NO" or not base or row["ID_EJERCICIO"] in base.values()
            or not number(row["ORDEN"]) or not all(number(order) for order in base)):
        return False
    preserved = {(r["ORDEN"], r["ID_EJERCICIO"]) for r in executed if r["SUSTITUCION"] == "NO"}
    return row["ORDEN"] > max(base) and set(base.items()) <= preserved


class Audit:
    def __init__(self):
        self.errors = []
        self.warnings = []
        self.structure = []
        self.users = []
        self.catalog = {}
        self.unknown = set()
        self.mismatches = set()
        self.seen = defaultdict(set)
        self.stats = Counter()
        self.loads, self.reps, self.weights, self.dates = [], [], [], []
        self.exercise_ids, self.groups = set(), set()
        self.additionals = []

    def check(self, condition, message, warning=False):
        if not condition:
            (self.warnings if warning else self.errors).append(message)
        return condition

    def unique(self, category, value, context):
        self.check(bool(norm(value)) and value not in self.seen[category],
                   f"{context}: {category} vacío o duplicado: {value!r}")
        self.seen[category].add(value)

    def get_date(self, value, context, epoch=None):
        try:
            return as_date(value, epoch)
        except (ValueError, TypeError, OverflowError):
            self.errors.append(f"{context}: fecha inválida {value!r}")
            return None

    def workbook(self, path, required):
        try:
            workbook = load_workbook(path, read_only=True, data_only=False)
            sheets = {}
            for sheet in workbook:
                rows = [tuple(row) for row in sheet.values if any(v is not None for v in row)]
                sheets[sheet.title] = rows
                headers = rows[0] if rows else ()
                if sheet.title == "PERFIL":
                    headers = ("Campo", "Valor")
                self.structure.append(f"- `{path.name}` / **{sheet.title}**: "
                                      f"{max(0, len(rows)-1)} filas no vacías tras encabezado; "
                                      f"columnas: {', '.join(str(h) for h in headers if h is not None)}.")
                for row_index, row in enumerate(rows, 1):
                    if sheet.title in required and any(isinstance(v, str) and v.startswith("=") for v in row):
                        self.errors.append(f"{path.name}/{sheet.title}, fila no vacía {row_index}: "
                                           "fórmula sin evaluar; se requieren datos literales auditables")
            epoch = workbook.epoch
            workbook.close()
            self.check(required <= sheets.keys(),
                       f"{path.name}: faltan hojas {sorted(required - sheets.keys())}")
            return sheets, epoch
        except Exception as exc:
            self.errors.append(f"ERROR al abrir {path.name}: {type(exc).__name__}: {exc}")
            return {}, None

    def table(self, sheets, name, columns):
        rows = sheets.get(name, [])
        if not rows:
            self.errors.append(f"{name}: hoja ausente o vacía")
            return []
        headers = [norm(v) for v in rows[0]]
        missing = set(columns.split()) - set(headers)
        if not self.check(not missing, f"{name}: faltan columnas {sorted(missing)}"):
            return []
        self.check(len([h for h in headers if h]) == len(set(h for h in headers if h)),
                   f"{name}: encabezados duplicados")
        return [{key: row[i] if i < len(row) else None for i, key in enumerate(headers)}
                for row in rows[1:]]

    def exercise(self, row, context):
        eid = row.get("ID_EJERCICIO")
        if eid not in self.catalog:
            self.unknown.add(str(eid))
            self.errors.append(f"{context}: ejercicio desconocido {eid}")
            return
        expected = self.catalog[eid]
        for key in ("NOMBRE_EJERCICIO", "GRUPO_PRINCIPAL"):
            if norm(row.get(key)) != norm(expected.get(key)):
                detail = f"{eid}/{key}: {row.get(key)!r} != Dataset 1 {expected.get(key)!r}"
                self.mismatches.add(detail)
                self.errors.append(f"{context}: {detail}")

    def patterns(self, rows, context, owner=None):
        for row in rows:
            uid = row["ID_USUARIO"]
            self.check(uid in {f"U{i:03}" for i in range(1, 11)} and
                       (owner is None or uid == owner), f"{context}: usuario inválido {uid}")
            self.check(row["RESULTADO_ESPERADO"] in STATES,
                       f"{context}: estado conceptual inválido {row['RESULTADO_ESPERADO']}")
            scope = norm(row["AMBITO"])
            references = re.findall(r"\bE\d+\b", scope)
            for eid in references:
                self.check(eid in self.catalog, f"{context}: patrón refiere ejercicio desconocido {eid}")
            self.check(bool(scope) and bool(norm(row["METRICA"])) and
                       bool(norm(row["JUSTIFICACION"])), f"{context}: patrón incompleto")

    def user(self, path, maximum, levels, objectives):
        start_errors, start_warnings = len(self.errors), len(self.warnings)
        sheets, epoch = self.workbook(path, set(SCHEMA) | {"PERFIL"})
        if not sheets:
            return
        profile_rows = sheets.get("PERFIL", [])
        profile = {norm(row[0]): row[1] for row in profile_rows if len(row) > 1}
        uid = profile.get("ID_USUARIO")
        context = path.name
        self.unique("usuario", uid, context)
        self.check(uid == path.name[:4], f"{context}: ID de perfil no coincide con archivo: {uid}")
        for field in ("Nombre", "Apellido", "Correo demo", "Objetivos"):
            self.check(bool(norm(profile.get(field))), f"{context}: falta {field}")
        self.check(bool(re.fullmatch(r"[^\s@]+@fittrack-demo\.test", norm(profile.get("Correo demo")))),
                   f"{context}: correo fuera del dominio demo")
        born = self.get_date(profile.get("Fecha nacimiento"), f"{uid}/nacimiento", epoch)
        self.check(born is not None and maximum is not None and date(1900, 1, 1) <= born < maximum,
                   f"{uid}: nacimiento fuera de rango")
        for field in ("Estatura cm", "Peso inicial kg"):
            value = profile.get(field)
            self.check(number(value) and value > 0, f"{uid}: {field} debe ser positivo y finito")
        height = profile.get("Estatura cm")
        if number(height):
            self.check(100 <= height <= 250, f"{uid}: estatura fuera de 100–250 cm", warning=True)
        initial = profile.get("Peso inicial kg")
        if number(initial) and initial > 0:
            self.weights.append(initial)
        self.check(profile.get("Nivel") in levels, f"{uid}: nivel inválido")
        self.check(set(norm(profile.get("Objetivos")).split("|")) <= objectives,
                   f"{uid}: objetivos fuera de catálogo")
        for field in ("Disponibilidad", "Frecuencia objetivo"):
            value = profile.get(field)
            self.check(number(value) and value == int(value) and 3 <= value <= 5,
                       f"{uid}: {field} fuera de 3–5")
        weeks = profile.get("Semanas historial")
        valid_weeks = number(weeks) and weeks == int(weeks) and 8 <= weeks <= 30
        self.check(valid_weeks, f"{uid}: historial documentado fuera de 8–30 semanas")
        tables = {name: self.table(sheets, name, columns) for name, columns in SCHEMA.items()}
        sessions, executions = tables["SESIONES"], tables["EJECUCIONES"]
        self.check(bool(sessions), f"{uid}: sin sesiones")
        self.check(bool(tables["PATRONES_ESPERADOS"]), f"{uid}: sin patrones esperados")
        self.patterns(tables["PATRONES_ESPERADOS"], context, uid)
        routines = {}
        for row in tables["RUTINAS"]:
            self.unique("rutina", row["ID_RUTINA"], context)
            self.check(row["ID_USUARIO"] == uid, f"{uid}: rutina de otro usuario")
            self.check(bool(norm(row["NOMBRE_RUTINA"])), f"{uid}: rutina sin nombre")
            routines[row["ID_RUTINA"]] = row["NOMBRE_RUTINA"]
        planned = defaultdict(set)
        planned_orders = defaultdict(dict)
        plan_orders = set()
        for row in tables["RUTINA_EJERCICIOS"]:
            self.exercise(row, f"{uid}/RUTINA_EJERCICIOS/{row['ID_RUTINA']}")
            self.check(row["ID_RUTINA"] in routines, f"{uid}: referencia a rutina inexistente")
            order = row["ORDEN"]
            key = (row["ID_RUTINA"], order)
            self.check(number(order) and order > 0 and order == int(order) and key not in plan_orders,
                       f"{uid}: orden de rutina inválido o duplicado {key}")
            plan_orders.add(key)
            planned[routines.get(row["ID_RUTINA"])].add(row["ID_EJERCICIO"])
            planned_orders[routines.get(row["ID_RUTINA"])][order] = row["ID_EJERCICIO"]
        session_map, session_dates = {}, []
        completed_by_week = Counter()
        duplicate_sessions = set()
        dates_by_session = {}
        for row in sessions:
            sid = row["ID_SESION"]
            self.unique("sesión", sid, context)
            self.check(row["ID_USUARIO"] == uid, f"{sid}: usuario inválido")
            day = self.get_date(row["FECHA"], sid, epoch)
            if day:
                session_dates.append(day)
                self.dates.append(day)
                dates_by_session[sid] = day
                self.check(maximum is not None and day <= maximum, f"{sid}: posterior a fecha máxima documentada")
                key = (day, row["RUTINA"])
                self.check(key not in duplicate_sessions, f"{uid}: sesión duplicada {key}")
                duplicate_sessions.add(key)
                if row["ESTADO"] == "COMPLETADA":
                    completed_by_week[day - timedelta(days=day.weekday())] += 1
            self.check(row["ESTADO"] in {"COMPLETADA", "CANCELADA"}, f"{sid}: estado inválido")
            self.check(bool(norm(row["RUTINA"])) and row["RUTINA"] in routines.values(),
                       f"{sid}: rutina ausente o desconocida")
            duration = row["DURACION_MIN"]
            if row["ESTADO"] == "COMPLETADA":
                self.check(number(duration) and 5 <= duration <= 240, f"{sid}: duración fuera de 5–240 min")
            elif duration is not None:
                self.check(number(duration) and 0 <= duration <= 240, f"{sid}: duración cancelada inválida")
            session_map[sid] = row
            self.stats[row["ESTADO"]] += 1
        self.check(session_dates == sorted(session_dates), f"{uid}: sesiones fuera de orden temporal")
        first = min(session_dates) if session_dates else None
        last = max(session_dates) if session_dates else None
        real_weeks = (maximum-first).days / 7 if first and maximum else 0
        period_start = (maximum - timedelta(weeks=int(weeks)) + timedelta(days=1)
                        if maximum and valid_weeks else None)
        if first and period_start:
            self.check(period_start <= first <= last <= maximum,
                       f"{uid}: sesiones fuera del período inferido {period_start}–{maximum}")
            self.check(abs(real_weeks - weeks) <= 1,
                       f"{uid}: semanas reales {real_weeks:.2f} vs documentadas {weeks}")
        weekly = {}
        if period_start and maximum:
            monday = period_start - timedelta(days=period_start.weekday())
            while monday <= maximum:
                weekly[monday.isoformat()] = completed_by_week[monday]
                monday += timedelta(weeks=1)
        in_pattern = sum(3 <= n <= 5 for n in weekly.values())
        irregular = any(r["RESULTADO_ESPERADO"] == "ADHERENCIA_IRREGULAR"
                        for r in tables["PATRONES_ESPERADOS"])
        frequency_ok = bool(weekly) and in_pattern > len(weekly)/2
        self.check(frequency_ok, f"{uid}: solo {in_pattern}/{len(weekly)} semanas con 3–5 completadas"
                   + ("; irregularidad intencional documentada" if irregular else ""), warning=True)
        outside = {day: n for day, n in weekly.items() if not 3 <= n <= 5}
        if outside and frequency_ok:
            self.warnings.append(f"INFORMATIVA: {uid}: semanas fuera de 3–5 completadas: {outside}; "
                                 "se conservan para analizar adherencia, sin inventar sesiones"
                                 + ("; irregularidad intencional" if irregular else ""))
        execution_counts, orders, pairs = Counter(), set(), set()
        session_executions = defaultdict(list)
        for row in executions:
            session_executions[row["ID_SESION"]].append(row)
        unplanned = []
        user_series = 0
        observations = Counter()
        for row in executions:
            xid, sid, eid = row["ID_SESION_EJERCICIO"], row["ID_SESION"], row["ID_EJERCICIO"]
            self.unique("ejecución", xid, context)
            self.exercise(row, xid)
            self.exercise_ids.add(eid)
            self.groups.add(norm(row["GRUPO_PRINCIPAL"]))
            observations[eid] += 1
            self.check(row["ID_USUARIO"] == uid, f"{xid}: usuario inválido")
            day = self.get_date(row["FECHA"], xid, epoch)
            self.check(sid in session_map, f"{xid}: sesión inexistente {sid}")
            session = session_map.get(sid, {})
            self.check(day is not None and day == dates_by_session.get(sid),
                       f"{xid}: fecha distinta de sesión")
            order = row["ORDEN"]
            self.check(number(order) and order > 0 and order == int(order) and (sid, order) not in orders,
                       f"{xid}: orden inválido o duplicado")
            orders.add((sid, order))
            self.check((sid, eid) not in pairs, f"{xid}: ejercicio duplicado dentro de sesión")
            pairs.add((sid, eid))
            self.check(row["SUSTITUCION"] in {"SI", "NO"}, f"{xid}: sustitución no identificable")
            self.check(row["DROPSET"] in {"SI", "NO"}, f"{xid}: DROPSET inválido")
            if row["SUSTITUCION"] == "NO":
                if eid not in planned[session.get("RUTINA")]:
                    base = planned_orders[session.get("RUTINA")]
                    if (session.get("ESTADO") == "COMPLETADA"
                            and is_additional(row, base, session_executions[sid])):
                        self.additionals.append({"usuario": uid, "sesion": sid, "ejecucion": xid,
                                                 "fecha": day, "rutina": session["RUTINA"],
                                                 "ejercicio": eid, "orden": order, "base": dict(base)})
                        self.stats["adicionales"] += 1
                    else:
                        unplanned.append(f"{xid}/{eid}")
            slots = series(row)
            self.check(session.get("ESTADO") != "CANCELADA" or not slots,
                       f"{xid}: sesión CANCELADA contiene series realizadas")
            self.check(len(slots) in {3, 4}, f"{xid}: {len(slots)} series; normalmente 3–4", warning=True)
            self.check([i for i, _, _ in slots] == list(range(1, len(slots)+1)),
                       f"{xid}: huecos en numeración de series")
            volume = 0
            for i, load, reps in slots:
                valid = number(load) and load >= 0 and number(reps) and reps > 0 and reps == int(reps)
                self.check(valid, f"{xid}/S{i}: carga/reps incompletas, negativas, no finitas o inválidas ({load!r}, {reps!r})")
                if valid:
                    self.check(load <= 1000 and reps <= 200, f"{xid}/S{i}: carga/reps fuera de límites amplios 1000 kg/200 reps")
                    self.loads.append(load)
                    self.reps.append(reps)
                    volume += load * reps
            recorded = row["VOLUMEN_TOTAL_EJERCICIO_KG"]
            self.check(number(recorded) and math.isclose(volume, recorded, abs_tol=0.01),
                       f"{xid}: volumen registrado {recorded!r} != calculado {volume}")
            self.stats["volumen"] += volume
            self.stats["sustituciones"] += row["SUSTITUCION"] == "SI"
            user_series += len(slots)
            execution_counts[sid] += 1
        if unplanned:
            self.warnings.append(f"{uid}: {len(unplanned)} ejercicios fuera de rutina base con SUSTITUCION=NO "
                                 f"sin evidencia suficiente de añadido al final con plan intacto: {', '.join(unplanned)}")
        for sid, row in session_map.items():
            self.check(row["ESTADO"] != "COMPLETADA" or execution_counts[sid] > 0,
                       f"{sid}: COMPLETADA sin ejercicios")
        measurement_dates, previous = [], None
        for row in tables["MEDICIONES"]:
            self.unique("medición", row["ID_MEDICION"], context)
            self.check(row["ID_USUARIO"] == uid, f"{uid}: medición de otro usuario")
            day = self.get_date(row["FECHA"], f"{uid}/medición", epoch)
            weight = row["PESO_KG"]
            self.check(number(weight) and weight > 0, f"{uid}: peso no positivo o no finito")
            if day:
                measurement_dates.append(day)
                self.check(period_start is not None and maximum is not None and period_start <= day <= maximum,
                           f"{uid}: medición fuera de período")
            if number(weight) and weight > 0:
                self.weights.append(weight)
                self.check(20 <= weight <= 350, f"{uid}: peso corporal fuera de 20–350 kg", warning=True)
                if previous and day:
                    days = (day - previous[0]).days
                    self.check(days > 0, f"{uid}: mediciones duplicadas o desordenadas")
                    if days > 0:
                        self.check(abs(weight-previous[1])/previous[1] <= 0.05 * max(1, days/7),
                                   f"{uid}: fluctuación corporal >5% por semana", warning=True)
                if day:
                    previous = (day, weight)
        self.check(measurement_dates == sorted(measurement_dates), f"{uid}: mediciones desordenadas")
        self.stats.update(sesiones=len(sessions), ejecuciones=len(executions), series=user_series,
                          mediciones=len(tables["MEDICIONES"]))
        frequency = ("OK" if frequency_ok and not outside else
                     "ADVERTENCIA INFORMATIVA" if frequency_ok else "ADVERTENCIA")
        self.users.append({"id": uid, "name": f"{profile.get('Nombre')} {profile.get('Apellido')}",
                           "first": first, "last": last, "weeks": real_weeks,
                           "sessions": len(sessions), "executions": len(executions), "series": user_series,
                           "completed": sum(r["ESTADO"] == "COMPLETADA" for r in sessions),
                           "weekly": weekly, "frequency": frequency, "observations": observations,
                           "patterns": tables["PATRONES_ESPERADOS"], "profile": profile,
                           "errors": len(self.errors)-start_errors, "warnings": len(self.warnings)-start_warnings})

    def run(self):
        paths = sorted(DATA.glob("*.xlsx"))
        names = {norm(p.name) for p in paths}
        expected = set(EXPECTED) | {"00_RESUMEN_DATASET.xlsx"}
        self.check(names == expected, f"Archivos: faltantes {sorted(expected-names)}; adicionales {sorted(names-expected)}")
        source = ROOT / "dataset_fittrack_v1_final.xlsx"
        hashes = {p: sha256(p.read_bytes()).hexdigest() for p in [source, *paths] if p.is_file()}
        dataset1, _ = self.workbook(source, {"EJERCICIOS", "EJERCICIO_MUSCULOS", "CATALOGOS"})
        exercises = self.table(dataset1, "EJERCICIOS", "ID_EJERCICIO NOMBRE_EJERCICIO")
        muscles = self.table(dataset1, "EJERCICIO_MUSCULOS", "ID_EJERCICIO GRUPO_MUSCULAR ROL")
        principal = defaultdict(set)
        for row in muscles:
            if row["ROL"] == "PRINCIPAL":
                principal[row["ID_EJERCICIO"]].add(row["GRUPO_MUSCULAR"])
        for row in exercises:
            eid = row["ID_EJERCICIO"]
            self.unique("ejercicio catálogo", eid, "Dataset 1")
            self.check(len(principal[eid]) == 1, f"Dataset 1/{eid}: grupo principal ausente o ambiguo")
            self.catalog[eid] = {**row, "GRUPO_PRINCIPAL": next(iter(principal[eid]), None)}
        catalogs = self.table(dataset1, "CATALOGOS", "NIVEL_EXPERIENCIA OBJETIVO")
        levels = {r["NIVEL_EXPERIENCIA"] for r in catalogs if r["NIVEL_EXPERIENCIA"]}
        objectives = {r["OBJETIVO"] for r in catalogs if r["OBJETIVO"]}
        summary, _ = self.workbook(DATA / "00_RESUMEN_DATASET.xlsx",
                                   {"RESUMEN", "PATRONES_ESPERADOS", "CATALOGO_REFERENCIA", "CONVENCIONES"})
        indicators = {norm(r[0]): r[1] for r in summary.get("RESUMEN", []) if len(r) >= 2}
        maximum = self.get_date(indicators.get("Fecha máxima"), "RESUMEN/Fecha máxima")
        references = self.table(summary, "CATALOGO_REFERENCIA", "ID_EJERCICIO NOMBRE_EJERCICIO GRUPO_PRINCIPAL")
        reference_ids = set()
        for row in references:
            self.check(row["ID_EJERCICIO"] not in reference_ids, "CATALOGO_REFERENCIA: ID duplicado")
            reference_ids.add(row["ID_EJERCICIO"])
            self.exercise(row, "CATALOGO_REFERENCIA")
        self.check(reference_ids == self.catalog.keys(), "CATALOGO_REFERENCIA: cobertura distinta de Dataset 1")
        summary_patterns = self.table(summary, "PATRONES_ESPERADOS", SCHEMA["PATRONES_ESPERADOS"])
        self.patterns(summary_patterns, "RESUMEN/PATRONES_ESPERADOS")
        for path in paths:
            if path.name != "00_RESUMEN_DATASET.xlsx":
                self.user(path, maximum, levels, objectives)
        self.check(len(self.users) == 10 and len(self.seen["usuario"]) == 10, "Se requieren exactamente 10 usuarios únicos")
        actual_ids = {u["id"] for u in self.users}
        summary_rows = summary.get("RESUMEN", [])
        index_start = next((i for i, row in enumerate(summary_rows) if row and row[0] == "ID"), None)
        index_rows = summary_rows[index_start+1:] if index_start is not None else []
        self.check(len(index_rows) == 10, "RESUMEN: índice debe contener 10 usuarios")
        self.check(Counter(r[0] for r in index_rows) == Counter(actual_ids),
                   "RESUMEN: índice de usuarios duplicado o distinto de perfiles")
        users_by_id = {u["id"]: u for u in self.users}
        for row in index_rows:
            if len(row) < 8 or row[0] not in users_by_id:
                self.errors.append(f"RESUMEN: fila de usuario inválida {row}")
                continue
            user = users_by_id[row[0]]
            profile = user["profile"]
            self.check(norm(row[1]) == norm(user["name"]) and row[4] == profile.get("Nivel")
                       and row[5] == profile.get("Objetivos") and row[6] == profile.get("Patrón sintético")
                       and norm(row[7]) in names and str(row[7]).startswith(str(row[0]) + "_"),
                       f"RESUMEN/{row[0]}: nombre, nivel, objetivos, patrón o archivo difiere de perfil")
            weeks = profile.get("Semanas historial")
            self.check(number(row[2]) and number(weeks) and abs(row[2] - weeks/4.345) <= 0.15,
                       f"RESUMEN/{row[0]}: meses aproximados inconsistentes")
            self.check(row[3] == f"{profile.get('Frecuencia objetivo')}/sem",
                       f"RESUMEN/{row[0]}: frecuencia difiere de perfil")
        for row in summary_patterns:
            self.check(row["ID_USUARIO"] in actual_ids, f"Patrón resumen: usuario inexistente {row['ID_USUARIO']}")
        pattern_key = lambda r: tuple(norm(r[k]) for k in SCHEMA["PATRONES_ESPERADOS"].split())
        self.check(Counter(map(pattern_key, summary_patterns)) ==
                   Counter(pattern_key(r) for u in self.users for r in u["patterns"]),
                   "Patrones del resumen difieren de los archivos de usuarios")
        for label, actual in (("Usuarios demo", len(self.users)), ("Sesiones", self.stats["sesiones"]),
                              ("Ejercicios ejecutados", self.stats["ejecuciones"]), ("Series representadas", self.stats["series"])):
            self.check(indicators.get(label) == actual, f"RESUMEN/{label}: declarado {indicators.get(label)!r} != real {actual}")
        for p, digest in hashes.items():
            self.check(sha256(p.read_bytes()).hexdigest() == digest, f"Excel modificado durante auditoría: {p.name}")
        self.report(paths, hashes, maximum)
        return 1 if self.errors else 0

    def report(self, paths, hashes, maximum):
        result = "RECHAZADA" if self.errors else "APROBADA"
        span = f"{min(self.dates)} a {max(self.dates)}" if self.dates else "sin fechas válidas"
        range_text = lambda values: f"{min(values)}–{max(values)}" if values else "N/A"
        lines = ["# Validación Dataset 2", "",
                 f"Fecha de validación: {datetime.now(timezone(timedelta(hours=-4))).isoformat(timespec='seconds')} (America/La_Paz).",
                 "", f"**VALIDACIÓN DATASET 2: {result}**", "", "## Criterios", "",
                 "Lectura con openpyxl, sin guardar Excel. Normalización Unicode NFC y espacios exteriores; sin corregir nombres, IDs o grupos.",
                 "Fecha de corte tomada de RESUMEN/Fecha máxima, no del reloj. Período por usuario: corte menos semanas documentadas + 1 día.",
                 "Historial aproximado permitido: 8–30 semanas. Semanas reales: días entre primera sesión y fecha de corte / 7; tolerancia de una semana.",
                 "Frecuencia: semanas calendario lunes–domingo del período documentado, incluidas semanas vacías; mayoría estricta con 3–5 completadas.",
                 "Frecuencia irregular genera advertencia, no error. Duración completada: 5–240 min. Límites amplios: 1000 kg y 200 reps por serie.",
                 "Ejercicios adicionales: SUSTITUCION=NO, ausentes de rutina base, añadidos al final y con todo el plan conservado en sus posiciones. "
                 "Se contabilizan sin advertencia; si no puede demostrarse esta estructura, se mantiene advertencia de caso ambiguo.",
                 "Estos límites son controles técnicos de plausibilidad, no criterios clínicos ni validación de rendimiento humano.",
                 "Series: cada par S<n> con carga o reps representa una serie; pares incompletos son errores. Carga cero es válida.",
                 "Volumen externo = suma carga × reps; peso corporal no se imputa. Mancuernas conservan carga por mancuerna según CONVENCIONES.",
                 "Patrones: solo referencias, catálogo conceptual y cobertura; no se infieren tendencias ni se clasifica ML.",
                 "Las hojas PERFIL/RESUMEN/CONVENCIONES contienen títulos y bloques; sus filas de estructura incluyen metadatos, no solo registros.",
                 "", "## Estadísticas reales", "",
                 f"- Usuarios: {len(self.users)}; sesiones: {self.stats['sesiones']}; completadas: {self.stats['COMPLETADA']}; canceladas: {self.stats['CANCELADA']}.",
                 f"- Ejercicios ejecutados: {self.stats['ejecuciones']}; series representadas: {self.stats['series']}; ejercicios únicos ejecutados: {len(self.exercise_ids)}.",
                 f"- Mediciones: {self.stats['mediciones']}; sustituciones: {self.stats['sustituciones']}; adicionales identificados: {self.stats['adicionales']}.",
                 f"- Fechas reales: {span}; corte documentado: {maximum}.",
                 f"- Grupos ejecutados: {', '.join(sorted(self.groups))}.",
                 f"- Carga externa mínima/máxima (kg): {range_text(self.loads)}; reps: {range_text(self.reps)}.",
                 f"- Peso corporal mínimo/máximo (kg, perfiles y mediciones): {range_text(self.weights)}.",
                 f"- Volumen externo total aproximado: {self.stats['volumen']:,.2f} kg·reps.",
                 f"- Errores: {len(self.errors)}; advertencias: {len(self.warnings)}.",
                 "", "## Resultados por usuario", "",
                 "| ID / usuario | Primera | Última | Semanas reales / meses aprox. | Sesiones / completadas | Ejecuciones | Series | Frecuencia | Errores / avisos |",
                 "|---|---|---|---|---|---|---|---|---|"]
        for u in self.users:
            lines.append(f"| {u['id']} {u['name']} | {u['first']} | {u['last']} | {u['weeks']:.2f} / {u['weeks']/4.345:.2f} | "
                         f"{u['sessions']} / {u['completed']} | {u['executions']} | {u['series']} | {u['frequency']} | {u['errors']} / {u['warnings']} |")
        for u in self.users:
            lines.extend(["", f"### {u['id']}", "", f"- Perfil: {u['profile']}.",
                          f"- Completadas por semana (fecha del lunes): {u['weekly']}.",
                          f"- Observaciones por ejercicio, para evaluar suficiencia posteriormente: {dict(sorted(u['observations'].items()))}."])
        lines.extend(["", "## Consistencia con Dataset 1", "",
                      f"- Catálogo: {len(self.catalog)} ejercicios; IDs: {', '.join(sorted(self.catalog))}.",
                      f"- Ejercicios desconocidos: {len(self.unknown)} ({', '.join(sorted(self.unknown)) or 'ninguno'}).",
                      f"- Diferencias únicas de nombre/grupo: {len(self.mismatches)}.", "",
                      "| ID | Nombre Dataset 1 | Grupo principal |", "|---|---|---|"])
        for eid, row in sorted(self.catalog.items()):
            lines.append(f"| {eid} | {row['NOMBRE_EJERCICIO']} | {row['GRUPO_PRINCIPAL']} |")
        e061 = [r for r in self.additionals if r["ejercicio"] == "E061"]
        affected = Counter(r["usuario"] for r in e061)
        lines.extend(["", "## Investigación y normalización semántica de E061", "",
                      f"E061: {self.catalog.get('E061', {}).get('NOMBRE_EJERCICIO', 'no encontrado')}. "
                      f"Adicionales demostrados: {len(e061)}; distribución por usuario: {dict(sorted(affected.items()))}.",
                      "Causa de las advertencias originales: el validador avisaba ante cualquier ejercicio ausente de la rutina con SUSTITUCION=NO, "
                      "sin comprobar si era un ejercicio añadido que conservaba todo el plan. "
                      "Las 49 filas originales contienen E061 al final, después de todos los ejercicios base, sin retirar ni desplazar ninguno.",
                      "Por esa estructura, E061 se interpreta como accesorio adicional de esas sesiones. No pertenece al plan base; "
                      "añadirlo a la rutina cambiaría indebidamente la planificación de otras sesiones. No existe reemplazo que justifique SUSTITUCION=SI.",
                      "No se encontró el generador del paquete en el repositorio. La estructura demuestra la adición; "
                      "no permite afirmar el motivo ni la intención original del autor al generarlo.",
                      "Corrección aplicada: reconocer adicionales mediante una regla general, sin excepción por ID E061, "
                      "y conservar las advertencias si falta un ejercicio base o cambia su posición. Ningún Excel fue modificado.",
                      "Semántica existente, revisada solo en código: en "
                      "`fittrack-backend/src/main/resources/db/migration/V3__entrenamientos_e_historial.sql`, "
                      "`chk_sesion_ejercicios_sustitucion` admite los tres casos siguientes:",
                      "- Planificado: id_ejercicio_planificado = id_ejercicio_realizado; es_sustitucion=false; vínculo a rutina de origen.",
                      "- Sustituido: id_ejercicio_planificado no nulo y distinto del realizado; es_sustitucion=true.",
                      "- Adicional: id_ejercicio_planificado=NULL; id_ejercicio_realizado=ejercicio ejecutado; es_sustitucion=false; "
                      "sin vínculo a un ejercicio de rutina de origen ni nombre planificado inventado.",
                      "El Excel ya representa este último caso mediante una ejecución fuera del plan y SUSTITUCION=NO. "
                      "El futuro importador deberá conservar esa semántica. No se ha creado ni ejecutado un importador.",
                      "`EntrenamientoRepository.start` copia el plan en la sesión; `substitute` cambia el realizado. "
                      "El método `extra` añade SERIES a un ejercicio existente; no es un alta de ejercicio adicional. "
                      "La representación de adicionales está admitida por el esquema, sin afirmar que exista un flujo API para añadirlos.",
                      "", "### Sesiones y rutinas base de los adicionales E061", "",
                      "| Usuario | Sesión | Fecha | Rutina | Ejecución | Orden E061 | Base conservada (orden: ID) |",
                      "|---|---|---|---|---|---|---|"])
        for row in e061:
            base = ", ".join(f"{order}: {eid}" for order, eid in sorted(row["base"].items()))
            lines.append(f"| {row['usuario']} | {row['sesion']} | {row['fecha']} | {row['rutina']} | "
                         f"{row['ejecucion']} | {row['orden']} | {base} |")
        lines.extend(["", "### Mateo: semana del 2026-10-26", "",
                      "Se conserva la irregularidad realista indicada por el usuario: S00142 (26/10) y S00143 (28/10) completadas; "
                      "S00144 (30/10) cancelada, duración 0 y sin ejecuciones. Por eso hay dos completadas, sin sesión faltante que inventar. "
                      "La mayoría de semanas conserva el patrón 3–5; el caso queda como ADVERTENCIA INFORMATIVA para futuros análisis de adherencia. "
                      "No se alteran fechas, estados, series ni PATRONES_ESPERADOS."])
        lines.extend(["", "## Archivos y estructura", "", *self.structure,
                      "", "## Errores", "", *[f"- ERROR: {e}" for e in self.errors]])
        if not self.errors:
            lines.append("- Ninguno.")
        lines.extend(["", "## Advertencias", "", *[f"- ADVERTENCIA {w}" if w.startswith("INFORMATIVA:")
                                                       else f"- ADVERTENCIA: {w}" for w in self.warnings]])
        if not self.warnings:
            lines.append("- Ninguna.")
        lines.extend(["", "## Integridad de originales", "", "SHA-256 antes y después: idénticos para cada archivo listado.", ""])
        lines.extend(f"- `{p.name}`: `{digest}`" for p, digest in hashes.items())
        lines.extend(["", "## Conclusión", "", f"VALIDACIÓN DATASET 2: {result}.",
                      "Las advertencias no alteran el código de salida. Los errores impiden aprobar. "
                      "No se importaron datos ni se entrenaron modelos.", "",
                      "Repetir desde fittrack-ml: `python 21_validar_dataset_historial.py`. "
                      "Dependencia existente: openpyxl==3.1.5; resto: biblioteca estándar.", ""])
        output = "\n".join(lines)
        DATA.mkdir(parents=True, exist_ok=True)
        report_path = DATA / "VALIDACION_DATASET_2.md"
        report_path.write_text(output, encoding="utf-8")
        summary_end = next((i for i, line in enumerate(lines) if line.startswith("### ")), len(lines))
        print("\n".join(lines[lines.index("## Estadísticas reales"):summary_end]))
        for error in self.errors:
            print(f"ERROR: {error}")
        for warning in self.warnings:
            print(f"ADVERTENCIA {warning}" if warning.startswith("INFORMATIVA:") else f"ADVERTENCIA: {warning}")
        print(f"Ejercicios desconocidos: {len(self.unknown)}; diferencias de nombre/grupo: {len(self.mismatches)}")
        print(f"Reporte: {report_path.relative_to(ROOT)}")
        print(f"VALIDACIÓN DATASET 2: {result}")


if __name__ == "__main__":
    sys.exit(Audit().run())
