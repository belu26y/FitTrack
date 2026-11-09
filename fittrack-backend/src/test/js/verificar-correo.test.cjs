const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");
const source = fs.readFileSync(path.join(__dirname, "../../main/resources/static/verificar-correo.js"), "utf8");

async function check(token, response) {
  const button = { disabled: true, addEventListener: (_, callback) => { button.click = callback; } };
  const result = {};
  const requests = [];
  let cleaned = false;
  vm.runInNewContext(source, {
    URLSearchParams,
    location: { hash: "#token=" + token, pathname: "/verificar-correo.html" },
    history: { replaceState: (_, __, url) => { cleaned = url === "/verificar-correo.html"; } },
    document: { getElementById: id => id === "verificar" ? button : result },
    fetch: async (url, options) => {
      requests.push({ url, options });
      if (response === "network") throw new Error("simulated network failure");
      return { ok: response };
    }
  });
  assert.ok(cleaned);
  assert.equal(requests.length, 0, "GET or page load must not consume token");
  if (token.length !== 43) {
    assert.ok(button.disabled);
    return;
  }
  assert.equal(button.disabled, false);
  await button.click();
  assert.equal(requests[0].url, "api/v1/usuarios/verificar-correo");
  assert.equal(requests[0].options.method, "POST");
  assert.equal(JSON.parse(requests[0].options.body).token, token);
  assert.ok(!result.textContent.includes(token));
  if (response === true) assert.match(result.textContent, /Correo verificado/);
  else if (response === false) assert.match(result.textContent, /nuevo enlace/);
  else assert.equal(button.disabled, false);
}

(async () => {
  await check("short", true);
  await check("a".repeat(43), true);
  await check("a".repeat(43), false);
  await check("a".repeat(43), "network");
  console.log("Verificación web: 4 casos aprobados.");
})().catch(error => { console.error(error); process.exitCode = 1; });
