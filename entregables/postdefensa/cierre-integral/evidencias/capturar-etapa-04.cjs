const http = require('node:http')
const fs = require('node:fs')
const os = require('node:os')
const path = require('node:path')
const { spawn } = require('node:child_process')
const root = path.resolve(__dirname, '../../../../fittrack-frontend/dist')
const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8')
const fixture = function () {
  const q = new URLSearchParams(location.search)
  const history = q.get('case') === 'history'
  localStorage.setItem('fittrack.locale', q.get('lang'))
  localStorage.setItem('fittrack.theme', q.get('theme'))
  sessionStorage.setItem('fittrack.refresh', 'VISUAL-FIXTURE')
  const user = { idUsuario: 1, nombre: 'QA', correo: 'visual@example.test', rol: 'USUARIO', perfilCompleto: true }
  const goal = { idObjetivo: 7, nombre: 'GANAR_MASA_MUSCULAR' }
  const group = { id: 2, codigo: 'PECHO', nombre: 'Pecho' }
  const exercise = { idEjercicio: 44, nombre: 'Press de banca con barra', nombreEn: 'Barbell bench press',
    series: history ? 3 : 2, repsMin: 8, repsMax: 10, descanso: 90, unidad: 'KG', notas: '' }
  const raw = window.fetch.bind(window)
  window.fetch = (url, options) => {
    const u = new URL(url, location.href)
    if (!u.pathname.startsWith('/api/')) return u.origin === location.origin ? raw(url, options) : Promise.resolve(new Response())
    let body = []
    if (u.pathname.endsWith('/token/refresh')) body = { accessToken: 'visual', refreshToken: 'visual', tipoToken: 'Bearer', usuario: user }
    else if (u.pathname.endsWith('/usuarios/me')) body = user
    else if (u.pathname.endsWith('/ml/salud')) body = { estado: 'OK' }
    else if (u.pathname.endsWith('/ejercicios/metadata')) body = { grupos: [group], equipamientos: [], niveles: [] }
    else if (u.pathname.endsWith('/objetivos')) body = [goal]
    else if (u.pathname.endsWith('/perfil')) body = { nombre: 'QA', apellidos: 'Prueba', nombreUsuario: 'qa', genero: 'MUJER',
      fechaNacimiento: '1995-01-01', pesoKg: 65, estaturaCm: 162, nivelExperiencia: 'INTERMEDIO', disponibilidadSemanal: 3,
      objetivos: [goal], perfilCompleto: true }
    else if (u.pathname.endsWith('/ejercicios/44')) body = { id: 44, nombre: exercise.nombre, nombreEn: exercise.nombreEn,
      principales: [group], secundarios: [], multimedia: [], equipamientos: [] }
    else if (u.pathname.endsWith('/jornada-automatica')) body = { id: 80, dias: [{ nombre: 'Rutina orientativa',
      descripcion: '', grupos: [2], ejercicios: [exercise] }], minutosEstimados: 11, cantidadGenerada: 1, cantidadSolicitada: 1,
      gruposSinCobertura: [], motivos: [], modeloAplicado: true, cargasOrientativas: {}, explicacionesEjercicios: {
        44: ['NIVEL_GRUPOS_COMPATIBLES', 'EQUIPO_DISPONIBLE', 'PRIORIDAD_MODELO',
          history ? 'DESEMPENO_COMPARABLE_SIN_SUBIR_KG' : 'PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE'] },
      dosificacion: { 44: { ...exercise, segundos: 325, motivos: [], seleccion: [], historial: {
        estado: history ? 'CONSISTENTE' : 'SIN_HISTORIAL', dias: history ? 3 : 0 } } } }
    return Promise.resolve(Response.json(body))
  }
}
const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost')
  if (url.pathname.startsWith('/app/')) {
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
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'fittrack-chrome-qa-'))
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
    await send('Emulation.setDeviceMetricsOverride', { width: Number(process.env.FITTRACK_VIEWPORT || 1180), height: 880, deviceScaleFactor: 1, mobile: false })
    for (const [scenario, lang, theme, title, evidence] of [
      ['new', 'es', 'light', 'Por qué se propuso', 'faltan registros comparables'],
      ['history', 'en', 'dark', 'Why it was suggested', 'Comparable sessions informed'],
    ]) {
      await send('Page.navigate', { url: 'http://127.0.0.1:' + server.address().port
        + '/app/rutinas/generar-ia?case=' + scenario + '&lang=' + lang + '&theme=' + theme })
      await wait("location.search.includes('case=" + scenario + "') && Array.from(document.querySelectorAll('button')).some(x => !x.disabled && /^(Generar propuesta|Generate proposal)$/i.test(x.textContent.trim()))")
      await evaluate("Array.from(document.querySelectorAll('button')).find(x => !x.disabled && /^(Generar propuesta|Generate proposal)$/i.test(x.textContent.trim())).click()")
      await wait("Array.from(document.querySelectorAll('summary')).some(x => x.innerText.includes(" + JSON.stringify(title) + "))")
      await evaluate("Array.from(document.querySelectorAll('summary')).find(x => x.innerText.includes(" + JSON.stringify(title) + ")).click()")
      await wait("document.querySelector('.ia-exercise details[open]').innerText.includes(" + JSON.stringify(evidence) + ")")
      await evaluate("document.querySelector('.ia-exercise').scrollIntoView({block:'center'})")
      await pause(200)
      const image = await send('Page.captureScreenshot', { format: 'png' })
      fs.writeFileSync(path.join(__dirname, (process.env.FITTRACK_VIEWPORT ? 'movil-' : '') + 'visual-explicacion-' + scenario + '-' + lang + '.png'), Buffer.from(image.data, 'base64'))
      console.log('PASS', scenario, lang, theme)
    }
  } finally {
    socket?.close()
    chrome.kill()
    server.close()
    await pause(700)
    const checked = fs.realpathSync(profile)
    if (path.dirname(checked) !== fs.realpathSync(os.tmpdir()) || !path.basename(checked).startsWith('fittrack-chrome-qa-'))
      throw Error('Unexpected Chrome profile location')
    fs.rmSync(checked, { recursive: true, force: true, maxRetries: 5, retryDelay: 200 })
  }
}
main().catch(error => { console.error(error.message); process.exitCode = 1 })
