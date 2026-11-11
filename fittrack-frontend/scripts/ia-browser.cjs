// Real login and domain requests. Run from repository root with Spring on port 18084.
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawn } = require('node:child_process');
const assert = require('node:assert/strict');
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const origin = 'http://127.0.0.1:18085';
const liveOrigin = process.env.FITTRACK_QA_LIVE_ORIGIN;
const root = path.resolve('fittrack-frontend/dist');
const server = http.createServer((req, res) => {
  const url = new URL(req.url, origin);
  if (process.env.FITTRACK_QA_AUTH === '1' && req.method === 'POST' && url.pathname === '/api/v1/rutinas/propuestas-ia/jornada') {
    res.writeHead(503, {'Content-Type':'application/problem+json'});
    return res.end(JSON.stringify({status:503,detail:'FitTrack ML no está disponible.'}));
  }
  const file = path.resolve(root, url.pathname.startsWith('/assets/') ? '.' + url.pathname : 'index.html');
  if (!file.startsWith(root + path.sep)) return res.writeHead(403).end();
  try {
    let body = fs.readFileSync(file);
    const ext = path.extname(file);
    res.setHeader('Content-Type', { '.html':'text/html', '.js':'text/javascript', '.css':'text/css' }[ext] || 'application/octet-stream');
    if (ext === '.html') body = body.toString().replace('<head>', `<head><script>
      localStorage.setItem('fittrack.locale','es');
      const request=window.fetch.bind(window);
      window.fetch=async(url,options)=>{
        const u=new URL(url,location.href);
        if(u.pathname.endsWith('/propuestas-ia/jornada')&&options?.method==='POST'){
          if(window.__iaAuthError)return request(location.origin+u.pathname,options);
          if(window.__iaVisualError)return new Response('{}',{status:503,headers:{'Content-Type':'application/json'}});
          if(window.__iaVisualDelay)await new Promise(resolve=>setTimeout(resolve,3500));
        }
        return request(u.pathname.startsWith('/api/')?'http://127.0.0.1:18084'+u.pathname+u.search:url,options);
      };
    </script>`);
    res.end(body);
  } catch { res.writeHead(404).end(); }
});

async function run() {
  assert.ok(process.env.FITTRACK_DEMO_PASSWORD, 'Falta FITTRACK_DEMO_PASSWORD');
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'fittrack-ia-'));
  const chrome = spawn(process.env.FITTRACK_CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    ['--headless=new', '--no-first-run', '--user-data-dir=' + profile, '--remote-debugging-port=0'],
    { windowsHide:true, stdio:'ignore' });
  let socket;
  try {
    const portFile = path.join(profile, 'DevToolsActivePort');
    for (let i=0;i<100&&!fs.existsSync(portFile);i++) await pause(50);
    const port = fs.readFileSync(portFile,'utf8').split('\n')[0];
    const tabs = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
    socket = new WebSocket(tabs.find(tab => tab.type==='page').webSocketDebuggerUrl);
    await new Promise((resolve,reject)=>{ socket.onopen=resolve;socket.onerror=reject; });
    let id=0;
    const calls=new Map();
    const requests=new Map();
    socket.onmessage=event=>{
      const m=JSON.parse(event.data), call=calls.get(m.id);
      if(call){
        calls.delete(m.id);clearTimeout(call.timer);
        if(m.error)call.reject(Error(m.error.message));else call.resolve(m.result);
      }
      if(m.method==='Network.requestWillBeSent'){
        const {requestId,request}=m.params;
        const pathname=new URL(request.url).pathname;
        if(pathname.startsWith('/api/')) requests.set(requestId,{path:pathname,method:request.method,
          bearer:Object.entries(request.headers).some(([key,value])=>key.toLowerCase()==='authorization'&&value.startsWith('Bearer '))});
      }
      if(m.method==='Network.responseReceived'){
        const record=requests.get(m.params.requestId);
        if(record){
          record.status=m.params.response.status;
          record.challenge=Object.entries(m.params.response.headers).find(([key])=>key.toLowerCase()==='www-authenticate')?.[1];
        }
      }
    };
    const send=(method,params={})=>new Promise((resolve,reject)=>{
      const key=++id, timer=setTimeout(()=>{calls.delete(key);reject(Error('CDP timeout: '+method));},15000);
      calls.set(key,{resolve,reject,timer});socket.send(JSON.stringify({id:key,method,params}));
    });
    const evaluate=async expression=>{
      const result=await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});
      if(result.exceptionDetails) throw Error('Falló la operación DOM');
      return result.result.value;
    };
    const wait=async (expression,label)=>{
      for(let i=0;i<240;i++){if(await evaluate(expression))return;await pause(75);}
      throw Error(label+': '+await evaluate('location.pathname'));
    };
    const click=selector=>evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
    const textButton=text=>evaluate(`[...document.querySelectorAll('button')].find(b=>b.textContent.trim()===${JSON.stringify(text)}).click()`);
    const set=(selector,value)=>evaluate(`{const el=document.querySelector(${JSON.stringify(selector)});el.value=${JSON.stringify(value)};el.dispatchEvent(new Event('input',{bubbles:true}));}`);
    await send('Network.enable');
    const authCheck = process.env.FITTRACK_QA_AUTH === '1';
    const login=async name=>{
      await send('Network.clearBrowserCookies');
      await send('Page.navigate',{url:(liveOrigin || origin)+'/login'});
      await wait("!!document.querySelector('#correo')",'Formulario login');
      await set('#correo',name+'@fittrack-demo.test');
      await set('#contrasena',process.env.FITTRACK_DEMO_PASSWORD);
      await click('button[type=submit]');
      await wait("location.pathname.startsWith('/app')",'Login real');
    };
    const contract = process.env.FITTRACK_QA_CONTRATO === '1';
    const visual = process.env.FITTRACK_QA_VISUAL === '1';
    async function capture(state) {
      if (!visual) return;
      const folder = path.resolve('evidencias/ia-ux');
      fs.mkdirSync(folder,{recursive:true});
      for (const [width,height,theme] of [[1366,768,'light'],[1440,900,'dark'],[1920,1080,'light'],[390,844,'dark']]) {
        await send('Emulation.setDeviceMetricsOverride',{width,height,deviceScaleFactor:1,mobile:width<650});
        await evaluate(`{ document.documentElement.dataset.theme='${theme}'; window.scrollTo(0,0); }`);
        if (width<650) {
          const focus = { cargando:'.ia-spinner', error:'.ia-error', parcial:'.ia-partial', completa:'.ia-exercise' }[state];
          if (focus) await evaluate(`document.querySelector(${JSON.stringify(focus)}).scrollIntoView({block:'center'})`);
        }
        await pause(100);
        assert.ok(await evaluate('document.documentElement.scrollWidth<=innerWidth'),`Overflow: ${state} ${width}×${height}`);
        const shot=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});
        fs.writeFileSync(path.join(folder,`${state}-${width}x${height}-${theme}.png`),Buffer.from(shot.data,'base64'));
      }
    }
    await login(process.env.FITTRACK_QA_DEMO || 'camila.vargas');
    await click('a[href="/app/rutinas"]');
    await wait("!!document.querySelector('a[href=\"/app/rutinas/generar-ia\"]')",'Enlace IA');
    await click('a[href="/app/rutinas/generar-ia"]');
    await wait("!!document.querySelector('.ia-choice')",'Preferencias IA');
    const preferences = (goals, groups, minutes) => evaluate(`(async()=>{
      const fields=document.querySelectorAll('.ia-choice');
      for (const [index,values] of [${JSON.stringify(goals)},${JSON.stringify(groups)}].entries()){
        for(const option of fields[index].querySelectorAll('input')) {
          if(option.checked!==values.includes(Number(option.value))) {
            option.click();
            await new Promise(requestAnimationFrame);
          }
        }
        const selected=[...fields[index].querySelectorAll('input:checked')].map(i=>Number(i.value));
        if(selected.length!==values.length||!values.every(value=>selected.includes(value))) throw Error('Selección incompleta');
      }
      const duration=document.querySelector('.ia-grid select');
      duration.value=${JSON.stringify(String(minutes))};
      duration.dispatchEvent(new Event('change',{bubbles:true}));
    })()`);
    if (authCheck) {
      await preferences([1],[2,4],60);
      const session = () => evaluate(`({path:location.pathname,refresh:!!sessionStorage.getItem('fittrack.refresh'),
        localToken:Object.keys(localStorage).some(key=>/token|refresh/i.test(key))})`);
      const initial = await session();
      await textButton('Generar propuesta');
      await wait("location.pathname==='/login'||!!document.querySelector('#ia-name, .ia-error')",'Resultado IA');
      const result = await session();
      result.requests=[...requests.values()];
      console.log(JSON.stringify(result));
      const request = result.requests.find(r=>r.method==='POST'&&r.path.endsWith('/propuestas-ia/jornada'));
      assert.ok(request?.bearer);
      assert.ok(initial.refresh);
      if (process.env.FITTRACK_QA_EXPECT_LOGOUT === '1') {
        assert.equal(request.status,401);
        assert.equal(result.path,'/login');
        assert.equal(result.refresh,false);
      } else {
        assert.equal(result.path,'/app/rutinas/generar-ia');
        assert.equal(result.refresh,true);
        assert.equal(result.requests.filter(r=>r.method==='POST'&&r.path.endsWith('/token/refresh')).length,0);
        if (process.env.FITTRACK_QA_ML_DOWN === '1') {
          assert.equal(request.status,503);
          assert.ok(await evaluate("document.querySelector('[role=alert]')?.textContent.includes('FitTrack ML')"));
          assert.deepEqual(await evaluate("[...document.querySelectorAll('.ia-choice input:checked')].map(i=>Number(i.value)).sort()"),[1,2,4]);
          assert.equal(await evaluate("document.querySelector('.ia-grid select').value"),'60');
        } else {
          assert.equal(request.status,200);
          await textButton('Descartar propuesta');
          await wait("!!document.querySelector('.ia-choice')",'Descarte');
          if (!liveOrigin) {
            await evaluate('window.__iaAuthError=true');
            await textButton('Generar propuesta');
            await wait("!!document.querySelector('.ia-error')",'Error controlado en la misma sesión');
            const failed=await session();
            assert.equal(failed.path,'/app/rutinas/generar-ia');
            assert.equal(failed.refresh,true);
            assert.equal(failed.localToken,false);
            const calls=[...requests.values()].filter(r=>r.method==='POST'&&r.path.endsWith('/propuestas-ia/jornada'));
            assert.deepEqual(calls.map(r=>r.status),[200,503]);
            assert.ok(calls.every(r=>r.bearer));
            assert.ok(![...requests.values()].some(r=>r.method==='POST'&&r.path.endsWith('/token/refresh')));
            assert.deepEqual(await evaluate("[...document.querySelectorAll('.ia-choice input:checked')].map(i=>Number(i.value)).sort()"),[1,2,4]);
            assert.equal(await evaluate("document.querySelector('.ia-grid select').value"),'60');
            console.log(JSON.stringify({statuses:[200,503],...failed}));
          }
        }
      }
      return;
    }
    if (contract) {
      await preferences([1],[2,4],60);
      if (visual) {
        await capture('preferencias');
        await evaluate('window.__iaVisualError=true');
        await textButton('Generar propuesta');
        await wait("document.querySelector('[role=alert]')?.textContent.includes('FitTrack ML no está disponible')",'Alerta visual');
        await capture('error');
        await evaluate('window.__iaVisualError=false;window.__iaVisualDelay=true');
      }
      await textButton('Generar propuesta');
      if (visual) {
        await wait("document.querySelector('form').getAttribute('aria-busy')==='true'",'Carga visual');
        await capture('cargando');
      }
      await wait("!!document.querySelector('#ia-name')",'Jornada espalda y bíceps');
      await capture('espalda-biceps');
      await evaluate('window.__iaVisualDelay=false');
      await set('#ia-name','QA jornada editada');
      await textButton('Descartar propuesta');
      await click('[aria-live="polite"].ia-notice button');
      await wait("!!document.querySelector('.ia-choice')",'Descarte tras editar');
      await preferences([2],[1,5],90);
      await textButton('Generar propuesta');
      await wait("!!document.querySelector('#ia-name')",'Jornada fuerza de pecho y tríceps');
      await capture('pecho-triceps');
      await textButton('Descartar propuesta');
      await wait("!!document.querySelector('.ia-choice')",'Segundo descarte');
      console.log('Chrome: Camila, espalda/bíceps 60 min con edición; fuerza pecho/tríceps 90 min. Sin equipo, ambas descartadas.');
      return;
    }
    await preferences([1],[2],45);
    await textButton('Generar propuesta');
    if(process.env.FITTRACK_QA_ML_DOWN==='1'){
      await wait("document.querySelector('[role=alert]')?.textContent.includes('FitTrack ML no está disponible')",'Error visible de FastAPI');
      assert.equal(await evaluate("!!document.querySelector('input[maxlength=\"150\"]')"),false);
      console.log('Chrome: error de FastAPI visible; sin propuesta.');
      return;
    }
    await wait("!!document.querySelector('input[maxlength=\"150\"]')",'Propuesta FastAPI');
    const name='QA navegador IA '+Date.now();
    await set('input[maxlength="150"]',name);
    await evaluate("document.querySelector('.ia-exercise .ia-actions button').click()");
    await set('input[type=number][max="3600"]','123');
    await textButton('Guardar rutina');
    await wait(`location.pathname==='/app/rutinas'&&document.body.innerText.includes(${JSON.stringify(name)})`,'Rutina guardada en listado');
    console.log('Camila: propuesta FastAPI, edición y guardado en Chrome:',name);
    await textButton('Cerrar sesión');
    await wait("!!document.querySelector('#correo')",'Cerrar sesión Camila');
    await login('mateo.salazar');
    await click('a[href="/app/progreso"]');
    await wait("[...document.querySelectorAll('button')].some(b=>b.textContent.includes('Actualizar análisis')&&!b.disabled)",'Botón de análisis');
    await textButton('Actualizar análisis');
    await wait("[...document.querySelectorAll('article')].some(a=>a.textContent.includes('Press banca con barra')&&a.textContent.includes('Posible estancamiento'))",'Meseta de press banca');
    await click('a[href="/app/notificaciones"]');
    await wait("[...document.querySelectorAll('.notification-item')].some(a=>a.textContent.includes('Press banca con barra'))",'Notificación de Mateo');
    await evaluate("[...document.querySelectorAll('.notification-item')].find(a=>a.textContent.includes('Press banca con barra')).querySelector('a[href=\"/app/progreso\"]').click()");
    await wait("location.pathname==='/app/progreso'",'Retorno a Progreso');
    console.log('Mateo: meseta, notificación y retorno a Progreso en Chrome.');
  } finally {socket?.close();chrome.kill();}
}
server.listen(18085,'127.0.0.1',()=>run().catch(error=>{console.error(error.message);process.exitCode=1;}).finally(()=>server.close()));
