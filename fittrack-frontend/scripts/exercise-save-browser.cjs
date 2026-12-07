const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawn } = require('node:child_process');
const root = path.resolve('fittrack-frontend/dist');
const output = path.resolve('evidencias/guardar');
const runtime = JSON.parse(fs.readFileSync(path.join(output, 'runtime.json'), 'utf8'));
// Authentication bootstrap uses a real test JWT. Every domain request reaches the real HTTP backend.
const inject = `<script>
const credentials=${JSON.stringify(runtime)};
const params=new URL(location.href).searchParams;
localStorage.setItem('fittrack.theme',params.get('theme')||'light');localStorage.setItem('fittrack.locale',params.get('locale')||'es');sessionStorage.setItem('fittrack.refresh','BROWSER-QA-ONLY');
const identity=params.has('other')?credentials.other:credentials.primary;
window.__saveRequests=[];const originalFetch=window.fetch.bind(window);
window.fetch=async(url,options={})=>{const u=new URL(url,location.href);if(u.pathname.endsWith('/token/refresh'))return new Response(JSON.stringify(identity),{headers:{'Content-Type':'application/json'}});if(u.pathname.startsWith('/api/')){const result=await originalFetch('http://127.0.0.1:18082'+u.pathname+u.search,options);if(u.pathname.includes('/ejercicios')&&!u.pathname.includes('/imagenes/')){let body;try{body=await result.clone().json()}catch{}window.__saveRequests.push({path:u.pathname,method:options.method||'GET',status:result.status,response:body});}if(u.pathname==='/api/v1/sesiones'&&options.method==='POST'&&result.ok)window.__qaSession=(await result.clone().json()).id;return result;}return originalFetch(url,options);};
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
  const width=1366,height=768;
    const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'fittrack-flow-'));
    const chrome = spawn(process.env.FITTRACK_CHROME || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', ['--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check', `--window-size=${width},${height}`, '--user-data-dir=' + profile, '--remote-debugging-port=0', '--remote-debugging-address=127.0.0.1'], { windowsHide: true, stdio: 'ignore' });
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
      const evaluate = async expression => { const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true }); if (r.exceptionDetails) throw Error(r.exceptionDetails.exception?.description||r.exceptionDetails.text); return r.result.value; };
      const wait = async expression => { for (let i = 0; i < 120; i++) { if (await evaluate(expression)) return; await pause(50); } throw Error('Timeout: ' + expression + ' DOM: ' + (await evaluate('document.body.innerText')).slice(-1800)); };

      const consoleErrors=[];
      socket.addEventListener('message',event=>{const m=JSON.parse(event.data);if(m.method==='Runtime.exceptionThrown')consoleErrors.push(m.params.exceptionDetails.text);if(m.method==='Runtime.consoleAPICalled'&&m.params.type==='error')consoleErrors.push(m.params.args.map(a=>a.value||a.description).join(' '));});
      await send('Runtime.enable');await send('Page.enable');
      await send('Emulation.setDeviceMetricsOverride',{width,height,deviceScaleFactor:1,mobile:false});
      const pointer=async selector=>{
        const query=JSON.stringify(selector);
        const target=`const element=document.querySelector(${query}),r=element.getBoundingClientRect(),x=r.x+r.width/2,y=r.y+r.height/2;`;
        await wait(`{document.querySelector(${query}).scrollIntoView({block:'center',inline:'center',behavior:'instant'}); ${target} element.contains(document.elementFromPoint(x,y))}`).catch(async error => {
          const position = await evaluate(`{${target} ({x,y,width:innerWidth,height:innerHeight,hit:document.elementFromPoint(x,y)?.outerHTML.slice(0,180)})}`);
          throw Error(JSON.stringify(position), { cause: error });
        });
        const box=await evaluate(`{${target} ({x,y})}`);
        await send('Input.dispatchMouseEvent',{type:'mousePressed',...box,button:'left',clickCount:1});
        await send('Input.dispatchMouseEvent',{type:'mouseReleased',...box,button:'left',clickCount:1});
      };
      const selectRequired=async()=>{
        await wait("!!document.querySelector('#exercise-principales input')&&!!document.querySelector('#exercise-equipamientos input')");
        for(const selector of ['#exercise-principales input','#exercise-equipamientos input']){
          await pointer(selector);
          await wait(`document.querySelector(${JSON.stringify(selector)}).checked`);
        }
      };
      const submit=async()=>{
        await wait("!!document.querySelector('.exercise-form button[type=submit]:not(:disabled)')");
        await evaluate("document.querySelector('.exercise-form button[type=submit]').focus()");
        await wait("document.activeElement.matches('.exercise-form button[type=submit]')");
        await send('Input.dispatchKeyEvent',{type:'keyDown',key:'Enter',code:'Enter',windowsVirtualKeyCode:13,text:'\r'});
        await send('Input.dispatchKeyEvent',{type:'keyUp',key:'Enter',code:'Enter',windowsVirtualKeyCode:13});
      };
      const screenshot=async label=>{const r=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:false});fs.writeFileSync(path.join(output,label+'.png'),Buffer.from(r.data,'base64'));};
      for(const image of [false,true]) {
        await send('Page.navigate',{url:'http://127.0.0.1:18083/app/ejercicios?locale=es'});await wait("!!document.querySelector('#exercise-search')");
        await pointer('a[href="/app/ejercicios/nuevo"]');await wait("!!document.querySelector('#exercise-nombre')");
        const label=image?'QA guardar con imagen':'QA guardar sin imagen';
        await evaluate(`{for(const [selector,value] of [['#exercise-nombre',${JSON.stringify(label)}],['#exercise-descripcion','Descripción válida'],['#exercise-instrucciones','Movimiento controlado']]){const e=document.querySelector(selector);e.value=value;e.dispatchEvent(new Event('input',{bubbles:true}));}}`);
        await selectRequired();
        if(image){const doc=await send('DOM.getDocument');const n=await send('DOM.querySelector',{nodeId:doc.root.nodeId,selector:'#exercise-file'});await send('DOM.setFileInputFiles',{nodeId:n.nodeId,files:[path.join(output,'upload.png')]});await wait("!!document.querySelector('.upload-preview')");}
        await submit();
        for(let i=0;i<100;i++){if(await evaluate(`!!document.querySelector('[role=alert]')||(location.pathname.startsWith('/app/ejercicios/')&&!location.pathname.endsWith('/nuevo')&&!!document.querySelector('.exercise-detail')&&${process.env.FITTRACK_SAVE_DIAG==='true'?'true':"!!document.querySelector('.app-toast')"})`))break;await pause(50);}
        const state=await evaluate("({path:location.pathname,form:!!document.querySelector('.exercise-form'),alert:document.querySelector('[role=alert]')?.textContent,status:document.querySelector('.app-toast')?.textContent,body:document.body.innerText.slice(-2000),requests:window.__saveRequests})");
        results.push({image,...state});await screenshot(image?'con-imagen':'sin-imagen');
        fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({results,consoleErrors},null,2));
        if(state.form)throw Error('Save stayed in form: '+JSON.stringify(state));
        if(process.env.FITTRACK_SAVE_DIAG!=='true'&&!state.status?.includes('Ejercicio guardado correctamente'))throw Error('Missing visible success feedback');
        if(image)await wait("!!document.querySelector('.exercise-detail-media img')");
        await pointer('.back-link');await wait("!!document.querySelector('#exercise-search')");
        await evaluate(`{const i=document.querySelector('#exercise-search');i.value=${JSON.stringify(label)};i.dispatchEvent(new Event('input',{bubbles:true}));}`);
        await wait(`!!document.querySelector('.exercise-card a[href="${state.path}"]')`);state.listed=true;
        fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({results,consoleErrors},null,2));
      }

      await send('Page.navigate',{url:'http://127.0.0.1:18083/app/ejercicios/nuevo?locale=es'});await wait("!!document.querySelector('#exercise-nombre')");
      await evaluate("{const i=document.querySelector('#exercise-nombre');i.value='QA guardar sin imagen';i.dispatchEvent(new Event('input',{bubbles:true}));}");await selectRequired();await submit();
      await wait("!!document.querySelector('[role=alert]')");
      const duplicate=await evaluate("{const a=document.querySelector('[role=alert]'),r=a.getBoundingClientRect();({path:location.pathname,form:!!document.querySelector('.exercise-form'),message:a.textContent,visible:r.bottom>0&&r.top<innerHeight,top:r.top,requests:window.__saveRequests})}");
      results.push({duplicate});await screenshot('duplicado');fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({results,consoleErrors},null,2));
      if(process.env.FITTRACK_SAVE_DIAG!=='true'&&!duplicate.visible)throw Error('Duplicate error is outside viewport');

      await send('Page.navigate',{url:'http://127.0.0.1:18083/app/ejercicios/nuevo?locale=es'});await wait("!!document.querySelector('#exercise-nombre')");
      await evaluate("{const i=document.querySelector('#exercise-nombre');i.value='QA guardar imagen invalida';i.dispatchEvent(new Event('input',{bubbles:true}));}");await selectRequired();
      const documentNode=await send('DOM.getDocument'),fileNode=await send('DOM.querySelector',{nodeId:documentNode.root.nodeId,selector:'#exercise-file'});await send('DOM.setFileInputFiles',{nodeId:fileNode.nodeId,files:[path.join(output,'invalid.png')]});
      await submit();await wait("!!document.querySelector('.image-recovery')");
      const partial=await evaluate("{const a=document.querySelector('[role=alert]'),r=a.getBoundingClientRect();({path:location.pathname,message:a.textContent,visible:r.bottom>0&&r.top<innerHeight,recovery:document.querySelector('.image-recovery a').getAttribute('href'),requests:window.__saveRequests})}");results.push({partial});await screenshot('imagen-rechazada');
      if(!partial.visible||!partial.message.includes('Ejercicio guardado.'))throw Error('Partial image failure not visible');
      fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({results,consoleErrors},null,2));
      await pointer('.image-recovery button');await wait(`location.pathname===${JSON.stringify(partial.recovery)}&&!!document.querySelector('.exercise-detail')&&!!document.querySelector('.app-toast')`);
      if(!await evaluate("document.querySelector('.app-toast')?.textContent.includes('Ejercicio guardado correctamente')"))throw Error('Recovery failed');
      fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({results,consoleErrors},null,2));
      if(consoleErrors.length)throw Error('Browser console errors: '+JSON.stringify(consoleErrors));
      console.log(JSON.stringify({results,consoleErrors},null,2));
    } finally {socket?.close();chrome.kill();}
}
server.listen(18083,'127.0.0.1',()=>{run().catch(error=>{console.error(error);process.exitCode=1;}).finally(()=>server.close());});
