const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { writeFileSync } = require('node:fs');
const { join } = require('node:path');

module.exports = async ({ correo, contrasena }) => {
  const adb = (...args) => execFileSync(process.env.FITTRACK_ANDROID_ADB,
    ['-s', process.env.FITTRACK_ANDROID_SERIAL, ...args], {
      encoding: 'utf8', windowsHide: true, timeout: 20000, stdio: ['ignore', 'pipe', 'pipe'],
    });
  const shell = (...args) => adb('shell', ...args);
  const screenshot = name => {
    if (!process.env.FITTRACK_ANDROID_CAPTURES) return;
    const png = execFileSync(process.env.FITTRACK_ANDROID_ADB, [
      '-s', process.env.FITTRACK_ANDROID_SERIAL, 'exec-out', 'screencap', '-p',
    ], { windowsHide: true, timeout: 15000, maxBuffer: 8 * 1024 * 1024 });
    writeFileSync(join(process.env.FITTRACK_ANDROID_CAPTURES, name + '.png'), png);
  };
  const dump = () => {
    const result = shell('uiautomator', 'dump', '/sdcard/fittrack-smoke.xml');
    // A cold Flutter activity can briefly have no accessibility root.
    if (!result.includes('dumped to:')) return '';
    return shell('cat', '/sdcard/fittrack-smoke.xml');
  };
  const nodes = xml => [...xml.matchAll(/<node\b[^>]*>/g)].map(([tag]) =>
    Object.fromEntries([...tag.matchAll(/([\w-]+)="([^"]*)"/g)].map(([, key, value]) => [key, value])));
  const waitFor = async (label, find, attempts = 9) => {
    let rows = [];
    for (let i = 0; i < attempts; i++) {
      rows = nodes(dump());
      const result = find(rows);
      if (result) return result;
      await new Promise(resolve => setTimeout(resolve, 400));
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
    if (!/^[A-Za-z0-9._@!*+-]+$/.test(value)) throw Error('Unsupported characters in synthetic login input');
    try { shell('input text ' + "'" + value + "'"); }
    catch { throw Error('Android: synthetic login input failed'); }
  };
  const launch = () => {
    const result = shell('am', 'start', '-n', 'com.yara.fittrack/.MainActivity');
    assert.match(result, /^Starting:/m);
  };
  launch();
  await waitFor('login fields', rows => {
    const edits = rows.filter(row => row.class === 'android.widget.EditText');
    return edits.length === 2 ? edits : null;
  });
  screenshot('01-acceso');
  const editField = (password, focused = false) => rows => rows.find(row =>
    row.class === 'android.widget.EditText' && (row.password === 'true') === password &&
    (!focused || row.focused === 'true'));
  const focusField = (password) => waitFor(password ? 'password field focus' : 'email field focus', rows => {
    const focused = editField(password, true)(rows);
    if (focused) return focused;
    const field = editField(password)(rows);
    if (field) tap(field);
    return null;
  });
  await focusField(false);
  shell('input', 'keycombination', '113', '29');
  input(correo);
  await focusField(true);
  shell('input', 'keycombination', '113', '29');
  input(contrasena);
  await waitFor('synthetic credentials entered', rows =>
    rows.some(row => row.class === 'android.widget.EditText' && row.text === correo) &&
    rows.some(row => row.password === 'true' && row.text && row.text.length > 3));
  shell('input', 'keyevent', '66');
  await waitFor('authenticated navigation', named('Sign out', 'Cerrar sesión'));
  screenshot('02-inicio');
  shell('am', 'force-stop', 'com.yara.fittrack');
  launch();
  tap(await waitFor('restored progress navigation', named('Progress', 'Progreso')));
  await waitFor('daily progress', named('Recent history', 'Historial reciente'));
  assert.equal(named('Completed weeks', 'Semanas cerradas')(nodes(dump())), undefined);
  screenshot('03-progreso');
  tap(await waitFor('notifications navigation', named('Notifications', 'Notificaciones')));
  await waitFor('recovery preference', named('Recovery reminders', 'Avisos de recuperación'));
  screenshot('04-notificaciones');
  if (process.env.FITTRACK_ANDROID_AI === 'true') {
    const [width, height] = shell('wm', 'size').trim().split(/\r?\n/).at(-1).match(/\d+/g).map(Number);
    const swipe = (up) => shell('input', 'swipe', String(width >> 1),
      String(Math.round(height * (up ? .78 : .32))), String(width >> 1),
      String(Math.round(height * (up ? .32 : .78))), '450');
    const seek = (label, names, attempts) => waitFor(label, rows => {
      const match = named(...names)(rows);
      if (!match) swipe(true);
      return match;
    }, attempts);
    tap(await waitFor('routines', named('Routines', 'Rutinas')));
    tap(await seek('open AI', ['Generate routine with AI', 'Generar rutina con IA']));
    const strength = await seek('strength goal', ['Increase strength', 'Aumentar fuerza']);
    if (strength.checked !== 'true' && strength.selected !== 'true') tap(strength);
    tap(await seek('chest group', ['Chest', 'Pecho']));
    const generate = ['Generate proposal', 'Generar propuesta'];
    await seek('generate button', generate);
    tap(await waitFor('ready generator', rows => {
      const button = named(...generate)(rows);
      return button?.enabled === 'true' ? button : null;
    }, 55));
    const notice = named('Continue', 'Continuar', 'I did not train · Generate routine', 'No entrené · Generar rutina');
    await waitFor('AI proposal', rows => {
      const dialog = notice(rows);
      if (dialog) tap(dialog);
      const proposal = named('Your suggested routine', 'Propuesta generada')(rows);
      if (!dialog && !proposal) swipe(false);
      return proposal;
    }, 45);
    screenshot('05-propuesta-ia');
    const qaName = process.env.FITTRACK_ANDROID_SAVE_AI_NAME;
    if (qaName) {
      tap(await seek('review proposal', ['Review and save routine', 'Revisar y guardar rutina']));
      tap(await waitFor('routine name', editField(false)));
      shell('input', 'keycombination', '113', '29');
      input(qaName);
      if (/mInputShown=true|mIsInputViewShown=true/.test(shell('dumpsys', 'input_method'))) {
        shell('input', 'keyevent', '4');
      }
      tap(await seek('save routine', ['Save routine', 'Guardar rutina'], 22));
      await seek('persisted routine in Android', [qaName]);
      screenshot('06-rutina-guardada');
      console.log('PASS: Android got a real AI proposal and listed the saved routine.');
    } else {
      tap(await seek('discard test proposal', ['Discard proposal', 'Descartar propuesta']));
      const confirmation = named('Confirm', 'Confirmar')(nodes(dump()));
      if (confirmation) tap(confirmation);
      await seek('proposal discarded', generate);
      shell('input', 'keyevent', '4');
      console.log('PASS: Android got and discarded a real AI proposal.');
    }
    swipe(false);
    swipe(false);
  }
  if (process.env.FITTRACK_ANDROID_TRAINING === 'true') {
    const [width, height] = shell('wm', 'size').trim().split(/\r?\n/).at(-1).match(/\d+/g).map(Number);
    const swipe = (from, to) => shell('input', 'swipe', String(Math.floor(width / 2)),
      String(Math.floor(height * from)), String(Math.floor(width / 2)), String(Math.floor(height * to)), '400');
    const seek = async (label, find) => {
      for (let attempt = 0; attempt < 7; attempt++) {
        const match = find(nodes(dump()));
        if (match) return match;
        swipe(.80, .30);
      }
      throw Error('Android training: missing ' + label);
    };
    const selectGoal = async (...labels) => {
      const chip = await waitFor('goal chip', named(...labels));
      if (chip.checked !== 'true' && chip.selected !== 'true') tap(chip);
    };
    tap(await waitFor('routines navigation', named('Routines', 'Rutinas')));
    for (const multiple of [false, true]) {
      tap(await seek('AI routine', named('Generate routine with AI', 'Generar rutina con IA')));
      await selectGoal('Increase strength', 'Aumentar fuerza');
      if (multiple) await selectGoal('Gain muscle mass', 'Ganar masa muscular');
      tap(await seek('chest group', named('Pecho', 'Chest')));
      tap(await seek('generate proposal', named('Generate proposal', 'Generar propuesta')));
      swipe(.30, .80);
      await seek('generated proposal', named('Your suggested routine', 'Propuesta generada'));
      tap(await seek('edit proposal', named('Edit', 'Editar')));
      const name = multiple ? 'QA-Android-Dos' : 'QA-Android-Uno';
      tap(await waitFor('routine name field', rows => rows.find(row => row.class === 'android.widget.EditText')));
      shell('input', 'keycombination', '113', '29');
      input(name);
      shell('input', 'keyevent', '4');
      tap(await seek('save routine', named('Save routine', 'Guardar rutina')));
      await waitFor('routines after save', named('New routine', 'Nueva rutina'));
      console.log('PASS: Android generated and saved an AI routine with ' + (multiple ? 'multiple goals.' : 'one goal.'));
    }
    const today = Number(shell('date', '+%u').trim()) - 1;
    const dayEn = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'][today];
    const dayEs = ['lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado', 'domingo'][today];
    tap(await seek('local weekday selector', named(dayEn, dayEs)));
    const choice = await waitFor('saved routine option', named('QA-Android-Dos'));
    tap(choice);
    tap(await seek('save plan', named('Save plan', 'Guardar plan')));
    tap(await waitFor('home navigation', named('Home', 'Inicio')));
    const routine = rows => rows.find(row => [row.text, row['content-desc']].some(value => value?.includes('QA-Android-Dos')));
    await waitFor('today assigned routine', routine);
    shell('am', 'force-stop', 'com.yara.fittrack');
    launch();
    await waitFor('today assignment after relaunch', routine);
    console.log('PASS: Android assigned the AI routine to the local day and restored it on Home.');
  }
  tap(await waitFor('sign out', named('Sign out', 'Cerrar sesión')));
  await waitFor('returned login', rows => rows.find(row => row.class === 'android.widget.EditText'));
  console.log('PASS: Android real test login, session restore, progress, inbox and logout.');
};
