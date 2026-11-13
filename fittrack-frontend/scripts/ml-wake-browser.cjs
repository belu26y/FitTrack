// Run from fittrack-frontend: node scripts/ml-wake-browser.cjs
// Uses Chrome's real cross-origin fetch, with no production services or credentials.
const { createServer } = require('node:http');
const { readFileSync, mkdtempSync } = require('node:fs');
const { tmpdir } = require('node:os');
const { join } = require('node:path');
const { spawn } = require('node:child_process');
const assert = require('node:assert/strict');

const source = readFileSync(join(__dirname, '../src/api/mlReadiness.ts'), 'utf8');
const options = source.match(/fetch\(wakeUrl, (\{[\s\S]*?\})\)\.catch/)[1];
let gets = 0;
const target = createServer((req, res) => {
  assert.equal(req.method, 'GET');
  assert.equal(req.headers.authorization, undefined);
  assert.equal(req.headers.cookie, undefined);
  gets++;
  res.end('OK');
});
const page = createServer((req, res) => {
  res.setHeader('Content-Type', 'text/html');
  res.end(`<body>WAIT<script>
    (async () => {
      const current = new AbortController();
      const options = ${options};
      const url = 'http://127.0.0.1:${target.address().port}/api/v1/salud';
      try {
        let rejected = false;
        try { await fetch(url, {...options, redirect: 'error'}); }
        catch (error) { rejected = error instanceof TypeError; }
        if (!rejected) throw new Error('Old configuration was not rejected');
        const response = await fetch(url, options);
        if (response.type !== 'opaque' || response.status !== 0) throw new Error('Expected opaque response');
        document.body.textContent = 'PASS';
      } catch (error) { document.body.textContent = 'FAIL: ' + error.message; }
    })();
  </script>`);
});
async function main() {
  await new Promise(resolve => target.listen(0, '127.0.0.1', resolve));
  await new Promise(resolve => page.listen(0, '127.0.0.1', resolve));
  const chrome = spawn(process.env.CHROME_PATH || 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe', [
    '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
    '--user-data-dir=' + mkdtempSync(join(tmpdir(), 'fittrack-wake-test-')),
    '--dump-dom', '--virtual-time-budget=5000', `http://127.0.0.1:${page.address().port}`,
  ], { windowsHide: true });
  let output = '';
  chrome.stdout.on('data', data => { output += data; });
  chrome.stderr.resume();
  const timeout = setTimeout(() => chrome.kill(), 20000);
  try {
    await new Promise((resolve, reject) => {
      chrome.on('error', reject);
      chrome.on('exit', code => code === 0 ? resolve() : reject(new Error('Chrome exit: ' + code)));
    });
    assert.match(output, /<body>PASS<\/body>/);
    assert.equal(gets, 1);
    console.log('PASS: Chrome rejects no-cors/error; actual wake options send one anonymous GET and return opaque.');
  } finally { clearTimeout(timeout); }
}
main().catch(error => { console.error(error.message); process.exitCode = 1; }).finally(() => {
  page.close(); target.close();
});
