const http = require('node:http');
const apiPort = Number(process.env.FITTRACK_BROWSER_API_PORT || 18080);
const webPort = Number(process.env.FITTRACK_BROWSER_WEB_PORT || 18081);
const webOrigin = 'http://127.0.0.1:' + webPort;
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawn } = require('node:child_process');
const root = path.resolve(process.env.FITTRACK_BROWSER_DIST || 'fittrack-frontend/dist');
const output = path.resolve('fittrack-backend/target/personalizacion-browser');
const runtime = JSON.parse(fs.readFileSync(path.join(output, 'runtime.json'), 'utf8'));
// Authentication bootstrap uses a real test JWT. Every domain request reaches the real HTTP backend.
const inject = `<script>
const credentials=${JSON.stringify(runtime)};
const params=new URL(location.href).searchParams;
const realLogin=params.has('login');
localStorage.setItem('fittrack.theme',params.get('theme')||'light');localStorage.setItem('fittrack.locale',params.get('locale')||'es');if(!realLogin)sessionStorage.setItem('fittrack.refresh','BROWSER-QA-ONLY');
const identity=params.get('other')==='recovery'?credentials.recovery:params.get('other')==='configured'?credentials.configured:params.has('other')?credentials.other:credentials.primary;
const originalFetch=window.fetch.bind(window);
window.fetch=async(url,options={})=>{const u=new URL(url,location.href);if(!realLogin&&u.pathname.endsWith('/token/refresh'))return new Response(JSON.stringify(identity),{headers:{'Content-Type':'application/json'}});if(u.pathname.startsWith('/api/')){const result=await originalFetch('http://127.0.0.1:${apiPort}'+u.pathname+u.search,options);if(u.pathname==='/api/v1/usuarios/login'&&result.ok)window.__qaRealLogin=true;if(u.pathname==='/api/v1/sesiones'&&options.method==='POST'&&result.ok)window.__qaSession=(await result.clone().json()).id;return result;}return originalFetch(url,options);};
</script>`;
const server = http.createServer((req, res) => {
  const pathname = new URL(req.url, 'http://localhost').pathname;
  const file = pathname.startsWith('/assets/') ? path.resolve(root, '.' + pathname) : path.join(root, 'index.html');
  if (!file.startsWith(root + path.sep)) { res.writeHead(403); return res.end(); }
  try {
    let body = fs.readFileSync(file);
    const ext = path.extname(file);
    res.setHeader('Content-Type', ({ '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.jpg': 'image/jpeg', '.png': 'image/png' })[ext] || 'application/octet-stream');
    if (ext === '.html') body = body.toString().replace('<head>', '<head>' + inject);
    res.end(body);
  } catch { res.writeHead(404); res.end(); }
});
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));

async function run() {
    if (process.env.FITTRACK_ANDROID_SERIAL && process.env.FITTRACK_ANDROID_ONLY === 'true') {
      if (process.env.FITTRACK_ANDROID_FLUTTER_PROJECT) {
        const sdk = process.env.FITTRACK_FLUTTER_ROOT;
        const { correo, contrasena } = runtime.login;
        if (!/^[-\w.]+@example\.test$/.test(correo)) throw Error('Android integration requires a synthetic account');
        const noticeEmail = runtime.noticeEmail;
        if (!/^[-\w.]+@example\.test$/.test(noticeEmail || '')) throw Error('Android notices require a synthetic account');
        const runner = spawn(path.join(sdk, 'bin/cache/dart-sdk/bin/dart.exe'), [
          path.join(sdk, 'bin/cache/flutter_tools.snapshot'),
          'test', 'integration_test/android_local_test.dart', '--no-pub',
          '-d', process.env.FITTRACK_ANDROID_SERIAL,
          '--dart-define=FITTRACK_API_URL=http://10.0.2.2:18080',
          '--dart-define=FITTRACK_TEST_EMAIL=' + correo,
          '--dart-define=FITTRACK_TEST_NOTICE_EMAIL=' + noticeEmail,
          '--dart-define=FITTRACK_TEST_PASSWORD=' + contrasena,
          '--dart-define=FITTRACK_TEST_EXPERIENCE_ONLY=' + (process.env.FITTRACK_ANDROID_EXPERIENCE_QA === 'true'),
        ], { cwd: process.env.FITTRACK_ANDROID_FLUTTER_PROJECT,
          env: { ...process.env, FLUTTER_ROOT: sdk }, windowsHide: true, stdio: 'inherit' });
        await new Promise((resolve, reject) => {
          runner.once('error', () => reject(Error('Could not start Flutter integration runner')));
          runner.once('exit', code => code === 0 ? resolve() : reject(Error('Flutter integration failed with exit ' + code)));
        });
      } else {
        await require('./android-local-smoke.cjs')(runtime.login);
      }
      return;
    }
    const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'fittrack-flow-'));
    const chrome = spawn(process.env.FITTRACK_CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', ['--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check', '--user-data-dir=' + profile, '--remote-debugging-port=0', '--remote-debugging-address=127.0.0.1'], { windowsHide: true, stdio: 'ignore' });
    let socket;
    try {
      const portFile = path.join(profile, 'DevToolsActivePort');
      for (let i = 0; i < 100 && !fs.existsSync(portFile); i++) await pause(50);
      const port = fs.readFileSync(portFile, 'utf8').split('\n')[0];
      const tabs = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
      socket = new WebSocket(tabs.find(t => t.type === 'page').webSocketDebuggerUrl);
      await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
      let counter = 0; const calls = new Map();
      socket.onmessage = event => { const m = JSON.parse(event.data); const c = calls.get(m.id); if (c) { calls.delete(m.id); clearTimeout(c.timer); if (m.error) c.reject(Error(m.error.message)); else c.resolve(m.result); } };
      const send = (method, params = {}) => new Promise((resolve, reject) => { const id = ++counter; const timer = setTimeout(() => { calls.delete(id); reject(Error('CDP timeout: ' + method)); }, 10000); calls.set(id, { resolve, reject, timer }); socket.send(JSON.stringify({ id, method, params })); });
      const evaluate = async expression => { const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }); if (r.exceptionDetails) throw Error(r.exceptionDetails.text); return r.result.value; };
      const wait = async expression => { for (let i = 0; i < 120; i++) { if (await evaluate(expression)) return; await pause(50); } throw Error('Timeout: ' + expression + ' DOM: ' + (await evaluate('document.body.innerText')).slice(-1800)); };
      const click = selector => evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
      const textButton = pattern => evaluate(`[...document.querySelectorAll('button')].find(b=>new RegExp(${JSON.stringify(pattern)}).test(b.textContent.trim())).click()`);

      const assert = require('node:assert/strict');
      const select=async(id,value)=>evaluate(`{const e=document.querySelector(${JSON.stringify(id)});e.value=${JSON.stringify(value)};e.dispatchEvent(new Event('change',{bubbles:true}));}`);
      let other=false, language='es', theme='light';
      const go=async(route)=>send('Page.navigate',{url:webOrigin+route+'?theme='+theme+'&locale='+language+(other?'&other='+other:'')});
      const screenshot=async(name)=>{
        assert.equal(await evaluate('document.documentElement.scrollWidth>innerWidth'),false,'horizontal overflow');
        const result=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true});
        fs.writeFileSync(path.join(output,name+'.png'),Buffer.from(result.data,'base64'));
      };
      // This first flow uses the real login and refresh endpoints, without credential bootstrap.
      await send('Page.navigate',{url:webOrigin+'/login?login=real'});
      await wait("!!document.querySelector('#correo')");
      await evaluate(`{const e=document.querySelector('#correo');e.value=${JSON.stringify(runtime.login.correo)};e.dispatchEvent(new Event('input',{bubbles:true}));const p=document.querySelector('#contrasena');p.value=${JSON.stringify(runtime.login.contrasena)};p.dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('form').requestSubmit();}`);
      await wait("location.pathname==='/app' && window.__qaRealLogin===true");
      await send('Page.navigate',{url:webOrigin+'/app/perfil?login=real'});
      await wait("!!document.querySelector('.training-assessment summary')");
      await screenshot('login-local-real-perfil');
      await send('Page.navigate',{url:webOrigin+'/app/rutinas/generar-ia?login=real'});
      await wait("!!document.querySelector('#ia-objective option[value]:not([disabled])')");
      const realGoal=await evaluate("document.querySelector('#ia-objective option:not([disabled])').value");
      await select('#ia-objective',realGoal);await select('#ia-duration','45');await select('#ia-level','INTERMEDIO');
      await wait("!document.querySelector('.ia-actions button.primary').disabled");
      await click('.ia-actions button.primary');await wait("!!document.querySelector('.ia-time-explanation')");
      assert.ok(await evaluate("document.body.innerText.includes('límite máximo')"));
      await screenshot('login-local-real-generador-45');
      const preferences=async(gradual,equipment)=>{
        await go('/app/perfil');
        await wait("!!document.querySelector('details summary')");
        await click('details summary');
        await wait("!!document.querySelector('details form')");
        for(const [index,value] of [[0,gradual],[1,equipment]]) {
          await evaluate(`{const el=document.querySelectorAll('details form input[type=checkbox]')[${index}];if(el.checked!==${value})el.click();}`);
        }
        await click('details form button[type=submit]');
        await wait("document.querySelector('details [role=status]')?.textContent.includes('guard')");
        await screenshot('perfil-'+gradual+'-'+equipment);
      };
      const generate=async()=>{
        await go('/app/rutinas/generar-ia');
        await wait("!!document.querySelector('#ia-objective option[value]:not([disabled])')");
        assert.equal(await evaluate("document.querySelectorAll('.ia-grid select').length"),3);
        const goal=await evaluate("document.querySelector('#ia-objective option:not([disabled])').value");
        await select('#ia-objective',goal);await select('#ia-duration','90');await select('#ia-level','AVANZADO');
        await wait("!document.querySelector('.ia-actions button.primary').disabled");
        await screenshot('tres-entradas');
        await click('.ia-actions button.primary');
        await wait("!!document.querySelector('.ia-result')");
        return evaluate("({names:[...document.querySelectorAll('.ia-exercise h3')].map(e=>e.textContent),sets:[...document.querySelectorAll('.ia-exercise dl div:first-child dd')].map(e=>Number(e.textContent)),explanations:document.querySelector('.ia-motivos')?.textContent})");
      };
      const discard=async()=>{
        await textButton('^Descartar propuesta$');
        if(await evaluate("document.body.innerText.includes('¿Quieres descartar')"))
          await evaluate("[...document.querySelectorAll('button')].filter(b=>b.textContent.trim()==='Descartar propuesta').at(-1).click()");
        await wait("!!document.querySelector('#ia-objective')");
      };
      await send('Emulation.setDeviceMetricsOverride',{width:1366,height:900,deviceScaleFactor:1,mobile:false});
      await preferences(false,false);
      const base=await generate();assert.ok(base.names.length>0);assert.ok(base.sets.every(n=>n<=2));
      assert.ok(await evaluate("document.querySelectorAll('.ia-dosage').length>0"));
      assert.ok(await evaluate("document.body.innerText.includes('Empieza con un esfuerzo que puedas controlar')"));
      assert.ok(await evaluate("document.body.innerText.includes('Propuesta completa')"));
      await screenshot('rutina-base');await discard();
      await preferences(false,true);
      const equipment=await generate();assert.notDeepEqual(equipment.names,base.names);await discard();
      await preferences(true,true);
      const gradual=await generate();assert.deepEqual(gradual.names,equipment.names);assert.ok(gradual.sets.every(n=>n===2));
      assert.ok(gradual.explanations.includes('dos series'));
      await screenshot('rutina-gradual');
      await evaluate("{const e=document.querySelector('#ia-name');e.value='Rutina QA física';e.dispatchEvent(new Event('input',{bubbles:true}));}");
      await textButton('^Guardar rutina$');
      await wait("location.pathname==='/app/rutinas'");
      await wait("document.body.innerText.includes('Rutina QA física')");
      await screenshot('rutina-guardada');
      await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
      await preferences(true,true);await generate();await screenshot('rutina-movil');await discard();
      other=true;
      const history=await generate();
      assert.notDeepEqual(history.names,base.names);
      assert.ok(history.explanations.includes('trabajo muscular reciente'));
      assert.ok(await evaluate("document.body.innerText.includes('configuration') || document.body.innerText.includes('configuración')"),'load abstention explained');
      assert.ok(await evaluate("!document.body.innerText.includes('25 kg')"),'no unsupported numeric reference');
      await click('.ia-context summary');
      assert.ok(await evaluate("document.body.innerText.includes('Sin ajuste por este dato')"),'physical context explained');
      assert.equal(await evaluate("/Random Forest|Spring Boot|dosificacion-v2|ranking/i.test(document.querySelector('.ia-result').innerText)"),false);
      await screenshot('historial-cargas');await discard();
      other='configured';
      await generate();
      assert.ok(await evaluate("document.body.innerText.includes('25 kg (total)')"),'historical reference with convention');
      assert.ok(await evaluate("document.body.innerText.includes('Referencia del')"),'reference date');
      assert.ok(await evaluate("document.querySelector('.ia-evidencia-corporal')?.textContent.includes('ejecución comparable en 2 días')"));
      await screenshot('evidencia-corporal');await discard();
      other=false;

      await send('Emulation.setDeviceMetricsOverride',{width:1366,height:900,deviceScaleFactor:1,mobile:false});
      await preferences(false,false);
      const assess=async()=>{
        await go('/app/perfil');
        await wait("!!document.querySelector('.training-assessment summary')");
        await click('.training-assessment summary');
        await wait("!!document.querySelector('#assessment-exercise')");
      };
      const saveAssessment=async()=>{
        await click('.training-assessment button[type=submit]');
        await wait("document.querySelector('.training-assessment [role=status]')?.textContent.includes('guard')");
      };
      await assess();
      const chosen=await evaluate("[...document.querySelectorAll('#assessment-exercise option')].find(e=>e.textContent.trim()==='Press banca con barra').value");
      await select('#assessment-exercise',chosen);await click('.assessment-add button');
      await click('.assessment-avoid');await saveAssessment();await screenshot('evaluacion-exclusion');
      const avoided=await generate();assert.ok(!avoided.names.includes('Press banca con barra'));
      assert.ok(avoided.explanations.includes('prefieres evitar'));await screenshot('rutina-exclusion');await discard();
      await assess();await click('.assessment-avoid');await select('.assessment-experience','PUEDO');
      await saveAssessment();
      const familiar=await generate();assert.ok(familiar.explanations.includes('ejercicios has probado'));await discard();
      await assess();
      const device=await evaluate("document.querySelector('.assessment-device option:not([value=\"0\"])').value");
      await select('.assessment-device',device);
      await evaluate("{const el=document.querySelector('.assessment-identity');el.value='Equipo A de prueba';el.dispatchEvent(new Event('input',{bubbles:true}));}");
      await select('.assessment-fit','INCOMPATIBLE');await saveAssessment();
      const incompatible=await generate();assert.ok(!incompatible.names.includes('Press banca con barra'));
      assert.ok(incompatible.explanations.includes('incompatible'));await discard();
      await assess();await select('.assessment-device','0');await select('.assessment-experience','VARIANTE');await saveAssessment();
      const variation=await generate();assert.ok(!variation.names.includes('Press banca con barra'));
      assert.ok(variation.explanations.includes('relación verificada'));await discard();
      await assess();await click('.assessment-entry button');await saveAssessment();
      const restored=await generate();assert.deepEqual(restored.names,base.names);await discard();
      language='en';theme='dark';
      await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
      await assess();
      assert.ok(await evaluate("document.body.innerText.includes('Initial training assessment')"));
      await select('#assessment-exercise',chosen);await click('.assessment-add button');
      await select('.assessment-experience','NO_PROBADO');
      assert.equal(await evaluate("document.documentElement.dataset.theme"),'dark');
      await screenshot('evaluacion-dark-en-mobile');
      await generate();
      assert.ok(await evaluate("document.body.innerText.includes('Start at an effort you can control')"));
      await click('.ia-context summary');
      assert.ok(await evaluate("document.querySelector('.ia-context').innerText.includes('No adjustment for this detail')"));
      assert.equal(await evaluate("/Random Forest|Spring Boot|dosificacion-v2|ranking/i.test(document.querySelector('.ia-result').innerText)"),false);
      assert.equal(await evaluate("document.querySelector('.ia-dosage summary').textContent"),'Proposal details');
      await click('.ia-dosage summary');
      assert.ok(await evaluate("document.querySelector('.ia-dosage details').open"));
      await click('.ia-dosage summary');
      await screenshot('dosificacion-dark-en-mobile');

      assert.equal(await evaluate("[...document.querySelectorAll('.training-assessment input,.training-assessment select')].filter(e=>!e.labels?.length).length"),0);

      await go('/app/entrenar');
      await wait("!!document.querySelector('.set-form .segment-fields input')");
      const changeInput=async(selector,value)=>evaluate('{const el=document.querySelector('+JSON.stringify(selector)+');el.value='+JSON.stringify(value)+';el.dispatchEvent(new Event("input",{bubbles:true}));}');
      await changeInput('.set-form:first-of-type .segment-fields input[type=number]',40);
      await changeInput('.set-form:first-of-type .segment-fields label:nth-child(3) input',12);
      await click('.set-form:first-of-type .load-context summary');
      await click('.set-form:first-of-type .load-context button.secondary');
      await select('.set-form:first-of-type .load-context select','BARRA');
      await select('.set-form:first-of-type .load-context label:nth-child(2) select','TOTAL');
      await changeInput('.set-form:first-of-type .load-context label:nth-child(4) input','20 kg bar and plates');
      assert.equal(await evaluate("[...document.querySelectorAll('.load-context input,.load-context select')].filter(e=>!e.labels?.length).length"),0);
      await changeInput('.set-form:first-of-type .rir-input',0);
      await screenshot('registro-carga-dark-en-mobile');
      await click('.set-form:first-of-type button[type=submit]');
      await wait("!!document.querySelector('.set-form.completed')");
      await go('/app/entrenar');
      await wait("!!document.querySelector('.set-form.completed .load-context summary')");
      await click('.set-form.completed .load-context summary');
      assert.equal(await evaluate("document.querySelector('.set-form.completed .load-context label:nth-child(4) input').value"),'20 kg bar and plates');

      assert.equal(await evaluate("document.querySelector('.set-form.completed .rir-input').value"),'0');
      await screenshot('rir-cero-persistido-en');
      await click('.set-form.completed .edit-set');
      await changeInput('.set-form:first-of-type .rir-input','');
      await click('.set-form:first-of-type button[type=submit]');
      await wait("!!document.querySelector('.set-form.completed')");
      await go('/app/entrenar');await wait("!!document.querySelector('.set-form.completed .rir-input')");
      assert.equal(await evaluate("document.querySelector('.set-form.completed .rir-input').value"),'');
      await screenshot('rir-desconocido-persistido-en');

      other='recovery'; language='es'; theme='light';
      await send('Emulation.setDeviceMetricsOverride',{width:1366,height:900,deviceScaleFactor:1,mobile:false});
      await go('/app/entrenar');
      await wait("!!document.querySelector('.set-form.completed')");
      await textButton('^Finalizar entrenamiento$');
      await wait("!!document.querySelector('[role=group] button.primary')");
      await click('[role=group] button.primary');
      await wait("!!document.querySelector('.notification-badge') && document.querySelector('.notification-badge').textContent==='1'");
      await go('/app/notificaciones');
      await wait("[...document.querySelectorAll('.notification-item.unread')].some(item => item.textContent.includes('¡Recuerda recuperarte!'))");
      await screenshot('recordatorio-recuperacion-es');
      language='en'; theme='dark';
      await send('Emulation.setDeviceMetricsOverride',{width:390,height:844,deviceScaleFactor:1,mobile:true});
      await go('/app/notificaciones');
      await wait("[...document.querySelectorAll('.notification-item.unread')].some(item => item.textContent.includes('Remember to recover!'))");
      await wait("document.querySelector('.recovery-preference')?.getAttribute('aria-checked')==='true'");
      await screenshot('recordatorio-recuperacion-en-dark');
      await click('.recovery-preference');
      await wait("document.querySelector('.recovery-preference')?.getAttribute('aria-checked')==='false'");
      await evaluate("[...document.querySelectorAll('.notification-item.unread')].find(item => item.textContent.includes('Remember to recover!')).querySelector('.text-button').click()");
      await wait("[...document.querySelectorAll('.notification-item:not(.unread)')].some(item => item.textContent.includes('Remember to recover!'))");
      if (await evaluate("!!document.querySelector('.notification-item.unread')")) await textButton('^Mark all as read$');
      await wait("!document.querySelector('.notification-item.unread') && !document.querySelector('.notification-badge')");
      await go('/app/notificaciones');
      await wait("document.querySelector('.recovery-preference')?.getAttribute('aria-checked')==='false' && !!document.querySelector('.notification-item:not(.unread)')");
      await screenshot('recordatorio-leido-preferencia-desactivada');

      await go('/app/progreso');
      await wait("Array.from(document.querySelectorAll('summary')).some(e => e.textContent.includes('Week in progress'))");
      await evaluate("Array.from(document.querySelectorAll('details')).filter(e => /Week in progress|Month in progress/.test(e.firstElementChild.textContent)).forEach(e => { e.open = true })");
      assert.equal(await evaluate('document.documentElement.scrollWidth > innerWidth'),false,'Progress mobile overflow');
      await screenshot('progreso-periodos-en-dark-mobile');

      other=false; language='es'; theme='light';
      await send('Emulation.setDeviceMetricsOverride',{width:1366,height:900,deviceScaleFactor:1,mobile:false});
      await go('/app/progreso');
      await wait("Array.from(document.querySelectorAll('summary')).some(e => e.textContent.includes('Semanas cerradas'))");
      await evaluate("Array.from(document.querySelectorAll('details')).filter(e => /Semanas cerradas|Meses cerrados/.test(e.firstElementChild.textContent)).forEach(e => { e.open = true })");
      assert.equal(await evaluate('document.documentElement.scrollWidth > innerWidth'),false,'Progress desktop overflow');
      await screenshot('progreso-periodos-es-light-desktop');
      await go('/app/rutinas');
      await wait("document.querySelectorAll('.week-grid select').length===7");
      await evaluate(`{const select = document.querySelectorAll('.week-grid select')[(new Date().getDay() + 6) % 7];
        select.value = [...select.options].find(option => option.textContent.trim() === 'Rutina QA física').value;
        select.dispatchEvent(new Event('change', { bubbles: true }));}`);
      await textButton('^Guardar plan$');
      await wait("document.body.innerText.includes('Cambios guardados')");
      await go('/app');
      const routineOnDashboard = "document.querySelector('.today-panel')?.innerText.includes('Rutina QA física')";
      await wait(routineOnDashboard);
      await send('Page.reload');
      await wait(routineOnDashboard);
      await screenshot('entrenamiento-hoy-rutina-ia');

      fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({base,equipment,gradual,history,avoided,familiar,incompatible,variation,restored,checks:['tres entradas','perfil','equipos','inicio gradual','explicaciones','editar nombre','guardar','descartar','390px','referencia con procedencia','captura y recarga de configuración','recuperación bilingüe, contador, lectura y preferencia']},null,2));
      console.log('PASS: real Chrome + Spring + PostgreSQL + FastAPI; authentication uses test JWT bootstrap.');
      if (process.env.FITTRACK_ANDROID_SERIAL) {
        await require('./android-local-smoke.cjs')(runtime.login);
      }

    } finally { socket?.close(); chrome.kill(); }
}
server.listen(webPort,'127.0.0.1',()=>run().catch(error=>{console.error(error);process.exitCode=1;}).finally(()=>server.close()));
