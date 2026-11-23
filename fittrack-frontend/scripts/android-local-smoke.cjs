const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');

module.exports = async ({ correo, contrasena }) => {
  const adb = (...args) => execFileSync(process.env.FITTRACK_ANDROID_ADB,
    ['-s', process.env.FITTRACK_ANDROID_SERIAL, ...args], {
      encoding: 'utf8', windowsHide: true, timeout: 20000, stdio: ['ignore', 'pipe', 'pipe'],
    });
  const shell = (...args) => adb('shell', ...args);
  const dump = () => {
    shell('uiautomator', 'dump', '/sdcard/fittrack-smoke.xml');
    return shell('cat', '/sdcard/fittrack-smoke.xml');
  };
  const nodes = xml => [...xml.matchAll(/<node\b[^>]*>/g)].map(([tag]) =>
    Object.fromEntries([...tag.matchAll(/([\w-]+)="([^"]*)"/g)].map(([, key, value]) => [key, value])));
  const waitFor = async (label, find) => {
    let rows = [];
    for (let i = 0; i < 9; i++) {
      rows = nodes(dump());
      const result = find(rows);
      if (result) return result;
    }
    const labels = rows.filter(row => row.clickable === 'true' && row.password !== 'true'
      && row.class !== 'android.widget.EditText').map(row => row['content-desc'] || row.text)
      .filter(text => text && !text.includes('@') && !text.includes(correo) && !text.includes(contrasena));
    const screen = rows.map(row => (row.text || '') + ' ' + (row['content-desc'] || '')).join(' ');
    const issue = /could not connect|no pudimos conectar|conexi[oó]n/i.test(screen) ? 'connection'
      : /credentials|credenciales|incorrect|incorrectos/i.test(screen) ? 'credentials'
        : /verify your email|verifica tu correo/i.test(screen) ? 'unverified' : 'unclassified';
    throw Error('Android: missing ' + label + ' (' + issue + '; controls: ' + labels.join(' | ') + ')');
  };
  const named = (...names) => rows => rows.find(row =>
    names.some(name => [row.text, row['content-desc']].some(value => (value === name || value?.startsWith(name + '&#10;') || value?.startsWith(name + ',') || value?.startsWith(name + ' (')))));
  const tap = node => {
    const [x1, y1, x2, y2] = node.bounds.match(/\d+/g).map(Number);
    shell('input', 'tap', String(Math.round((x1 + x2) / 2)), String(Math.round((y1 + y2) / 2)));
  };
  const input = value => {
    assert.match(value, /^[A-Za-z0-9._@!-]+$/);
    try { shell('input text ' + "'" + value + "'"); }
    catch { throw Error('Android: synthetic login input failed'); }
  };
  const launch = () => {
    const result = shell('am', 'start', '-W', '-n', 'com.yara.fittrack/.MainActivity');
    assert.match(result, /Status: ok/);
  };
  launch();
  const fields = await waitFor('login fields', rows => {
    const edits = rows.filter(row => row.class === 'android.widget.EditText');
    return edits.length === 2 ? edits : null;
  });
  tap(fields[0]); input(correo);
  shell('input', 'keyevent', '4');
  const password = await waitFor('password field after keyboard closes', rows =>
    rows.find(row => row.class === 'android.widget.EditText' && row.password === 'true'));
  tap(password); input(contrasena);
  shell('input', 'keyevent', '4');
  await waitFor('synthetic credentials entered', rows =>
    rows.some(row => row.class === 'android.widget.EditText' && row.text === correo) &&
    rows.some(row => row.password === 'true' && row.text && row.text.length > 3));
  tap(await waitFor('sign in button', named('Sign in', 'Iniciar sesión', 'Entrar')));
  await waitFor('authenticated navigation', named('Sign out', 'Cerrar sesión'));
  shell('am', 'force-stop', 'com.yara.fittrack');
  launch();
  tap(await waitFor('restored progress navigation', named('Progress', 'Progreso')));
  await waitFor('weekly comparison', named('Completed weeks', 'Semanas cerradas'));
  tap(await waitFor('notifications navigation', named('Notifications', 'Notificaciones')));
  await waitFor('recovery preference', named('Recovery reminders', 'Avisos de recuperación'));
  tap(await waitFor('sign out', named('Sign out', 'Cerrar sesión')));
  await waitFor('returned login', rows => rows.find(row => row.class === 'android.widget.EditText'));
  console.log('PASS: Android real test login, session restore, progress, inbox and logout.');
};
