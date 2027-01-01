// Updates that break the plugin itself, or one that depends on it. Needs Alpha-1, Beta-1 and Delta-1 from
// chain/build.sh in plugins/, and the rest in <SERVER>/chain.
const fs = require('fs');
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

module.exports = async (t) => {
  const server = process.env.SERVER || 'C:/Users/Admin/Documents/servers/claude/Hotwired';
  const data = server + '/plugins/Hotwired/';
  const plain = (s) => s.replace(/§./g, '');
  const run = async (command) => plain(await t.rcon(command));
  const version = async (name) => (/Version: (\S+)/.exec(await run('hotwired info ' + name)) || [])[1];
  const allOn = async () => (await Promise.all(['Alpha', 'Beta', 'Delta'].map((n) => run('hotwired info ' + n)))).every((r) => /State: enabled/.test(r));
  const apply = async (v) => {
    fs.mkdirSync(server + '/plugins/update', { recursive: true });
    fs.copyFileSync(`${server}/chain/Alpha-${v}.jar`, server + '/plugins/update/Alpha.jar');
    return run('hotwired apply Alpha');
  };
  const same = (v) => fs.readFileSync(server + '/plugins/Alpha.jar').equals(fs.readFileSync(`${server}/chain/Alpha-${v}.jar`));

  const rejected = async (v, because) => {
    const said = await apply(v);
    t.check('says why it rolled back', new RegExp('Rolling back Alpha, because ' + because).test(said), said);
    t.check('says the old version is kept', /Update failed, kept Alpha 1/.test(said) && !/(Updated|Reloaded) Alpha/.test(said), said);
    t.check('Alpha 1 runs again', (await version('Alpha')) === '1');
    t.check('all three run', await allOn());
    t.check('the old jar is back in plugins/', same(1));
    t.check('the bad jar is kept in failed/', fs.existsSync(data + 'failed/Alpha.jar'));
    t.check('nothing to go back to', /no earlier version/.test(await run('hotwired undo Alpha')));
    await wait(3500); // Its leak check must not overlap the next update.
  };

  await t.test('start', async () => t.check('all three run', await allOn()));
  await t.test('update breaks a dependent', () => rejected(2, 'Beta'));
  await t.test('update breaks itself', () => rejected(3, 'Alpha'));
  await t.test('good update', async () => {
    const said = await apply(4);
    t.check('updates all three', /Updated Alpha 4 .*along with Beta, Delta/.test(said), said);
    t.check('Alpha 4 runs', (await version('Alpha')) === '4' && (await allOn()));
    await wait(3500);
  });
  await t.test('undo', async () => {
    const said = await run('hotwired undo Alpha');
    t.check('goes back', /Went back to Alpha 1/.test(said), said);
    t.check('Alpha 1 runs', (await version('Alpha')) === '1' && (await allOn()) && same(1));
    const again = await run('hotwired undo Alpha');
    t.check('a second one returns to the newer', /Went back to Alpha 4/.test(again) && (await version('Alpha')) === '4', again);
    await run('hotwired undo Alpha');
    const log = fs.readFileSync(data + 'history.log', 'utf8');
    t.check('history has each result', /Update failed, kept Alpha 1/.test(log) && /Updated Alpha 4/.test(log) && /Went back to Alpha 1/.test(log));
  });
};
