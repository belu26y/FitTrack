"""Compose one session from catalog candidates without an equipment preference."""
import pandas as pd
from pydantic import BaseModel, Field
from generador_reutilizable import MODELO, NIVELES_VALIDOS, ejercicios, modelo

RULES = "jornada-v1"
DIRECT = {"HIPERTROFIA", "FUERZA", "RESISTENCIA_MUSCULAR"}
DOMAIN = {"PERDER_PESO", "MEJORAR_CONDICION", "MANTENER_ACTIVIDAD"}
ROWS = ejercicios.set_index("ID_EJERCICIO").to_dict("index")
FEATURE_GROUPS = set(modelo.named_steps["preprocesamiento"].transformers_[0][1].categories_[2])


class Candidato(BaseModel):
    id: int = Field(gt=0)
    codigo: str | None = None
    preferencia: int = Field(default=0, ge=0, le=2)  # Contextual tie-breaker, never a model feature.
    dificultad: str
    principales: list[str]
    secundarios: list[str]


class Jornada(BaseModel):
    objetivos: list[str] = Field(min_length=1, max_length=10)
    grupos: list[str] = Field(min_length=1, max_length=15)
    nivel: str
    minutos: int = Field(ge=20, le=180)
    candidatos: list[Candidato] = Field(max_length=500)


def construir(solicitud: Jornada):
    objetivos = set(solicitud.objetivos)
    if not objetivos <= DIRECT | DOMAIN or solicitud.nivel not in NIVELES_VALIDOS:
        raise ValueError("Objetivo o nivel no compatible.")
    grupos = list(dict.fromkeys(solicitud.grupos))
    nivel = ["PRINCIPIANTE", "INTERMEDIO", "AVANZADO"].index(solicitud.nivel)
    directos = sorted(objetivos & DIRECT)
    opciones = []
    entradas, destinos = [], []
    for item in solicitud.candidatos:
        principales = set(item.principales) & set(grupos)
        secundarios = set(item.secundarios) & set(grupos)
        if not principales and not secundarios:
            continue
        if item.dificultad not in NIVELES_VALIDOS or ["PRINCIPIANTE", "INTERMEDIO", "AVANZADO"].index(item.dificultad) > nivel:
            continue
        fila = ROWS.get(item.codigo)
        if item.codigo and not fila:
            continue
        opcion = dict(id=item.id, principales=principales, secundarios=secundarios, fila=fila, votos=[], entradas=[], preferencia=item.preferencia)
        opciones.append(opcion)
        if fila:
            for grupo in sorted((principales or secundarios) & FEATURE_GROUPS):
                for objetivo in directos:
                    entradas.append(dict(OBJETIVO=objetivo, NIVEL_EXPERIENCIA=solicitud.nivel,
                        GRUPO_MUSCULAR=grupo, TIPO_EJERCICIO=fila["TIPO_EJERCICIO"],
                        DIFICULTAD_EJERCICIO=fila["DIFICULTAD"], PATRON_MOVIMIENTO=fila["PATRON_MOVIMIENTO"],
                        MODALIDAD=fila["MODALIDAD"], LATERALIDAD=fila["LATERALIDAD"],
                        DEMANDA_ESTABILIDAD=fila["DEMANDA_ESTABILIDAD"]))
                    destinos.append((opcion, grupo))
    if entradas:
        probabilidades = modelo.predict_proba(pd.DataFrame(entradas))
        pesos = [{"BAJA": 0, "MEDIA": 1, "ALTA": 2}[c] for c in modelo.classes_]
        for (opcion, grupo), entrada, probs in zip(destinos, entradas, probabilidades):
            opcion["votos"].append((grupo, float(probs @ pesos), pesos[int(probs.argmax())]))
            opcion["entradas"].append(entrada)

    fuerza = "FUERZA" in objetivos
    minimo, maximo = (5, 8) if fuerza else (8, 12) if "HIPERTROFIA" in objetivos else (10, 15)
    series = 2 if nivel == 0 or solicitud.minutos <= 30 else 3
    descanso = (120 if solicitud.minutos < 60 else 150) if fuerza else (60 if solicitud.minutos < 60 else 90)
    coste = series * maximo * 4 + (series - 1) * descanso + 90
    cantidad = min(7 if nivel == 0 else 10, 1 + solicitud.minutos // 12,
                   max(1, (solicitud.minutos * 60 - 300) // coste))
    cobertura = dict.fromkeys(grupos, 0.0)
    patrones, elegidos = set(), []
    traza_ranking = []
    modelo_aplicado = False
    while opciones and len(elegidos) < cantidad:
        # Coverage comes first; a secondary muscle counts half of a direct assignment.
        def orden(item):
            fila = item["fila"] or {}
            grupo = min(item["principales"] or item["secundarios"], key=lambda g: (cobertura[g], g))
            votos = [(s, p) for g, s, p in item["votos"] if g == grupo]
            prioridad = round(sum(p for _, p in votos) / len(votos)) if votos else 1
            score = sum(s for s, _ in votos) / len(votos) if votos else 0
            patron = fila.get("PATRON_MOVIMIENTO")
            return (cobertura[grupo] == 0, bool(item["principales"]), bool(fila),
                    prioridad, -cobertura[grupo], bool(patron and patron not in patrones),
                    fila.get("TIPO_EJERCICIO") == "COMPUESTO", item["preferencia"], score, -item["id"])
        elegido = max(opciones, key=orden)
        traza_ranking.append(dict(idEjercicio=elegido["id"], preferenciaEvaluada=elegido["preferencia"], entradasModelo=elegido["entradas"],
            claveOrden=list(orden(elegido)), votosModelo=[
                dict(grupo=g, puntuacion=s, prioridad=p) for g, s, p in elegido["votos"]]))
        opciones.remove(elegido)
        modelo_aplicado |= bool(elegido["votos"])
        for grupo in elegido["principales"]:
            cobertura[grupo] += 1
        for grupo in elegido["secundarios"] - elegido["principales"]:
            cobertura[grupo] += .5
        patrones.add((elegido["fila"] or {}).get("PATRON_MOVIMIENTO"))
        elegidos.append(dict(idEjercicio=elegido["id"], series=series, repsMin=minimo,
                             repsMax=maximo, descanso=descanso, unidad="KG", notas=""))
    return dict(**MODELO, trazaRanking=traza_ranking, reglas=RULES, reglasPreferencias="evaluacion-v1", modeloAplicado=modelo_aplicado, cantidadSolicitada=cantidad,
                cantidadGenerada=len(elegidos), minutosEstimados=(300 + coste * len(elegidos) + 59) // 60 if elegidos else 0,
                gruposSinCobertura=[g for g in grupos if not cobertura[g]], ejercicios=elegidos)
