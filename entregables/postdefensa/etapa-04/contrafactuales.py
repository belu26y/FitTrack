import json
from pathlib import Path
import sys

OUT = Path(__file__).resolve().parent
sys.path.insert(0, str(OUT.parents[2] / "fittrack-ml"))
from test_jornada import CANDIDATOS, JornadaTests

qa = JornadaTests()
pool = [item for item in CANDIDATOS if item["dificultad"] == "PRINCIPIANTE" and "PECHO" in item["principales"]]


def run(name, candidates, level="INTERMEDIO"):
    output = qa.jornada(["HIPERTROFIA"], ["PECHO"], 45, candidates, level)
    return {"caso": name, "objetivo": "HIPERTROFIA", "nivel": level,
            "grupos": ["PECHO"], "candidatos": candidates, "ranking": output["trazaRanking"],
            "seleccion": output["ejercicios"], "duracion": output["minutosEstimados"]}


anchor = next(item for item in pool if item["codigo"] == "E049")
beginner = run("principiante", [anchor], "PRINCIPIANTE")
intermediate = run("intermedio", [anchor])
assert beginner["ranking"][0]["votosModelo"] != intermediate["ranking"][0]["votosModelo"]
first, second = dict(anchor, id=501), dict(anchor, id=502)
base = run("candidatos_equivalentes", [first, second])
preferred = run("preferencia_declarada", [first, dict(second, preferencia=1)])
assert base["seleccion"][0]["idEjercicio"] == 501 and preferred["seleccion"][0]["idEjercicio"] == 502
assert base["ranking"][0]["votosModelo"] == preferred["ranking"][0]["votosModelo"]
restricted = run("candidato_filtrado_en_origen", [second])
assert all(item["idEjercicio"] != 501 for item in restricted["seleccion"])
repeat = run("mismas_condiciones", [first, second])
assert repeat["seleccion"] == base["seleccion"] and repeat["ranking"] == base["ranking"]
rows = [beginner, intermediate, base, preferred, restricted, repeat]
(OUT / "CONTRAFACTUALES-FASTAPI.json").write_text(json.dumps(rows, indent=2, ensure_ascii=False), encoding="utf-8")
for row in rows:
    print(row["caso"], [(x["idEjercicio"], x["series"], x["repsMin"], x["repsMax"], x["descanso"]) for x in row["seleccion"]])

