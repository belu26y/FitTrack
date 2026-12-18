const http = require('node:http')
const fs = require('node:fs')
const path = require('node:path')
const { spawn } = require('node:child_process')
const root = path.resolve(__dirname, '../../../fittrack-frontend/dist')
const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8')
const fixture = function () {
  const query = new URLSearchParams(location.search)
  localStorage.setItem('fittrack.locale', query.get('lang'))
  localStorage.setItem('fittrack.theme', query.get('theme'))
  sessionStorage.setItem('fittrack.refresh', 'VISUAL-FIXTURE')
  const user = { idUsuario: 1, nombre: 'QA', correo: 'visual@example.test', rol: 'ADMINISTRADOR', perfilCompleto: true }
  let revision = 'PENDIENTE'
  const original = window.fetch.bind(window)
  window.fetch = (url, options) => {
    const path = new URL(url, location.href).pathname
    if (!path.startsWith('/api/')) return original(url, options)
    if (path.endsWith('/token/refresh')) return Promise.resolve(Response.json({ accessToken: 'visual', refreshToken: 'visual', tipoToken: 'Bearer', usuario: user }))
    if (path.endsWith('/usuarios/me')) return Promise.resolve(Response.json(user))
    if (path.endsWith('/experiencias-ia/101/44') && options.method === 'PUT') {
      const body = JSON.parse(options.body)
      if (body.estado !== 'ACEPTADO' || body.prioridad !== 'MEDIA' || body.fundamento !== 'COMPATIBILIDAD_CON_AJUSTES')
        return Promise.resolve(new Response(null, { status: 400 }))
      revision = body.estado
      return Promise.resolve(new Response(null, { status: 204 }))
    }
    if (path.endsWith('/experiencias-ia')) return Promise.resolve(Response.json([{
      id_sesion: 101, id_recomendado: 44, recomendada_en: '2026-12-15T12:00:00-04:00', ejercicio: 'Press de banca',
      modelo: 'a'.repeat(64), dataset: 'b'.repeat(64), ejecucion: 'REALIZADO', objetivo: 'FUERZA', nivel: 'INTERMEDIO',
      dosis_original: '[3, 8, 12, 90]', dosis_planificada: '[2, 8, 12, 90]', series_registradas: 2,
      conservado_al_guardar: true, estrellas: 4, valor: 'ADECUADO', revision, etiquetable: true,
      prioridad: revision === 'ACEPTADO' ? 'MEDIA' : null,
    }]))
    return Promise.resolve(Response.json([]))
  }
}
const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost')
  if (url.pathname === '/admin') {
    res.setHeader('Content-Type', 'text/html')
    return res.end(html.replace('<head>', '<head><script>(' + fixture.toString() + ')()</script>'))
  }
  const file = path.resolve(root, '.' + url.pathname)
  if (!file.startsWith(root + path.sep) || !fs.existsSync(file)) { res.writeHead(404); return res.end() }
  const types = { '.js': 'text/javascript', '.css': 'text/css', '.png': 'image/png', '.svg': 'image/svg+xml' }
  res.setHeader('Content-Type', types[path.extname(file)] || 'application/octet-stream')
  return res.end(fs.readFileSync(file))
})

async function main() {
  const profile = fs.mkdtempSync(path.join(__dirname, 'chrome-qa-'))
  const chrome = spawn(process.env.FITTRACK_CHROME || 'C:/Program Files/Google/Chrome/Application/chrome.exe',
    ['--headless=new', '--disable-gpu', '--no-first-run', '--remote-debugging-port=0', '--user-data-dir=' + profile],
    { windowsHide: true, stdio: 'ignore' })
  let socket
  try {
    await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
    const portFile = path.join(profile, 'DevToolsActivePort')
    for (let i = 0; i < 100 && !fs.existsSync(portFile); i++) await pause(100)
    const port = fs.readFileSync(portFile, 'utf8').split('\n')[0]
    const tabs = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json()
    socket = new WebSocket(tabs.find(tab => tab.type === 'page').webSocketDebuggerUrl)
    await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject })
    let id = 0
    const pending = new Map()
    socket.onmessage = ({ data }) => {
      const message = JSON.parse(data)
      const call = pending.get(message.id)
      if (!call) return
      pending.delete(message.id)
      clearTimeout(call.timer)
      if (message.error) call.reject(Error(message.error.message))
      else call.resolve(message.result)
    }
    const send = (method, params = {}) => new Promise((resolve, reject) => {
      const key = ++id
      const timer = setTimeout(() => { pending.delete(key); reject(Error(method + ' timeout')) }, 10000)
      pending.set(key, { resolve, reject, timer })
      socket.send(JSON.stringify({ id: key, method, params }))
    })
    const evaluate = async expression => (await send('Runtime.evaluate', { expression, returnByValue: true })).result.value
    async function wait(expression) {
      for (let i = 0; i < 100; i++) {
        if (await evaluate(expression)) return
        await pause(100)
      }
      throw Error('Missing: ' + expression + ' | ' + String(await evaluate('document.body?.innerText?.slice(0,1000)')))
    }
    await send('Emulation.setDeviceMetricsOverride', { width: 1180, height: 880, deviceScaleFactor: 1, mobile: false })
    await send('Page.navigate', { url: 'http://127.0.0.1:' + server.address().port + '/admin?seccion=retroalimentacion&lang=es&theme=dark' })
    await wait("document.body.innerText.includes('Press de banca')")
    await evaluate("Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Revisar').click()")
    await wait("!!document.querySelector('article form select')")
    await evaluate("(() => { const s=document.querySelector('article form select'); s.value='ACEPTADO'; s.dispatchEvent(new Event('change',{bubbles:true})); })()")
    await wait("document.querySelector('article form').innerText.includes('compatibilidad con ajustes')")
    const image = await send('Page.captureScreenshot', { format: 'png' })
    fs.writeFileSync(path.join(__dirname, 'visual-web-admin.png'), Buffer.from(image.data, 'base64'))
    await evaluate("document.querySelector('article form button[type=submit]').click()")
    await wait("document.querySelector('article h3').innerText.includes('Aceptado para dataset') && !document.querySelector('article form')")
    console.log('PASS revisión autorizada, rúbrica y actualización de estado')
  } finally {
    socket?.close()
    chrome.kill()
    server.close()
    await pause(700)
    const checked = fs.realpathSync(profile)
    if (path.dirname(checked) !== fs.realpathSync(__dirname) || !path.basename(checked).startsWith('chrome-qa-'))
      throw Error('Unexpected Chrome profile location')
    fs.rmSync(checked, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 })
  }
}
main().catch(error => { console.error(error.message); process.exitCode = 1 })
