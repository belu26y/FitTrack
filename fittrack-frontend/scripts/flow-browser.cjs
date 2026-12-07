const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawn } = require('node:child_process');
const root = path.resolve('fittrack-frontend/dist');
const output = path.resolve('evidencias/validacion-web-etapa2');
const runtime = JSON.parse(fs.readFileSync(path.join(output, 'runtime.json'), 'utf8'));
// Authentication bootstrap uses a real test JWT. Every domain request reaches the real HTTP backend.
const inject = `<script>
const credentials=${JSON.stringify(runtime)};
const params=new URL(location.href).searchParams;
localStorage.setItem('fittrack.theme',params.get('theme')||'light');localStorage.setItem('fittrack.locale',params.get('locale')||'es');sessionStorage.setItem('fittrack.refresh','BROWSER-QA-ONLY');
if(params.has('case'))sessionStorage.setItem('fittrack.testCase',params.get('case'));
const identity=params.has('other')?credentials.other:credentials.cuentas[sessionStorage.getItem('fittrack.testCase')];
const originalFetch=window.fetch.bind(window);
window.fetch=async(url,options={})=>{const u=new URL(url,location.href);if(u.pathname.endsWith('/token/refresh'))return new Response(JSON.stringify(identity),{headers:{'Content-Type':'application/json'}});if(u.pathname.startsWith('/api/')){const result=await originalFetch('http://127.0.0.1:18080'+u.pathname+u.search,options);if(u.pathname==='/api/v1/sesiones'&&options.method==='POST'&&result.ok)window.__qaSession=(await result.clone().json()).id;return result;}return originalFetch(url,options);};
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
const results = [];
async function run() {
  for (const [name, width, height, theme, locale] of [['desktop-light', 1366, 768, 'light', 'es'], ['desktop-dark', 1440, 900, 'dark', 'en'], ['desktop-system', 1920, 1080, 'system', 'es'], ['mobile-light', 390, 844, 'light', 'en'], ['mobile-dark', 390, 844, 'dark', 'es'], ['mobile-system', 390, 844, 'system', 'es']]) {
    const primary = runtime.cuentas[name];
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
      const attach = async (file, selector = '#exercise-file') => {
        const doc=await send('DOM.getDocument');const node=await send('DOM.querySelector',{nodeId:doc.root.nodeId,selector});
        await send('DOM.setFileInputFiles',{nodeId:node.nodeId,files:[path.join(output,file)]});
      };
      const checkImage = async selector => {
        await wait(`{const i=document.querySelector(${JSON.stringify(selector)});!!i&&i.complete&&i.naturalWidth>0}`);
        const geometry=await evaluate(`{const i=document.querySelector(${JSON.stringify(selector)}),r=i.getBoundingClientRect(),c=getComputedStyle(i);({width:r.width,height:r.height,naturalWidth:i.naturalWidth,naturalHeight:i.naturalHeight,fit:c.objectFit,left:r.left,right:r.right})}`);
        if(Math.abs(geometry.width/geometry.height-geometry.naturalWidth/geometry.naturalHeight)>0.02||geometry.fit!=='contain'||geometry.right>width||geometry.left<0||geometry.width>560||geometry.height>420)throw Error('Distorted or cropped image '+JSON.stringify(geometry));
        results.push({name,stage:'image-geometry',selector,...geometry});
      };
      const shot = async (stage,publicPage=false) => {
        const r = await evaluate(`({width:innerWidth,overflow:document.documentElement.scrollWidth>innerWidth,unlabelled:[...document.querySelectorAll('input,select,textarea')].filter(e=>!e.labels?.length).length,links:[...document.querySelectorAll('.app-links a')].filter(a=>a.getBoundingClientRect().width>0).map(a=>a.textContent),theme:document.documentElement.dataset.theme,pathname:location.pathname,active:[...document.querySelectorAll('.app-links a[aria-current=page]')].map(a=>({href:a.getAttribute('href'),selected:a.classList.contains('active')})),sidebar:(()=>{const n=document.querySelector('.app-sidebar');if(!n)return null;const r=n.getBoundingClientRect();return {position:getComputedStyle(n).position,top:r.top,bottom:r.bottom,left:r.left,width:r.width,brand:!!n.querySelector('.sidebar-brand img')};})()})`);
        if (await evaluate("document.body.innerText.includes('NaN')")) throw Error('Invalid elapsed time');
        if (r.overflow || r.unlabelled || r.links.length !== (publicPage ? 0 : width < 901 ? 5 : 7)) throw Error(stage + ': ' + JSON.stringify(r));
        if(!publicPage) {
          const match=r.pathname.match(/^\/app\/(rutinas|ejercicios|entrenar|entrenamientos|progreso|notificaciones|perfil)(?:\/|$)/);
          const expected=match?'/app/'+(match[1]==='entrenamientos'?'entrenar':match[1]):'/app';
          if(r.active.length!==1||r.active[0].href!==expected||!r.active[0].selected)throw Error('Active destination mismatch '+JSON.stringify(r));
          if(width>900&&(!r.sidebar?.brand||r.sidebar.position!=='fixed'||r.sidebar.top!==0||r.sidebar.bottom!==height||r.sidebar.left!==0||r.sidebar.width!==240))throw Error('Missing desktop sidebar '+JSON.stringify(r));
          if(width<=900&&r.sidebar?.position==='fixed')throw Error('Desktop sidebar applied to mobile');
        } else if(r.sidebar)throw Error('Public route contains sidebar');
        results.push({ name, stage, ...r });
        await evaluate('window.scrollTo(0,0)');
        const metric = await send('Page.getLayoutMetrics');
        const result = await send('Page.captureScreenshot', { format: 'png', captureBeyondViewport: true, clip: { x: 0, y: 0, width, height: Math.min(5000, metric.cssContentSize.height), scale: 1 } });
        fs.writeFileSync(path.join(output, `${name}-${stage}.png`), Buffer.from(result.data, 'base64'));
      };
      await send('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 650 });
      await send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: 'dark' }] });
      await send('Page.enable');
      await send('Page.navigate', { url: `http://127.0.0.1:18081/app?theme=${theme}&locale=${locale}&case=${name}` });
      await wait("!!document.querySelector('.today-panel h3')"); await shot('home');
      await click('.preferences-trigger'); await wait("!!document.querySelector('.preferences-popover')");
      const preferences = await evaluate("{const r=document.querySelector('.preferences-popover').getBoundingClientRect();({top:r.top,left:r.left,bottom:r.bottom,right:r.right,controls:document.querySelectorAll('.preferences-popover button').length})}");
      if (preferences.top < 0 || preferences.left < 0 || preferences.bottom > height || preferences.right > width || preferences.controls !== 5) throw Error('Clipped preferences '+JSON.stringify(preferences));
      await shot('preferences');
      // Switch language twice and themes through the actual teleported panel, then restore this case.
      await evaluate("document.querySelectorAll('.preferences-popover fieldset:first-of-type button')[0].click()");
      await evaluate("document.querySelectorAll('.preferences-popover fieldset:first-of-type button')[1].click()");
      await wait("document.querySelectorAll('.preferences-popover fieldset:first-of-type button')[1].getAttribute('aria-pressed')==='true'");
      await evaluate(`document.querySelectorAll('.preferences-popover fieldset:first-of-type button')[${locale === 'es' ? 0 : 1}].click()`);
      for (let i=0;i<3;i++) { await evaluate(`document.querySelectorAll('.preferences-popover fieldset:last-of-type button')[${i}].click()`); await wait(`document.querySelectorAll('.preferences-popover fieldset:last-of-type button')[${i}].getAttribute('aria-pressed')==='true'`); }
      await evaluate(`document.querySelectorAll('.preferences-popover fieldset:last-of-type button')[${['light','dark','system'].indexOf(theme)}].click()`);
      await send('Input.dispatchKeyEvent',{type:'keyDown',key:'Escape',code:'Escape',windowsVirtualKeyCode:27});await wait("!document.querySelector('.preferences-popover')");
      if (!await evaluate("document.activeElement.classList.contains('preferences-trigger')")) throw Error('Preferences focus not restored');
      await click('.app-links a[href="/app/rutinas"]'); await wait("document.querySelectorAll('.week-grid select').length===7"); await shot('routines');
      await click('a[href="/app/rutinas/nueva"]'); await wait("!!document.querySelector('.routine-form .goal-choice input')");
      await click('.routine-form .goal-choice input');
      await evaluate(`document.querySelector('#routine-name').value=${JSON.stringify('QA ' + name)};document.querySelector('#routine-name').dispatchEvent(new Event('input',{bubbles:true}));`);
      await textButton('^Agregar ejercicio$|^Add exercise$'); await wait("document.querySelectorAll('.picker-results button').length>=2");
      await evaluate("document.querySelectorAll('.picker-results button')[0].click();document.querySelectorAll('.picker-results button')[1].click();");
      for (let d = 0; d < 7; d++) await evaluate(`document.querySelectorAll('.routine-form > fieldset:last-of-type .goal-choice input')[${d}].click()`);
      if (width>900) {
        await evaluate('window.scrollTo(0,document.body.scrollHeight)');
        const nav=await evaluate("{const r=document.querySelector('.app-nav').getBoundingClientRect();({top:r.top,bottom:r.bottom,position:getComputedStyle(document.querySelector('.app-nav')).position})}");
        if(nav.top!==0 || nav.bottom!==height || nav.position!=='fixed')throw Error('Sidebar lost on scroll');
        await click('.preferences-trigger');await wait("!!document.querySelector('.preferences-popover')");
        const panel=await evaluate("{const r=document.querySelector('.preferences-popover').getBoundingClientRect();({top:r.top,bottom:r.bottom})}");if(panel.top<0||panel.bottom>height)throw Error('Preferences clipped after scroll');
        await click('.preferences-trigger');
      }
      if(!await evaluate("!!document.querySelector('.picker-results .exercise-icon')"))throw Error('Missing picker icons');
      await shot('create'); await evaluate("document.querySelector('.routine-form').requestSubmit()");
      await wait("location.pathname==='/app/rutinas'&&!!document.querySelector('.exercise-grid article a')");
      const routinePath = await evaluate("document.querySelector('.exercise-grid article a').getAttribute('href')");
      await click('.exercise-grid article a'); await wait("!!document.querySelector('.routine-exercise')");
      await evaluate("document.querySelectorAll('.routine-exercise')[1].querySelector('button').click()");
      await shot('edit'); await evaluate("document.querySelector('.routine-form').requestSubmit()"); await wait("location.pathname==='/app/rutinas'&&!!document.querySelector('.week-grid')");
      await click('.app-links a[href="/app"]'); await wait("document.querySelector('.today-panel')?.textContent.includes('QA ')"); await shot('today');
      await click('.app-links a[href="/app/entrenar"]'); await wait("!!document.querySelector('.flow-panel button.primary')");await shot('train-route');await send('Page.reload');await wait("!!document.querySelector('.flow-panel button.primary')");await shot('train-refresh'); await click('.flow-panel button.primary');
      await wait("!!document.querySelector('.finish-dialog[open] .primary')"); await click('.finish-dialog[open] .primary');
      await wait("!!document.querySelector('.set-form')");
      if (await evaluate("!!document.querySelector('[role=timer]')")) throw Error('Unexpected web rest timer');
      await shot('workout');
      await evaluate("document.querySelector('.set-form').requestSubmit()");
      await wait("document.querySelector('[role=alert]')?.textContent.match(/Completa los campos|Complete the fields/)");
      await shot('campos-obligatorios');
      await evaluate("{const f=document.querySelector('.set-form');const [carga,reps]=f.querySelector('.segment-fields').querySelectorAll('input');carga.value='0';carga.dispatchEvent(new Event('input',{bubbles:true}));reps.value='51';reps.dispatchEvent(new Event('input',{bubbles:true}));f.requestSubmit();}");
      await wait("document.querySelector('[role=alert]')?.textContent.match(/entre 1 y 50|between 1 and 50/)");
      await shot('repeticiones-invalidas');
      await click('.add-set'); await wait("document.querySelectorAll('.set-form').length===4");
      await shot('quitar-serie');
      await evaluate("document.querySelector('.set-form:last-of-type .remove-set').click()");
      await wait("document.querySelectorAll('.set-form').length===3&&!document.querySelector('.finish-dialog[open]')");
      await click('.add-set'); await wait("document.querySelectorAll('.set-form').length===4");
      for (let d = 0; d < 2; d++) await evaluate("[...document.querySelector('.set-form').querySelectorAll('button')].find(b=>b.textContent.includes('+ Dropset')).click()");
      await evaluate("{const f=document.querySelector('.set-form');const fields=f.querySelectorAll('.segment-fields');for(let i=0;i<fields.length;i++){const inputs=fields[i].querySelectorAll('input');inputs[0].value=String([8,6,3][i]);inputs[0].dispatchEvent(new Event('input',{bubbles:true}));inputs[1].value=String([10,8,5][i]);inputs[1].dispatchEvent(new Event('input',{bubbles:true}));}f.requestSubmit();}");
      await wait("document.querySelector('.set-form').classList.contains('completed')"); await shot('drops');
      await click('.set-form .edit-set'); await evaluate("{const f=document.querySelector('.set-form');const input=f.querySelector('input');input.value='9';input.dispatchEvent(new Event('input',{bubbles:true}));f.requestSubmit();}");
      await wait("document.querySelector('.set-form').classList.contains('completed')");
      await click('.set-form .remove-set');
      await wait("!!document.querySelector('.finish-dialog[open]')");
      await shot('confirmacion-quitar-serie');
      await click('.finish-dialog[open] .secondary.finish-dismiss');
      await click('.defer-workout'); await wait("!!document.querySelector('.finish-dialog[open] .primary')"); await click('.finish-dialog[open] .primary'); await wait("location.pathname.endsWith('/pendiente')&&!!document.querySelector('.session-summary')"); await shot('pending-summary');
      await send('Page.navigate', { url: `http://127.0.0.1:18081/app/entrenar?theme=${theme}&locale=${locale}` });
      await wait("location.pathname.endsWith('/pendiente')&&!!document.querySelector('.session-summary')");await click('a[href$="/completar"]');
      await wait("document.querySelectorAll('.drop-segment').length===2&&document.querySelectorAll('.set-form').length===4");await shot('pending-reload');
      const count = await evaluate("document.querySelectorAll('.workout-order button').length");
      for (let i = 0; i < count; i++) {
        await evaluate(`document.querySelectorAll('.workout-order button')[${i}].click()`);
        const sets = await evaluate("document.querySelectorAll('.set-form').length");
        for (let n = 0; n < sets; n++) {
          if (await evaluate(`document.querySelectorAll('.set-form')[${n}].classList.contains('completed')`)) continue;
          const before = await evaluate("document.querySelector('progress').value");
          await evaluate(`{const f=document.querySelectorAll('.set-form')[${n}];const weight=f.querySelector('input');weight.value='20';weight.dispatchEvent(new Event('input',{bubbles:true}));const reps=f.querySelectorAll('input')[1];reps.value='8';reps.dispatchEvent(new Event('input',{bubbles:true}));f.requestSubmit();}`);
          await wait(`document.querySelector('progress').value===${before + 1}`);
        }
      }
      await shot('sets');
      const sessionId = (await (await fetch('http://127.0.0.1:18080/api/v1/sesiones/actual', { headers: { Authorization: 'Bearer ' + primary.accessToken } })).json()).id;
      await wait("!!document.querySelector('.finish-dialog[open]')");
      await shot('felicitacion');
      await click('.finish-dialog[open] .finish-actions .secondary');
      await wait("!document.querySelector('.finish-dialog[open]')");
      await textButton('^Finalizar entrenamiento$|^Finish workout$'); await textButton('^Guardar rutina$|^Save workout$');
      await wait("location.pathname.endsWith('/resumen')&&!!document.querySelector('.summary-sets')&&!document.querySelector('.set-form')"); await shot('completed');
      const r = await (await fetch(`http://127.0.0.1:18080/api/v1/rutinas/${routinePath.split('/').pop()}`, { headers: { Authorization: 'Bearer ' + primary.accessToken } })).json();
      if (r.ejercicios.length !== 2 || r.ejercicios.some(e => e.series !== 3)) throw Error('Workout changed template');
      await click('.app-links a[href="/app/entrenar"]'); await wait("!!document.querySelector('.workout-complete')"); await shot('rutina-completa');
      await click('.app-links a[href="/app"]'); await wait("document.querySelector('.workout-streak')?.textContent.includes('1')"); await shot('racha');
      await click('.app-links a[href="/app/rutinas"]'); await wait("!!document.querySelector('.week-grid select:disabled')"); await shot('jornada-bloqueada');
      await click('.app-links a[href="/app/progreso"]'); await wait("!!document.querySelector('.metric-chart canvas')");
      await textButton('^Todo el tiempo$|^All time$'); await wait("!!document.querySelector('.history-list a')"); await shot('progress');
      await evaluate("{const select=document.querySelector('#load-exercise');if(select.options.length>1){select.value=select.options[1].value;select.dispatchEvent(new Event('change',{bubbles:true}));}}");
      await wait("!!document.querySelector('.metric-chart canvas')"); await shot('dashboards');
      await click('.history-list a');await wait("!!document.querySelector('.session-summary')&&!document.querySelector('.set-form')");await shot('history-summary');
      if(width<901)await click('.mobile-shortcuts a[href="/app/notificaciones"]');else await click('.app-links a[href="/app/notificaciones"]');
      const notice = title => `[...document.querySelectorAll('.notification-item')].find(n=>n.querySelector('.notice-card strong')?.textContent.trim()===${JSON.stringify(title)})`;
      await wait(`!!(${notice('Aviso QA')})&&!!(${notice('Segundo aviso QA')})`);
      if(await evaluate(`!!(${notice('Aviso privado QA')})`))throw Error('Notification ownership leaked');await shot('notifications');
      for(const [kind, stage] of [['positive','notificacion-progreso'],['warning','notificacion-estancamiento'],['neutral','notificacion-informativa']]) {
        const selector = `.notification-item.${kind} .notice-card`;
        await wait(`!!document.querySelector(${JSON.stringify(selector)})`);
        await click(selector);
        await wait("!!document.querySelector('.notification-item dialog[open]')");
        await shot(stage);
        await click('.notification-item dialog[open] .secondary');
      }
      if(name==='desktop-light') {
        await evaluate(`(${notice('Aviso QA')}).querySelector('button').click()`);
        await wait(`!(${notice('Aviso QA')}).classList.contains('unread')&&(${notice('Segundo aviso QA')}).classList.contains('unread')`);
        await click('.notification-item dialog[open] header button');
        await textButton('^Marcar todas como leídas$|^Mark all as read$');await wait("!document.querySelector('.notification-badge')&&document.querySelectorAll('.notification-item.unread').length===0");await shot('notifications-read');
      }
      await click('.app-links a[href="/app/rutinas"]');await wait("!!document.querySelector('a[href=\"/app/rutinas/generar-ia\"]')");
      await click('a[href="/app/rutinas/generar-ia"]');await wait("document.body.innerText.includes('orientativ')||document.body.innerText.includes('suggested routine')");await shot('ia-context');
      await click(width<901 ? '.mobile-shortcuts a[href="/app/ejercicios"]' : '.app-links a[href="/app/ejercicios"]');
      await wait("!!document.querySelector('#exercise-search')");await shot('exercises');
      await evaluate("{const input=document.querySelector('#exercise-search');input.value='zzzz_no_results';input.dispatchEvent(new Event('input',{bubbles:true}));}");await wait("!document.querySelector('.exercise-card')&&!document.querySelector('[aria-busy=true]')");
      await evaluate("{const input=document.querySelector('#exercise-search');input.value='';input.dispatchEvent(new Event('input',{bubbles:true}));}");await wait("!!document.querySelector('.exercise-card')");
      await click('a[href="/app/ejercicios/nuevo"]');await wait("!!document.querySelector('#exercise-file')");
      await evaluate(`{const input=document.querySelector('#exercise-nombre');input.value=${JSON.stringify('Imagen QA ' + name)};input.dispatchEvent(new Event('input',{bubbles:true}));document.querySelector('#exercise-principales input').click();document.querySelector('#exercise-equipamientos input').click();document.querySelector('input[type=radio][value=MANCUERNAS]').click();}`);
      await click('.tech-resources summary');await textButton('^Añadir referencia técnica$|^Add technical reference$');
      await evaluate("{const d=document.querySelector('.tech-resources');d.open=true;const type=document.querySelector('#media-type-0');type.value='VIDEO';type.dispatchEvent(new Event('change',{bubbles:true}));const url=document.querySelector('#media-url-0');url.value='https://example.test/tecnica';url.dispatchEvent(new Event('input',{bubbles:true}));}");
      await attach('upload-horizontal.png');await checkImage('.upload-preview');
      await wait("!!document.querySelector('.upload-preview')");await shot('upload-preview');await evaluate("document.querySelector('.exercise-form').requestSubmit()");
      await wait("!!document.querySelector('.exercise-detail-media img[src^=\"blob:\"]')");await checkImage('.exercise-detail-media img');await shot('uploaded-image');if(!await evaluate("document.querySelector('.exercise-detail .exercise-icon').getAttribute('aria-label').match(/Mancuernas|Dumbbells/)"))throw Error('Selected icon lost');
      const imagePath=await evaluate("location.pathname.replace('/app','/api/v1')");const detail=await(await fetch('http://127.0.0.1:18080'+imagePath,{headers:{Authorization:'Bearer '+primary.accessToken}})).json();
      const privateImage=await fetch('http://127.0.0.1:18080'+detail.multimedia.find(m=>m.recursoUrl.startsWith('/api/v1/')).recursoUrl,{headers:{Authorization:'Bearer '+runtime.other.accessToken}});if(privateImage.status!==404)throw Error('Private image ownership leaked');
      if(!detail.multimedia.some(m=>m.tipo==='VIDEO'))throw Error('VIDEO reference not persisted');
      await click('.tech-resources summary');if(!await evaluate(`!!document.querySelector('.tech-resources a[target=_blank][rel="noopener noreferrer"]')&&!document.querySelector('iframe,video,embed')`))throw Error('Unsafe VIDEO presentation');await shot('video-reference');
      for(const shape of ['vertical','square']) {
        await textButton('^Editar ejercicio$|^Edit exercise$');await wait("!!document.querySelector('#exercise-file')");await attach('upload-'+shape+'.png');await checkImage('.upload-preview');await shot('preview-'+shape);
        await evaluate("document.querySelector('.exercise-form').requestSubmit()");await wait(`!!document.querySelector('.exercise-detail-media img[src^="blob:"]')`);await checkImage('.exercise-detail-media img');await shot('detail-'+shape);
      }
      await evaluate("document.querySelector('.exercise-detail-media img').dispatchEvent(new Event('error'))");
      if(!await evaluate("getComputedStyle(document.querySelector('.exercise-detail-visual .exercise-icon')).visibility==='visible'"))throw Error('Image failure hides icon fallback');await shot('image-fallback');
      await click('.app-links a[href="/app/perfil"]');await wait("!!document.querySelector('#profile-nombre')");await shot('profile');
      await attach('upload-square.png','.profile-photo input[type="file"]');
      await wait("!!document.querySelector('.profile-photo img')"); await textButton('^Guardar foto$|^Save photo$');
      await wait("!!document.querySelector('.profile-photo img') && !document.querySelector('.profile-photo .primary')");
      await shot('foto-perfil');
      await click('.app-links a[href="/app"]');
      await wait("!!document.querySelector('.greeting-photo img') && !!document.querySelector('.workout-streak')");
      await shot('foto-junto-al-saludo');
      const denied = await fetch(`http://127.0.0.1:18080/api/v1/sesiones/${sessionId}`, { headers: { Authorization: 'Bearer ' + runtime.other.accessToken } });
      if (denied.status !== 404) throw Error('Session ownership leaked');
      await send('Page.navigate', { url: `http://127.0.0.1:18081/app/progreso/sesiones/${sessionId}?other=1&theme=${theme}&locale=${locale}` });
      await wait("!!document.querySelector('[role=alert]')"); if (await evaluate("!!document.querySelector('.set-form')")) throw Error('Private session rendered'); await shot('isolation');
      await send('Page.navigate',{url:`http://127.0.0.1:18081/app/rutinas/generar-ia?other=1&theme=${theme}&locale=${locale}`});
      await wait("!!document.querySelector('.ia-notice [role=status]') && !!document.querySelector('.ia-notice a[href$=perfil]')");await shot('ia-profile-required');
      await send('Page.navigate',{url:`http://127.0.0.1:18081/app/notificaciones?other=1&theme=${theme}&locale=${locale}`});await wait("document.querySelectorAll('.notification-item').length===1");
      if(await evaluate("document.body.innerText.includes('Segundo aviso QA')"))throw Error('Private notifications rendered');await shot('notifications-isolation');
      await send('Page.navigate',{url:`http://127.0.0.1:18081/app/entrenar?other=1&theme=${theme}&locale=${locale}`});await wait(`!!document.querySelector('.flow-panel a[href="/app/rutinas"]')`);await shot('train-other-direct');
      await send('Page.reload');await wait(`!!document.querySelector('.flow-panel a[href="/app/rutinas"]')`);await shot('train-other-refresh');
      await textButton('^Cerrar sesión$|^Sign out$');await wait("location.pathname==='/login'&&!document.querySelector('.app-sidebar')");await shot('logout',true);
      console.log(name + ': real HTTP + PostgreSQL create/edit/plan/train/sets/finish/progress/isolation OK');
    } finally { socket?.close(); chrome.kill(); }
  }
  fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify(results, null, 2));
}
server.listen(18081, '127.0.0.1', () => { run().catch(error => { console.error(error); process.exitCode = 1; }).finally(() => server.close()); });
