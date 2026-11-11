"""Valida el SQL de producción contra etiquetas sintéticas, sin escribir en PostgreSQL."""
import os
from pathlib import Path
import re

import openpyxl
import psycopg
from sklearn.metrics import classification_report, confusion_matrix

ROOT = Path(__file__).resolve().parent
QUERY = ROOT.parent / "fittrack-backend/src/main/resources/tendencias.sql"
SQL = QUERY.read_text(encoding="utf-8").replace("id_usuario=?", "id_usuario=%s") + """
select e.codigo_dataset,g.codigo,r.metrica,r.estado,r.n,r.inicio,r.fin,r.inicial,r.final
from resultados r left join ejercicios e on e.id_ejercicio=r.ejercicio
left join grupos_musculares g on g.id_grupo_muscular=r.grupo
"""


def main():
    url = os.getenv("FITTRACK_DB_URL", "postgresql://localhost:5432/fittrack").removeprefix("jdbc:")
    path = ROOT / "datasets/historial_demo/00_RESUMEN_DATASET.xlsx"
    workbook = openpyxl.load_workbook(path, read_only=True, data_only=True)
    expected, observed, adherence = [], [], []
    with psycopg.connect(url, user=os.getenv("FITTRACK_DB_USER", "fittrack_app"),
                         password=os.environ["FITTRACK_DB_PASSWORD"], options="-c default_transaction_read_only=on") as db:
        for user, scope, metric, label, *_ in list(workbook["PATRONES_ESPERADOS"].values)[1:]:
            if not user:
                continue
            row = db.execute("select id_usuario from perfiles where nombre_usuario=%s", ("demo_" + user.lower(),)).fetchone()
            if not row:
                print(user, scope, label, "sin usuario demo")
                continue
            trends = {(exercise, group, measure): values for exercise, group, measure, *values in db.execute(SQL, row)}
            actual = None
            if re.match(r"^E\d{3} ", scope) and metric == "CARGA":
                code = scope[:4]
                actual = trends.get((code, None, "CARGA"))
                print(user, "señales", {m: trends.get((code, None, m)) for m in ("CARGA", "REPETICIONES", "VOLUMEN", "RENDIMIENTO")})
            elif scope == "GENERAL" and metric in ("VOLUMEN", "FRECUENCIA"):
                actual = trends.get((None, None, metric))
            elif scope in ("GENERAL", "ESPALDA") and metric in ("CARGA/VOLUMEN", "VOLUMEN/CARGA"):
                actual = trends.get((None, None if scope == "GENERAL" else scope, "RENDIMIENTO"))
            elif scope == "VARIOS_EJERCICIOS":
                print(user, "ejercicios insuficientes", [(e, v[1]) for (e, _, m), v in trends.items()
                                                        if e and m == "RENDIMIENTO" and v[0] == "DATOS_INSUFICIENTES"])
            elif scope == "TREN_INFERIOR":
                print(user, "grupos inferiores", {g: v[0] for (_, g, m), v in trends.items()
                                                 if g in {"GLUTEOS", "CUADRICEPS", "ISQUIOTIBIALES", "PANTORRILLAS"} and m == "RENDIMIENTO"})
            if actual is None:
                print(user, scope, metric, label, "sin correspondencia directa")
                continue
            value, points, start, end, initial, final = actual
            print(user, scope, metric, label, value, points, start, end, initial, final,
                  "coincide" if value == label else "no coincide")
            if metric == "FRECUENCIA":
                adherence.append(value == label)
            else:
                expected.append(label)
                observed.append(value)
    if expected:
        labels = sorted(set(expected + observed))
        print("Clases:", labels)
        print(confusion_matrix(expected, observed, labels=labels))
        print(classification_report(expected, observed, labels=labels, zero_division=0))
    if adherence:
        print(f"Adherencia: {sum(adherence)}/{len(adherence)}")


if __name__ == "__main__":
    main()
