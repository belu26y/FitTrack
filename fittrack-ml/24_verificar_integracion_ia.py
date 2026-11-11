"""Prueba HTTP real. Arrancar Spring y FastAPI antes de ejecutar."""
import os
from uuid import uuid4

import requests

BASE = os.environ.get("FITTRACK_QA_API", "http://localhost:8080") + "/api/v1"


def api(method, path, token=None, **kwargs):
    response = requests.request(method, BASE + path, timeout=20,
                                headers={"Authorization": f"Bearer {token}"} if token else {}, **kwargs)
    return response


def checked(response):
    assert response.ok, (response.status_code, response.request.path_url, response.json().get("detail"))
    return response.json() if response.content else None


def login(name):
    response = api("POST", "/usuarios/login", json={
        "correo": f"{name}@fittrack-demo.test", "contrasena": os.environ["FITTRACK_DEMO_PASSWORD"],
    })
    return checked(response)["accessToken"]


def main():
    camila = login("camila.vargas")
    context = checked(api("GET", "/rutinas/contexto-ia", camila))
    catalog = checked(api("GET", "/ejercicios/metadata", camila))
    goal = next(x for x in context["objetivos"] if x["nombre"] == "GANAR_MASA_MUSCULAR")
    group = next(x for x in catalog["grupos"] if x["codigo"] == "ESPALDA")
    payload = dict(objetivo=goal["idObjetivo"], grupo=group["id"], minutos=45,
                   equipos=["MANCUERNAS", "BANCO", "POLEA", "MAQUINA"])
    response = api("POST", "/rutinas/propuestas-ia", camila, json=payload)
    if os.getenv("FITTRACK_QA_ML_DOWN") == "1":
        assert response.status_code == 503, response.status_code
        assert "dias" not in response.json()
        print("ML apagado: HTTP 503 sin propuesta.")
        return
    proposal = checked(response)
    assert len(proposal["version"]) == 64
    mateo = login("mateo.salazar")
    assert api("POST", f"/rutinas/propuestas-ia/{proposal['id']}/descartar", mateo).status_code == 404
    routine = proposal["dias"][0]
    routine["nombre"] = f"QA IA Camila {uuid4().hex[:8]}"
    routine["ejercicios"][0]["descanso"] = 120
    saved = checked(api("POST", f"/rutinas/propuestas-ia/{proposal['id']}/guardar", camila, json=routine))
    try:
        assert any(x["id"] == saved["id"] for x in checked(api("GET", "/rutinas", camila)))
        stored = checked(api("GET", f"/rutinas/{saved['id']}", camila))
        assert stored["ejercicios"][0]["descanso"] == 120
    finally:
        checked(api("DELETE", f"/rutinas/{saved['id']}", camila))
    print("Camila: login, propuesta FastAPI, edición, guardado y listado; rutina de QA archivada.")
    trends = checked(api("POST", "/progreso/tendencias", mateo))
    assert any("Press banca con barra" == x["nombre"] and x["estado"] == "POSIBLE_ESTANCAMIENTO" for x in trends)
    before = checked(api("GET", "/notificaciones", mateo))
    checked(api("POST", "/progreso/tendencias", mateo))
    after = checked(api("GET", "/notificaciones", mateo))
    assert before["total"] == after["total"]
    alert = next(x for x in after["contenido"] if x["titulo"] == "Press banca con barra")
    assert alert["contexto"] == "/app/progreso"
    checked(api("PUT", f"/notificaciones/{alert['id']}/lectura", mateo))
    print("Mateo: login, estancamiento, notificación, deduplicación y contexto de Progreso.")


if __name__ == "__main__":
    main()
