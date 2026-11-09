"use strict";
const token = new URLSearchParams(location.hash.slice(1)).get("token");
history.replaceState(null, "", location.pathname);
const boton = document.getElementById("verificar");
const resultado = document.getElementById("resultado");
if (/^[A-Za-z0-9_-]{43}$/.test(token || "")) {
  boton.disabled = false;
} else {
  resultado.textContent = "Enlace inválido. Solicita un nuevo correo de verificación.";
}
boton.addEventListener("click", async () => {
  boton.disabled = true;
  resultado.textContent = "Verificando…";
  try {
    const respuesta = await fetch("api/v1/usuarios/verificar-correo", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      cache: "no-store",
      credentials: "omit",
      body: JSON.stringify({ token })
    });
    resultado.textContent = respuesta.ok
      ? "Correo verificado. Ya puedes iniciar sesión en FitTrack."
      : "No se pudo verificar el correo. Solicita un nuevo enlace.";
  } catch {
    resultado.textContent = "No se pudo conectar. Vuelve a intentarlo.";
    boton.disabled = false;
  }
});
