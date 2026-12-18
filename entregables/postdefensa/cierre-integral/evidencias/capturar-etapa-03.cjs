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
  const scenario = q.get('case')
  localStorage.setItem('fittrack.locale', q.get('lang'))
  localStorage.setItem('fittrack.theme', q.get('theme'))
  sessionStorage.setItem('fittrack.refresh', 'VISUAL-FIXTURE')
  const user = { idUsuario: 1, nombre: 'QA', correo: 'visual@example.test', rol: 'USUARIO', perfilCompleto: true }
  const exercise = { id: 7, nombre: 'Press banca', nombreEn: 'Bench press', codigosGrupos: 'PECHO', mejorCarga: 100 }
  const first = { fecha: '2026-01-02', series: 2, repeticiones: 10, carga: 60, volumen: 1200, duracion: null }
  const latest = { ...first, fecha: '2026-03-10', carga: 80, volumen: 1600 }
  const original = window.fetch.bind(window)
  window.fetch = (url, options) => {
    const u = new URL(url, location.href)
    if (!u.pathname.startsWith('/api/')) return original(url, options)
    let body = []
    if (u.pathname.endsWith('/token/refresh')) body = { accessToken: 'visual', refreshToken: 'visual', tipoToken: 'Bearer', usuario: user }
    else if (u.pathname.endsWith('/usuarios/me')) body = user
    else if (u.pathname.endsWith('/progreso/tendencias')) body = scenario === 'increase'
      ? [{ id: 1, ejercicio: 7, metrica: 'CARGA', estado: 'PROGRESO', inicio: first.fecha, fin: latest.fecha }] : []
    else if (u.pathname.endsWith('/progreso/dashboard')) {
      const count = scenario === 'empty' ? 0 : scenario === 'single' ? 1 : 2
      const comparison = { registros: count, inicial: first, actual: count === 1 ? first : latest,
        medidas: [{ metrica: 'CARGA', estado: scenario === 'single' ? 'UNICA' : scenario === 'different' ? 'NO_COMPARABLE' : 'AUMENTO',
          diferencia: scenario === 'increase' ? 20 : null, porcentaje: scenario === 'increase' ? 33.33 : null }] }
      if (scenario === 'increase') comparison.medidas.push({
        metrica: 'VOLUMEN', estado: 'AUMENTO', diferencia: 400, porcentaje: 33.33,
      })
      if (u.searchParams.has('ejercicio')) body = { evolucion: [], sesionesDetalle: [], comparacionHistorica: comparison }
      else body = { hoy: '2026-03-10', inicio: '2026-01-02', fin: '2026-03-10',
        totales: { sesiones: count, dias: count, primera: count ? first.fecha : null, segundos: 600,
          ejercicios: count ? 1 : 0, ejerciciosRealizados: count, series: count * 2, repeticiones: 10, volumen: 1200 },
        musculos: count ? [{ codigo: 'PECHO', nombre: 'Pecho', realizados: count, series: count * 2 }] : [],
        ejercicios: count ? [exercise] : [], sesiones: [], pesoCorporal: [{ fecha: first.fecha, peso: 65 }] }
    }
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
    for (const [scenario, lang, theme, expected] of [
      ['increase', 'es', 'light', 'aumentó de 60 kg a 80 kg'],
      ['different', 'en', 'dark', 'a comparable change cannot be calculated'],
      ['single', 'es', 'light', 'Hay una sola sesión'],
      ['empty', 'en', 'dark', 'Exercise results'],
    ]) {
      await send('Page.navigate', { url: 'http://127.0.0.1:' + server.address().port
        + '/app/progreso?case=' + scenario + '&lang=' + lang + '&theme=' + theme })
      await wait("location.search.includes('case=" + scenario + "') && document.querySelectorAll('.period-picker button').length === 4")
      if (await evaluate("!!document.querySelector('.historical-comparison')")) throw Error('Comparison visible outside all time')
      await evaluate("document.querySelector('.period-picker button:last-child').click()")
      if (scenario !== 'empty') {
        await wait("!!document.querySelector('.result-button')")
        if (scenario === 'increase') await evaluate(`(() => {
          const filter = [...document.querySelectorAll('select')].find(x => [...x.options].some(o => o.value === 'PECHO'))
          filter.value = 'PECHO'; filter.dispatchEvent(new Event('change', { bubbles: true }))
        })()`)
        await evaluate("document.querySelector('.result-button').click()")
      }
      const selector = scenario === 'empty' ? 'section.flow-panel' : '.historical-comparison'
      await wait('Array.from(document.querySelectorAll(' + JSON.stringify(selector) + ')).some(x => x.innerText.includes('
        + JSON.stringify(expected) + '))')
      if (scenario === 'empty') await wait("Array.from(document.querySelectorAll('section.flow-panel')).some(x => x.innerText.includes('Exercise results') && x.innerText.includes('No records match this selection.'))")
      if (scenario === 'increase') {
        const select = value => evaluate(`(() => {
          const metric = document.querySelector('.historical-comparison select')
          metric.value = '${value}'; metric.dispatchEvent(new Event('change', { bubbles: true }))
        })()`)
        await select('VOLUMEN')
        await wait("document.querySelector('.historical-comparison').innerText.includes('400 kg·rep')")
        await select('CARGA')
        await wait("!!document.querySelector('.historical-comparison canvas') && document.querySelector('.historical-comparison').innerText.includes('aumentó de 60 kg a 80 kg')")
      }
      await evaluate('Array.from(document.querySelectorAll(' + JSON.stringify(selector) + ')).find(x => x.innerText.includes('
        + JSON.stringify(expected) + ')).scrollIntoView({block:"center"})')
      await pause(250)
      const image = await send('Page.captureScreenshot', { format: 'png' })
      fs.writeFileSync(path.join(__dirname, (process.env.FITTRACK_VIEWPORT ? 'movil-' : '') + 'visual-' + scenario + '-' + lang + '-' + theme + '.png'), Buffer.from(image.data, 'base64'))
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
