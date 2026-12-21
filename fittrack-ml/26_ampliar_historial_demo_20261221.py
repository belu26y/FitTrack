"""Amplía los diez Excel existentes hasta el corte local de la jornada."""
from collections import Counter, defaultdict
from datetime import date, timedelta
from pathlib import Path
from tempfile import TemporaryDirectory
import runpy
import shutil

from openpyxl import load_workbook

importer = runpy.run_path(str(Path(__file__).with_name("22_importar_historial_demo_postgres.py")))
validator = importer["validator"]
CUTOFF = date(2026, 12, 21)


def write_rows(sheet, entries):
    columns = [cell.value for cell in sheet[1]]
    for index, row in enumerate(entries, 2):
        for col, name in enumerate(columns, 1):
            sheet.cell(index, col).value = row.get(name)


def extend_user(user, path, stage):
    uid, tables = user["id"], user["tables"]
    sessions = tables["SESIONES"]
    if any(row["NOTA"] == importer["BACKFILL"] for row in sessions):
        return len(sessions), 0, 0, 0, user["profile"]["Semanas historial"]
    first = user["first"]
    present = {validator.as_date(row["FECHA"]) for row in sessions}
    dates = sorted(present)
    frequency = user["profile"]["Frecuencia objetivo"]
    counts = Counter(day.weekday() for day in dates)
    weekdays = {day for day, _ in counts.most_common(frequency)}
    week = lambda day: day - timedelta(days=day.weekday())
    weeks_with_sessions = Counter(week(day) for day in dates)
    routines = sorted((row for row in tables["RUTINAS"] if row["ESTADO"] == "ACTIVA"), key=lambda row: row["ORDEN_EN_CICLO"])
    by_session = {row["ID_SESION"]: row for row in sessions}
    templates = {}
    for row in tables["EJECUCIONES"]:
        templates.setdefault((by_session[row["ID_SESION"]]["RUTINA"], row["ID_EJERCICIO"]), row)
    spec = defaultdict(list)
    for row in tables["RUTINA_EJERCICIOS"]:
        spec[row["ID_RUTINA"]].append(row)

    additions, performed = [], []
    total_sets = 0
    cycle = int(uid[1:]) - 1
    earliest = week(first) - timedelta(weeks=4)
    for offset in range((CUTOFF-earliest).days+1):
        day = earliest+timedelta(days=offset)
        if day in present or day.weekday() not in weekdays or weeks_with_sessions[week(day)] >= frequency:
            continue
        # Preserve existing inactivity and allow intermittent weeks in the lead-in.
        if uid == "U005" and day > dates[-1]:
            continue
        if uid in {"U004", "U005"} and (offset//7)%3 == 1:
            continue
        if day >= first and day < dates[-1] and (weeks_with_sessions[week(day)] < 2 or day.month % 2):
            continue
        routine = routines[cycle % len(routines)]
        cycle += 1
        name = routine["NOMBRE_RUTINA"]
        duration = sorted(row["DURACION_MIN"] for row in sessions if row["RUTINA"] == name and row["ESTADO"] == "COMPLETADA")
        sid = f"B261221-{uid}-{day:%m%d}"
        additions.append(dict(ID_SESION=sid,ID_USUARIO=uid,FECHA=day,RUTINA=name,ESTADO="COMPLETADA",
                              DURACION_MIN=duration[len(duration)//2]+offset%7-3,NOTA=importer["BACKFILL"]))
        weeks_with_sessions[week(day)] += 1
        for plan in spec[routine["ID_RUTINA"]]:
            template = templates[name,plan["ID_EJERCICIO"]]
            row = {key: plan[key] for key in ("ID_EJERCICIO","NOMBRE_EJERCICIO","GRUPO_PRINCIPAL","ORDEN")}
            row.update(ID_SESION_EJERCICIO=f"{sid}-{plan['ORDEN']}",ID_SESION=sid,ID_USUARIO=uid,
                       FECHA=day,SUSTITUCION="NO",DROPSET="NO")
            slots = validator.series(template)
            volume = 0
            for order in range(1,plan["SERIES_PLAN"]+1):
                _, charge, reps = slots[min(order,len(slots))-1]
                if charge and day < first and uid in {"U001", "U007", "U009", "U010"}:
                    charge = max(0, charge - min(charge, 1.25 * (1 + (offset+order)%2)))
                reps = max(plan["REPS_MIN"],min(plan["REPS_MAX"],reps + (offset+order)%3 - 1))
                row[f"S{order}_CARGA_KG"],row[f"S{order}_REPS"] = charge,reps
                volume += charge*reps
                total_sets += 1
            row["VOLUMEN_TOTAL_EJERCICIO_KG"] = volume
            performed.append(row)

    date_of = lambda row: validator.as_date(row["FECHA"])
    all_sessions = sorted(sessions+additions,key=date_of)
    weeks = ((CUTOFF-date_of(all_sessions[0])).days+7)//7
    workbook = load_workbook(path)
    for row in workbook["PERFIL"].iter_rows():
        if row[0].value == "Semanas historial":
            row[1].value = weeks
    write_rows(workbook["SESIONES"],all_sessions)
    write_rows(workbook["EJECUCIONES"],sorted(tables["EJECUCIONES"]+performed,key=date_of))
    workbook.save(stage/path.name)
    return len(sessions),len(additions),len(performed),total_sets,weeks


def main():
    if CUTOFF > importer["datetime"].now(importer["ZONE"]).date():
        raise ValueError("El corte no puede ser futuro")
    data = importer["load_dataset"]()
    original = validator.DATA
    with TemporaryDirectory() as directory:
        stage = Path(directory)
        totals = Counter()
        weeks = {}
        for user in data["users"]:
            uid = user["id"]
            path = next(original.glob(uid+"_*.xlsx"))
            before, sessions, exercises, sets, weeks[uid] = extend_user(user,path,stage)
            if not (stage/path.name).exists():
                shutil.copyfile(path,stage/path.name)
            totals.update({"Sesiones":sessions,"Ejercicios ejecutados":exercises,"Series representadas":sets})
            print(uid,before,sessions,before+sessions)
        if not totals["Sesiones"]:
            return
        summary = original/"00_RESUMEN_DATASET.xlsx"
        workbook = load_workbook(summary)
        for row in workbook["RESUMEN"].iter_rows():
            key = row[0].value
            if key == "Fecha máxima":
                row[1].value = CUTOFF
            if key in totals:
                row[1].value += totals[key]
            if key in weeks:
                row[2].value = round(weeks[key]/4.345,1)
        workbook.save(stage/summary.name)
        validator.DATA = stage
        audit = validator.Audit()
        audit.report = lambda *args: None
        if audit.run():
            raise ValueError(audit.errors[:20])
        for path in stage.glob("*.xlsx"):
            shutil.copyfile(path,original/path.name)


if __name__ == "__main__":
    main()
