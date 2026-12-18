"""Generate an append-only synthetic delta for the historical workbook package."""
import argparse
from datetime import date, timedelta
from hashlib import sha256
import json
from pathlib import Path

OUT = Path(__file__).resolve().parent
BASE = OUT.parents[2] / "fittrack-ml/datasets/historial_demo"
COUNTS = {"perfiles": 10, "sesiones": 483, "ejecuciones": 2122, "mediciones": 53,
          "rutinas": 34, "ejercicios_planificados": 146, "patrones": 12}


def generate(anchor):
    delta = {k: [] for k in COUNTS}
    definitions = [
        ("CARGA_Y_RECORD", "E044", [49,42,35,28,21,14,7,0],
         [45,50,55,60,65,70,85,80], [10]*8, [2]*8, None,
         ["carga aumenta de 45 a 80 kg", "récord previo 85 kg", "baja temporal en la última sesión"]),
        ("REPETICIONES", "E044", [21,14,7,0], [35]*4, [8,9,10,12], [2]*4, None,
         ["suben repeticiones con carga constante"]),
        ("DOSIS", "E016", [21,14,7,0], [40]*4, [10]*4, [2,2,3,3], None,
         ["volumen aumenta por series", "los extremos no son estrictamente comparables"]),
        ("MESETA", "E044", [49,42,35,28,21,14,7,0], [55]*8, [10]*8, [2]*8, None,
         ["ocho fechas y 49 días", "estabilidad de carga y posible estancamiento"]),
        ("CONSTANCIA", "E044", [34,32,30,27,20,13,12,11,6,0], [32]*10, [9]*10, [2]*10, None,
         ["cronología irregular y tres días consecutivos", "una cancelación ajena a la tendencia"]),
        ("TIEMPO", "E099", [21,14,7,0], [None]*4, [None]*4, [2]*4, [20,24,28,32],
         ["aumenta la duración", "sin volumen de carga externa"]),
        ("CERO", "E044", [21,14,7,0], [0,10,15,20], [8]*4, [2]*4, None,
         ["diferencia absoluta válida", "porcentaje inicial indefinido"]),
        ("INSUFICIENTE", "E044", [0], [25], [10], [2], None,
         ["una sesión disponible", "sin evolución calculable"]),
        ("VACIO", None, [], [], [], [], None, ["sin historial"]),
    ]
    for n, (case, exercise, offsets, kg, reps, sets, seconds, patterns) in enumerate(definitions, 1):
        profile = f"S05-{n:02}"
        routine = f"{profile}-R1"
        delta["perfiles"].append({"id": profile, "disponibilidad": 4 if case == "CONSTANCIA" else 2,
                                  "nivel": "PRINCIPIANTE", "sintetico": True})
        for rule in patterns:
            delta["patrones"].append({"perfil": profile, "escenario": case, "esperado": rule, "sintetico": True})
        if exercise is None:
            continue
        delta["rutinas"].append({"id": routine, "perfil": profile, "sintetico": True})
        delta["ejercicios_planificados"].append({"rutina": routine, "ejercicio": exercise, "series": 2, "sintetico": True})
        for i, offset in enumerate(offsets):
            session = f"{profile}-{i+1:02}"
            day = (anchor-timedelta(days=offset)).isoformat()
            state = "CANCELADA" if case == "CONSTANCIA" and i == 4 else "COMPLETADA"
            delta["sesiones"].append({"id": session, "perfil": profile, "rutina": routine,
                                     "fecha": day, "estado": state, "sintetico": True})
            if state == "COMPLETADA":
                repetitions, load = reps[i], kg[i]
                volume = sets[i]*repetitions*load if repetitions is not None and load is not None and load>0 else None
                delta["ejecuciones"].append({"sesion": session, "ejercicio": exercise, "series": sets[i],
                    "repeticiones_por_serie": repetitions, "carga_kg": load,
                    "segundos_por_serie": seconds[i] if seconds is not None else None,
                    "volumen_kg_rep": volume, "sintetico": True})
    validate(delta, anchor)
    return delta


def validate(delta, anchor):
    for rows in delta.values():
        assert all(r["sintetico"] is True for r in rows)
    for key in ["perfiles","rutinas","sesiones"]:
        assert len({r["id"] for r in delta[key]}) == len(delta[key])
    profiles = {r["id"] for r in delta["perfiles"]}
    routines = {r["id"]: r["perfil"] for r in delta["rutinas"]}
    schedule = {(r["rutina"], r["ejercicio"]) for r in delta["ejercicios_planificados"]}
    sessions = {r["id"]: r for r in delta["sesiones"]}
    assert set(routines.values()) <= profiles
    assert all(routines[r["rutina"]] == r["perfil"] and date.fromisoformat(r["fecha"]) <= anchor for r in sessions.values())
    assert all((sessions[x["sesion"]]["rutina"], x["ejercicio"]) in schedule
               and sessions[x["sesion"]]["estado"] == "COMPLETADA" for x in delta["ejecuciones"])
    assert {x["sesion"] for x in delta["ejecuciones"]} == {r["id"] for r in sessions.values() if r["estado"] == "COMPLETADA"}
    assert len(delta["ejecuciones"]) == len({r["sesion"] for r in delta["ejecuciones"]})
    assert not any(r["perfil"] == "S05-09" for r in sessions.values())
    for profile in profiles:
        dates = [r["fecha"] for r in sessions.values() if r["perfil"] == profile]
        assert dates == sorted(set(dates))
    carga = [x["carga_kg"] for x in delta["ejecuciones"] if x["sesion"].startswith("S05-01")]
    assert carga[0] < carga[-1] < max(carga)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--fecha", type=date.fromisoformat, default=date.today())
    parser.add_argument("--salida", type=Path, default=OUT / "HISTORIAL-SINTETICO-V2.json")
    args = parser.parse_args()
    if args.fecha > date.today():
        parser.error("La fecha no puede estar en el futuro.")
    delta = generate(args.fecha)
    bases = sorted(BASE.glob("*.xlsx"))
    assert len(bases) == 11
    output = {"version": "historial-sintetico-v2", "fecha_corte": args.fecha.isoformat(),
              "metodo": "determinista sin aleatoriedad", "base": {
                  "ruta": "fittrack-ml/datasets/historial_demo",
                  "sha256": {p.name: sha256(p.read_bytes()).hexdigest() for p in bases},
                  "conteos": COUNTS}, "delta": delta,
              "conteos_delta": {k: len(v) for k, v in delta.items()},
              "conteos_totales": {k: COUNTS[k] + len(v) for k, v in delta.items()}}
    if args.salida.exists():
        parser.error("La salida ya existe. Escoja otra ruta para reproducirla.")
    args.salida.write_text(json.dumps(output, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"fecha": output["fecha_corte"], "delta": output["conteos_delta"],
                      "totales": output["conteos_totales"], "sha256": sha256(args.salida.read_bytes()).hexdigest()}, indent=2))


if __name__ == "__main__":
    main()
