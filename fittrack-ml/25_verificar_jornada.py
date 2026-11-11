"""Real HTTP matrix for the new routine contract. Every proposal is discarded."""
import importlib

qa = importlib.import_module("24_verificar_integracion_ia")


def main():
    token = qa.login("nicolás.romero")
    groups = qa.checked(qa.api("GET", "/ejercicios/metadata", token))["grupos"]
    goals = qa.checked(qa.api("GET", "/objetivos", token))
    by_group = {g["codigo"]: g["id"] for g in groups}
    by_goal = {g["nombre"]: g["idObjetivo"] for g in goals}
    hypertrophy = by_goal["GANAR_MASA_MUSCULAR"]

    def generate(label, objectives, muscles, minutes):
        response = qa.api("POST", "/rutinas/propuestas-ia/jornada", token,
                          json=dict(objetivos=objectives, grupos=muscles, minutos=minutes))
        result = qa.checked(response)
        try:
            assert result["cantidadGenerada"] > 0 and result["minutosEstimados"] <= minutes, label
            assert not result["gruposSinCobertura"], (label, result["gruposSinCobertura"])
            print(f"{label}: {result['cantidadGenerada']}/{result['cantidadSolicitada']}, "
                  f"{result['minutosEstimados']} min, ML={result['modeloAplicado']}")
        finally:
            qa.checked(qa.api("POST", f"/rutinas/propuestas-ia/{result['id']}/descartar", token))

    for name, group in by_group.items():
        generate(name, [hypertrophy], [group], 45)
    for name, goal in by_goal.items():
        generate(name, [goal], [by_group["PECHO"]], 45)
    for time in [30, 45, 60, 75, 90, 120]:
        generate(str(time), [hypertrophy], [by_group["PECHO"], by_group["ESPALDA"]], time)


if __name__ == "__main__":
    main()
