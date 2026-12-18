"""Export the authorized PostgreSQL view from loopback, or an explicit test fixture."""
import argparse
from collections import Counter, defaultdict
import csv
from datetime import datetime
import hashlib
import hmac
import json
import os
from pathlib import Path
import re
import subprocess
from urllib.parse import urlparse

FEATURES = ("OBJETIVO", "NIVEL_EXPERIENCIA", "GRUPO_MUSCULAR", "TIPO_EJERCICIO",
            "DIFICULTAD_EJERCICIO", "PATRON_MOVIMIENTO", "MODALIDAD", "LATERALIDAD", "DEMANDA_ESTABILIDAD")
LABELS = {"ALTA": "COMPATIBILIDAD_DIRECTA", "MEDIA": "COMPATIBILIDAD_CON_AJUSTES",
          "BAJA": "COMPATIBILIDAD_LIMITADA"}
MODEL = "dd4d4172365e744c7cf5871a6abc976e0946467cc7c76a8666ad9e7aa7e4926f"
DATASET = "06ec4ed8858f399387db2395f5106f852524cb07e6c6ae3f2f8575a15e7297fd"
COLS = ("id_sesion,id_usuario,id_solicitud,id_recomendado,modelo,dataset,predictores,"
        "ejecucion,estrellas,valor,revision,prioridad,fundamento,series_registradas")


def read_local(dsn):
    parsed = urlparse(dsn)
    if (parsed.scheme != "postgresql" or parsed.hostname not in {"127.0.0.1", "localhost", "::1"}
            or parsed.password or parsed.query or not parsed.path.strip("/") or parsed.port is None):
        raise ValueError("Use una URL PostgreSQL loopback con puerto y base explícitos, sin credenciales en la URL.")
    sql = ("BEGIN READ ONLY; SELECT coalesce(jsonb_agg(to_jsonb(e) ORDER BY e.id_sesion,e.id_recomendado),'[]') "
           "FROM (SELECT " + COLS + " FROM experiencias_ia_autorizadas) e; COMMIT;")
    result = subprocess.run(["psql", "-X", "-qAtw", "-v", "ON_ERROR_STOP=1", "-d", dsn],
                            input=sql, text=True, capture_output=True, encoding="utf-8", check=True)
    return json.loads(result.stdout)


def export(rows, destination, version, source, secret):
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_.-]{0,63}", version):
        raise ValueError("Identificador de versión inválido")
    if len(secret) < 32:
        raise ValueError("La clave seudónima debe tener al menos 32 caracteres.")
    destination.mkdir(parents=True, exist_ok=False)

    def pseudo(domain, value):
        return hmac.new(secret.encode(), f"{domain}:{value}".encode(), hashlib.sha256).hexdigest()

    events, reviewed, candidate, provenance, rejected = [], [], [], [], Counter()
    vectors = defaultdict(list)
    for row in rows:
        if source == "fixture" and not (row.get("autorizado") is True and row.get("revocado") is False):
            rejected["sin_autorizacion_vigente"] += 1
            continue
        event = {key: row.get(key) for key in (
            "modelo","dataset","ejecucion","estrellas","valor","revision","prioridad","fundamento","series_registradas")}
        event["persona"] = pseudo("persona", row["id_usuario"])
        event["recomendacion"] = pseudo("recomendacion", row["id_solicitud"])
        event["experiencia"] = pseudo("observacion", (row["id_sesion"], row["id_recomendado"]))
        values = row.get("predictores")
        complete = isinstance(values, dict) and set(values) == set(FEATURES) and all(
            isinstance(value, str) and re.fullmatch(r"[A-Z][A-Z0-9_]*", value.strip())
            for value in values.values())
        if complete:
            vec = tuple(values[k].strip() for k in FEATURES)
            event["estructura"] = hashlib.sha256("|".join(vec[2:]).encode()).hexdigest()
            event["predictores"] = dict(zip(FEATURES, vec))
        events.append(event)
        if event["revision"] in {"REVISADO", "ACEPTADO", "EXCLUIDO"}:
            reviewed.append(event)
        if event["revision"] != "ACEPTADO":
            rejected["sin_aceptacion_supervisada"] += 1
        elif not complete or event["modelo"] != MODEL or event["dataset"] != DATASET:
            rejected["sin_predictores_o_version_verificable"] += 1
        elif event["ejecucion"] != "REALIZADO" or LABELS.get(event["prioridad"]) != event["fundamento"]:
            rejected["ejecucion_o_rubrica_no_elegible"] += 1
        else:
            vectors[vec].append(event)
    for vec, examples in sorted(vectors.items()):
        labels = {item["prioridad"] for item in examples}
        if len(labels) != 1:
            rejected["conflicto_etiquetas"] += len(examples)
            continue
        label = next(iter(labels))
        rejected["duplicados_vector_etiqueta"] += len(examples)-1
        candidate.append([*vec, label])
        provenance.append({"fila": len(candidate), "estructura": examples[0]["estructura"],
                           "personas": sorted({x["persona"] for x in examples}),
                           "experiencias": sorted({x["experiencia"] for x in examples}),
                           "origen": "REVISION_INTERNA_RUBRICA_V1", "prioridad": label})
    def write(name, value):
        (destination / name).write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    write("EVENTOS-AUTORIZADOS.json", events)
    write("EXPERIENCIAS-REVISADAS.json", reviewed)
    write("PROCEDENCIA-CANDIDATO.json", provenance)
    with (destination / "CANDIDATO-DELTA.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow([*FEATURES, "PRIORIDAD_FINAL"])
        writer.writerows(candidate)
    files = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in sorted(destination.iterdir())}
    manifest = {"version": version, "generado": datetime.now().astimezone().isoformat(timespec="seconds"),
                "procedencia": source, "fixture_sintetico": source == "fixture", "eventos": len(events),
                "revisadas": len(reviewed), "filas": len(candidate),
                "estructuras": len({row["estructura"] for row in provenance}),
                "clases": dict(Counter(row[-1] for row in candidate)), "exclusiones": dict(rejected),
                "transformaciones": ["trim categórico", "seudónimo HMAC-SHA256", "agrupación por estructura",
                                     "conflictos excluidos", "deduplicación por vector y etiqueta"],
                "criterios": ["permiso vigente", "sesión completada", "ejercicio realizado sin sustitución",
                             "rúbrica interna revisada", "una entrada real de inferencia", "pareja modelo/dataset verificada"],
                "sha256": files}
    write("MANIFIESTO.json", manifest)
    return manifest


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    source = cli.add_mutually_exclusive_group(required=True)
    source.add_argument("--postgres")
    source.add_argument("--fixture", type=Path)
    cli.add_argument("--salida", type=Path, required=True)
    cli.add_argument("--version", required=True)
    args = cli.parse_args()
    workspace = Path(__file__).resolve().parents[3]
    if args.postgres and args.salida.resolve().is_relative_to(workspace):
        cli.error("Los lotes con experiencias autorizadas deben quedar fuera del repositorio.")
    rows = json.loads(args.fixture.read_text(encoding="utf-8")) if args.fixture else read_local(args.postgres)
    manifest = export(rows, args.salida, args.version, "fixture" if args.fixture else "PostgreSQL autorizado",
                      os.environ.get("FITTRACK_EXPORT_HMAC", ""))
    print(json.dumps(manifest, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
