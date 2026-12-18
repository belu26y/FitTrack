import csv
from hashlib import sha256
import importlib.util
import json
from pathlib import Path
import sys
from unittest.mock import patch

import numpy as np
import pandas as pd

OUT = Path(__file__).resolve().parent
ROOT = OUT.parents[2]
STAGE2 = OUT.parent / "experimentos-ml"
sys.path.insert(0, str(ROOT / "fittrack-ml"))
from jornada import Jornada, construir
from test_jornada import CANDIDATOS


class PrioridadNeutra:
    # Score 0 and class weight 1, the fallback used by ordenar for no votes.
    # A vector of zeros is a test sentinel, not a probability distribution.
    classes_ = ["MEDIA", "BAJA", "ALTA"]

    def predict_proba(self, frame):
        return np.zeros((len(frame), 3))


def demo():
    catalog = pd.read_excel(ROOT / "fittrack-ml/dataset_fittrack_v1_final.xlsx", sheet_name="EJERCICIO_EQUIPAMIENTO")
    equipment = catalog.groupby("ID_EJERCICIO").EQUIPAMIENTO.agg(set).to_dict()
    levels = ["PRINCIPIANTE", "INTERMEDIO", "AVANZADO"]
    cohorts = [
        ("A", "PRINCIPIANTE", "HIPERTROFIA", {"MAQUINA"}, None, False),
        ("B", "INTERMEDIO", "HIPERTROFIA", None, None, False),
        ("C", "AVANZADO", "HIPERTROFIA", None, None, False),
        ("D1", "PRINCIPIANTE", "HIPERTROFIA", None, None, False),
        ("D2", "INTERMEDIO", "HIPERTROFIA", None, None, False),
        ("E1", "INTERMEDIO", "HIPERTROFIA", {"MAQUINA"}, None, False),
        ("E2", "INTERMEDIO", "HIPERTROFIA", {"BARRA", "BANCO"}, None, False),
        ("F1", "INTERMEDIO", "HIPERTROFIA", None, 44, False),
        ("F2", "INTERMEDIO", "HIPERTROFIA", set(), None, True),
        ("I", "INTERMEDIO", "MANTENER_ACTIVIDAD", None, None, False),
    ]
    rows, evidence = [], {}
    for case, level, goal, available, blocked, empty in cohorts:
        pool = [c for c in CANDIDATOS if "PECHO" in c["principales"] + c["secundarios"]]
        sent = [c for c in pool if c["id"] != blocked and not empty
                and (available is None or equipment.get(c["codigo"], {"FICHA_AUSENTE"}) <= (available | {"PESO_CORPORAL"}))]
        request = Jornada(objetivos=[goal], grupos=["PECHO"], minutos=45, nivel=level, candidatos=sent)
        original = construir(request)
        with patch("jornada.modelo", PrioridadNeutra()):
            neutral = construir(request)
        eligible = {c["id"] for c in sent if levels.index(c["dificultad"]) <= levels.index(level)}
        ids = lambda result: [e["idEjercicio"] for e in result["ejercicios"]]
        a, b = ids(original), ids(neutral)
        assert set(a) <= eligible and set(b) <= eligible
        assert original["minutosEstimados"] == neutral["minutosEstimados"]
        assert original["gruposSinCobertura"] == neutral["gruposSinCobertura"]
        if empty:
            assert not a
        evidence[case] = {"datos_sinteticos": True, "solicitud": request.model_dump(),
                          "equipo_simulado": sorted(available) if available is not None else None,
                          "bloqueo_simulado": blocked, "universo": pool, "elegibles": sorted(eligible),
                          "hibrido": original, "referencia_neutra": neutral}
        rows.append({"caso": case, "nivel": level, "objetivo": goal, "iniciales": len(pool),
                     "tras_filtro_backend_simulado": len(sent), "elegibles": len(eligible),
                     "hibrido": "|".join(map(str, a)), "referencia": "|".join(map(str, b)),
                     "cambio": "seleccion" if set(a) != set(b) else "orden" if a != b else "ninguno",
                     "minutos": original["minutosEstimados"],
                     "explicacion_comprobable": "prioridad registrada en traza" if original["modeloAplicado"] else "reglas sin votos RF",
                     "alcance": "FastAPI en proceso; historial no entra a este contrato"})
    anchor = [c for c in CANDIDATOS if c["codigo"] == "E049"]
    votes = {}
    for level in levels:
        isolated = construir(Jornada(objetivos=["HIPERTROFIA"], grupos=["PECHO"], minutos=45,
                                    nivel=level, candidatos=anchor))
        votes[level] = isolated["trazaRanking"][0]["votosModelo"]
    assert votes["PRINCIPIANTE"] != votes["INTERMEDIO"]
    evidence["D-voto-controlado"] = {"ejercicio": "E049", "objetivo": "HIPERTROFIA",
                                   "grupo": "PECHO", "votos_por_nivel": votes}
    write("CONTRAFACTUALES.json", evidence)
    for case, baseline, result, test in [
        ("B-historial", "Historial ajeno: días y motivos iguales", "Historial propio: cambia grupos y aparece TRABAJO_RECIENTE",
         "FinalPostgresTests#jornadaAutomaticaConModeloRealRespetaHistorialTiempoYAislamiento"),
        ("F-backend", "Restricción vigente", "Sin alternativas compatibles: HTTP 422, no se omite la restricción",
         "FinalPostgresTests#evaluacionCambiaRutinaRealYNoSeOmiteSiNoQuedanCandidatos"),
        ("G", "Tres registros de una fecha", "INSUFICIENTE; configuración o reps contradictorias se distinguen",
         "DosificacionJornadaTests#historialInsuficienteYContradictorioSeDistingue"),
        ("H", "Sin historial: 2 series y 12 reps máx.", "Con 9 registros comparables: 3 series y 10 reps máx.",
         "DosificacionJornadaTests#historialConsistenteModificaSeriesYRepeticiones"),
    ]:
        rows.append({"caso": case, "nivel": "INTERMEDIO" if case in {"G", "H"} else "",
                     "hibrido": result, "referencia": baseline, "cambio": "regla Spring",
                     "explicacion_comprobable": "motivos de aplicación y estado de historial",
                     "alcance": test})
    with (OUT / "02-MATRIZ-CASOS-INDIVIDUALES.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)
    print(pd.DataFrame(rows).iloc[:, :9].to_string(index=False))


def write(name, payload):
    (OUT / name).write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def audit():
    spec = importlib.util.spec_from_file_location("experimento_guardado", STAGE2 / "experimento.py")
    previous = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(previous)
    raw = pd.read_excel(previous.DATA, sheet_name="DATASET_ENTRENAMIENTO")
    master = pd.read_excel(previous.DATA, sheet_name="DATASET_ML_COMPLETO").dropna(subset=["ID_REGISTRO"]).reset_index(drop=True)
    columns = raw.columns.tolist()
    features = [x for x in columns if x != previous.TARGET]
    clean = pd.read_csv(STAGE2 / "DATASET-DEPURADO-EXPERIMENTAL.csv")
    normalized = raw.apply(lambda col: col.str.strip().str.upper().str.replace(r"\s+", "_", regex=True))
    assert raw.equals(master[columns]) and normalized.equals(clean[columns])
    assert master.ID_REGISTRO.equals(clean.ID_REGISTRO)
    dev, reserve = previous.split(clean, features, clean.GRUPO_ESTRUCTURAL, 5, 42)[0]
    previous.check_isolated(clean, dev, reserve, features)
    saved_split = pd.read_csv(STAGE2 / "DIVISION-RESERVA.csv")
    assert set(clean.loc[reserve, "ID_REGISTRO"]) == set(saved_split.query("particion == 'reserva'").ID_REGISTRO)
    selection = json.loads((STAGE2 / "SELECCION-CON-GRUPOS.json").read_text(encoding="utf-8"))
    picked = previous.grouped_subset(clean.loc[dev], selection["porcentaje"], 4200)
    actual = previous.describe(clean.loc[picked], features)
    assert actual == selection["entrenamiento"]
    assert set(clean.loc[picked, "GRUPO_ESTRUCTURAL"]) == set(selection["grupos"])
    final = json.loads((STAGE2 / "EVALUACION-FINAL.json").read_text(encoding="utf-8"))
    model_file = STAGE2 / final["nombre_modelo"]
    assert sha256(model_file.read_bytes()).hexdigest() == final["sha256"]
    recording = pd.read_csv(STAGE2 / "RESULTADOS-CURVA-APRENDIZAJE.csv")
    summary = recording.groupby("porcentaje").agg(f1=("f1_macro", "mean"), sd=("f1_macro", "std"),
                                                     minimo=("filas", "min"), maximo=("filas", "max"),
                                                     runs=("f1_macro", "size"))
    assert summary.runs.eq(10).all()
    summary.to_csv(OUT / "CURVA-RESUMEN-VERIFICADO.csv")
    info = {
        "filas": len(raw), "predictores": features, "etiqueta": previous.TARGET,
        "clases": raw[previous.TARGET].value_counts().to_dict(),
        "ejercicios": int(clean.ID_EJERCICIO.nunique()),
        "grupos_musculares": clean.GRUPO_MUSCULAR.value_counts().to_dict(),
        "objetivos": clean.OBJETIVO.value_counts().to_dict(),
        "niveles": clean.NIVEL_EXPERIENCIA.value_counts().to_dict(),
        "estructuras": int(clean.GRUPO_ESTRUCTURAL.nunique()),
        "vectores_unicos": len(clean[features].drop_duplicates()),
        "repeticiones_proyectadas": int(raw.duplicated().sum()),
        "contradicciones": int(clean.groupby(features)[previous.TARGET].nunique().gt(1).sum()),
        "normalizaciones": {col: int(raw[col].ne(normalized[col]).sum()) for col in columns},
        "revisiones": master.REQUIERE_REVISION.value_counts().to_dict(),
        "revisiones_con_cambio": int(master.PRIORIDAD_SUGERIDA.ne(master.PRIORIDAD_FINAL).sum()),
        "desarrollo": len(dev), "reserva": len(reserve), "subconjunto_reconstruido": actual,
        "sha256": {p.name: previous.sha(p) for p in (previous.DATA, previous.MODEL, model_file)},
        "reserva_historica_sin_nueva_inferencia": final["metricas"],
    }
    write("AUDITORIA-VERIFICADA.json", info)
    print(summary.to_string())


if __name__ == "__main__":
    demo()
    audit()
