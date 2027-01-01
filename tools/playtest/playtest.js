// Menu checks. Needs plugins Alpha and Beta (depends on Alpha) loaded on the test server.
module.exports = async (t) => {
  await t.setup({ op: ['Admin'] });
  const A = await t.bot('Admin');
  const B = await t.bot('Guest');
  const find = (name) => [...Array(45).keys()].find((i) => new RegExp('\\b' + name + '\\b').test(t.slot(A, i).text.slice(0, 40)));
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));

  await t.test('permission', async () => {
    t.check('non-op is refused', /no permission/i.test(await t.cmd(B, '/hotwired')));
  });

  await t.test('menu', async () => {
    const menu = await t.openMenu(A, '/hotwired chest', /Hotwired/);
    if (!t.check('list opens', !!menu)) return;
    const alpha = find('Alpha');
    t.check('Alpha listed', alpha !== undefined);
    await t.click(A, alpha, { mode: 1 });
    await wait(500);
    t.check('icon cannot be taken', !A.inventory.items().length, String(A.inventory.items().length));
  });

  await t.test('reload through confirm', async () => {
    await t.openMenu(A, '/hotwired chest', /Hotwired/);
    t.check('detail opens', !!(await t.click(A, find('Alpha'), { nextTitle: /Alpha/ })));
    t.check('confirm opens', !!(await t.click(A, 11, { nextTitle: /Reload Alpha/ })));
    const msg = await t.expectMsg(A, /Reloaded Alpha/, () => t.click(A, 11));
    t.check('Alpha reloaded from the menu', !!msg, msg || '');
  });

  await t.test('turn off and load again', async () => {
    await t.openMenu(A, '/hotwired chest', /Hotwired/);
    await t.click(A, find('Alpha'), { nextTitle: /Alpha/ });
    await t.click(A, 15, { nextTitle: /Turn off Alpha/ });
    const off = await t.expectMsg(A, /Stopped Alpha/, () => t.click(A, 11));
    t.check('turned off with its dependent', !!off && /Beta/.test(off), off || '');
    await wait(2000);
    await t.openMenu(A, '/hotwired chest', /Hotwired/);
    const on = await t.expectMsg(A, /Loaded Alpha/, () => t.click(A, find('Alpha')));
    t.check('loaded again from the list', !!on, on || '');
    await t.rcon('hotwired load Beta');
  });
};
