// Checks the dialog menu with a bot: browse, search, install with dependencies, reload, turn off.
// Downloads from Modrinth for real. HELPERS points at the raw dialog click helper.
const helpers = require(process.env.HELPERS || 'C:/Users/Admin/Documents/servers/claude/DialogDemo/tools/playtest/dialogs.js');
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

module.exports = async (t) => {
  await t.setup({ op: ['Admin'] });
  const A = await t.bot('Admin');
  const B = await t.bot('Guest');
  helpers.watch(A);
  helpers.watch(B);
  // CAPTURE=<folder> saves each screen for model-cam's screencam.py.
  const save = (name) => process.env.CAPTURE && require('fs').writeFileSync(process.env.CAPTURE + '/' + name + '.snbt', last().snbt);
  const flat = (o) => JSON.stringify(o.plain || {});
  const last = () => A.dialogs[A.dialogs.length - 1];
  const labels = () => helpers.buttons(last()).map((b) => b.label.trim());

  // Next dialog whose text matches; waiting screens in between are skipped.
  const next = async (re, act, ms = 20000) => {
    const from = A.dialogs.length;
    await act();
    for (const end = Date.now() + ms; Date.now() < end; await wait(50)) {
      const hit = A.dialogs.slice(from).find((d) => re.test(flat(d)));
      if (hit) return hit;
    }
    return null;
  };
  const press = (re, values) => () => {
    // Labels start with an icon, which reads as a space.
    const raw = helpers.buttons(last()).map((b) => b.label).find((l) => re.test(l.trim()));
    const exact = raw && new RegExp('^' + raw.replace(/[^\w\s]/g, '\\$&') + '$');
    if (!raw || !helpers.click(A, last(), exact, values)) throw new Error('no button ' + re + ' in ' + labels().join(' | '));
  };

  const home = () => next(/plugins running/, () => A.chat('/hotwire'));
  const chat = [];
  A.on('message', (m) => chat.push(m.toString()));
  const heard = async (re, ms = 20000) => {
    for (const end = Date.now() + ms; Date.now() < end; await wait(100)) if (chat.some((l) => re.test(l))) return true;
    return false;
  };
  let older;

  await t.test('permission', async () => {
    await t.cmd(B, '/hotwire');
    t.check('non-op gets no dialog', B.dialogs.length === 0);
  });

  await t.test('home', async () => {
    t.check('/hotwire opens the dialog', !!(await home()), labels().join(' | '));
    for (const end = Date.now() + 15000; Date.now() < end && /Looking for updates/.test(flat(last()));) await wait(100);
    save('1_home');
    t.check('fills in the update count', /up to date|available/.test(flat(last())), flat(last()).slice(0, 300));
    t.check('has my plugins, get plugins and updates', /My plugins/.test(labels()) && /Get plugins/.test(labels()) && /Updates/.test(labels()));
  });

  await t.test('search', async () => {
    t.check('browse lists plugins', !!(await next(/Most popular/, press(/Get plugins/))), labels().length + ' buttons');
    save('2_browse');
    const first = labels().join();
    t.check('next page differs', !!(await next(/page 2/, press(/Next page/))) && labels().join() !== first);
    t.check('no match is handled', !!(await next(/Nothing found/, press(/Search/, { query: 'zzqqxxyy' }))));
    t.check('opens the categories', !!(await next(/World generation/, press(/Categories/))), labels().length + ' buttons');
    save('2b_categories');
    t.check('a category filters', !!(await next(/ found/, press(/Economy/))) && labels().some((l) => l === 'Economy'), labels().slice(0, 5).join(' | '));
    save('2c_economy');
    const hints = await A.tabComplete('/hw find skb', true, false, 8000).catch((e) => String(e));
    t.check('suggests while typing', JSON.stringify(hints).includes('skbee'), JSON.stringify(hints).slice(0, 200));
    const typed = Promise.all(['v', 'vo', 'voi', 'voic'].map((q) => A.tabComplete('/hw find ' + q, true, false, 6000).catch(() => [])));
    t.check('fast typing does not break it', Array.isArray(await typed));
    t.check('find opens the plugin itself', !!(await next(/Also installs|Choose version/, () => A.chat('/hw find skbee'))), labels().join(' | '));
  });

  await t.test('install', async () => {
    await home();
    await next(/Most popular/, press(/Get plugins/));
    const found = await next(/ found/, press(/Search/, { query: 'skbee' }));
    t.check('search finds SkBee', !!found && /SkBee/.test(labels()), labels().join(' | '));
    const page = await next(/Also installs/, press(/SkBee/));
    save('3_plugin_page');
    t.check('its page lists Skript as needed', !!page && /Skript/.test(flat(page)), page ? labels().join(' | ') : '');
    const all = await next(/Newest first/, press(/Choose version/));
    save('3b_versions');
    const offered = labels().filter((l) => /^\d/.test(l));
    t.check('lists versions to choose from', !!all && offered.length > 1, offered.join(' | '));
    older = offered[1];
    const picked = await next(/Also installs/, press(new RegExp('^' + older.replace(/\W/g, '\\$&') + '$')));
    t.check('the older version is the one offered', !!picked && flat(picked).includes(older), older);
    const done = await next(/Loaded|Failed|Could not|already/, press(/Install/), 90000);
    save('4_installed');
    t.check('installs and loads both', !!done && /Loaded Skript/.test(flat(done)) && /Loaded SkBee/.test(flat(done)), done ? flat(done).slice(0, 600) : 'no result');
    t.check('the chosen version runs', (await t.rcon('hotwired info SkBee')).includes(older.replace(/^v/, '')));
    t.check('both run', /enabled/.test(await t.rcon('hotwired info Skript')) && /enabled/.test(await t.rcon('hotwired info SkBee')));
  });

  await t.test('change version', async () => {
    await home();
    await next(/My plugins/, press(/My plugins/));
    await next(/Version/, press(/^SkBee/));
    const list = await next(/Newest first/, press(/Change version/));
    t.check('marks the installed one', !!list && labels().includes('✔ ' + older), labels().join(' | '));
    const newest = labels().find((l) => /^\d/.test(l));
    await next(/Switch to it/, press(new RegExp('^' + newest.replace(/\W/g, '\\$&') + '$')));
    const done = await next(/Updated SkBee|Failed|Rolling|Download failed/, press(/Switch to it/), 90000);
    t.check('switches version live', !!done && /Updated SkBee/.test(flat(done)), done ? flat(done).slice(0, 400) : 'no result');
    t.check('the new version runs', (await t.rcon('hotwired info SkBee')).includes(newest.replace(/^v/, '')), newest);
  });

  await t.test('undo', async () => {
    await next(/Version/, press(/OK/));
    save('6b_undo_button');
    await next(/Put SkBee back to/, press(/Back to/));
    const done = await next(/Went back|Failed|Rolling/, press(/Yes/), 90000);
    t.check('undo from the menu', !!done && /Went back to SkBee/.test(flat(done)), done ? flat(done).slice(0, 300) : 'no result');
    t.check('the earlier version runs again', (await t.rcon('hotwired info SkBee')).includes(older.replace(/^v/, '')), older);
  });

  // Needs Breaker-1.jar in plugins/; SERVER is its folder, with breaker/ from breaker/build.sh.
  await t.test('error watch', async () => {
    const server = process.env.SERVER || 'C:/Users/Admin/Documents/servers/claude/Hotwired';
    // Not before the start: the server would install it by itself.
    require('fs').mkdirSync(server + '/plugins/update', { recursive: true });
    require('fs').copyFileSync(server + '/breaker/Breaker-2.jar', server + '/plugins/update/Breaker.jar');
    await t.rcon('hotwired apply Breaker');
    t.check('warns about a new error', await heard(/Breaker logged an error after the update.*Undo/), chat.slice(-3).join(' / '));
    t.check('warns once', chat.filter((l) => /logged an error after/.test(l)).length === 1);
    A.chat('/hotwired undo Breaker');
    await heard(/Went back to Breaker 1/);
    t.check('undo brings version 1 back', /Version: 1\b/.test((await t.rcon('hotwired info Breaker')).replace(/§./g, '')));
    await home();
    await next(/Breaker/, press(/History/));
    save('8_history');
    t.check('history lists it', /Went back to Breaker 1/.test(flat(last())), flat(last()).slice(0, 300));
  });

  await t.test('manage', async () => {
    await home();
    await next(/My plugins/, press(/My plugins/));
    save('5_list');
    t.check('list shows SkBee', /SkBee/.test(labels()), labels().join(' | '));
    await next(/Version/, press(/^SkBee/));
    save('6_manage');
    await next(/Reload SkBee\?/, press(/^Reload/));
    save('7_confirm');
    const again = await next(/Reloaded SkBee|Failed|did not start/, press(/Yes/), 60000);
    t.check('reload from the menu', !!again && /Reloaded SkBee/.test(flat(again)), again ? flat(again).slice(0, 400) : 'no result');
    await next(/Version|My plugins/, press(/OK/));
    await next(/Turn off SkBee\?/, press(/Turn off/));
    const stale = last();
    const off = await next(/Stopped SkBee|Failed/, press(/Yes/), 60000);
    t.check('turn off from the menu', !!off && /Stopped SkBee/.test(flat(off)), off ? flat(off).slice(0, 300) : 'no result');
    const before = A.dialogs.length;
    helpers.click(A, stale, /Yes/);
    await wait(1500);
    t.check('pressing an old button again does nothing', A.dialogs.length === before);
  });

  await t.test('lost permission', async () => {
    await home();
    await t.rcon('deop Admin');
    const before = A.dialogs.length;
    press(/My plugins/)();
    await wait(1500);
    t.check('buttons stop working after deop', A.dialogs.length === before);
  });
};
