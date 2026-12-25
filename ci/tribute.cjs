// Exercise the exact WebView script offline. No Telegram account, network or real gift.
const assert = require('node:assert/strict');
const vm = require('node:vm');
const script = require('node:fs').readFileSync(0, 'utf8');

async function test(parent, supported) {
  const events = {}, out = [], calls = [];
  const port = {postMessage: value => out.push(value)};
  const origin = 'https://app.tribute.tg';
  const frame = vm.createContext({
    self: {}, top: {}, URL, location: {origin, ancestorOrigins: [parent]},
    window: {SvagaTribute: port}, addEventListener: (key, fn) => events[key] = fn,
    document: {scripts: [{src: origin + '/js/main.HASH.js'}]},
    fetch: async (url, opts) => {
      assert.equal(opts.redirect, 'error');
      assert.equal(opts.mode, 'same-origin');
      assert.ok(url.startsWith(origin + '/js/'));
      return {ok: true, text: async () => url.includes('/main.') ? 'js/store.A1-b.js' :
        supported ? 'activateGift( /follower/gift/subscriptions/' : ''};
    }
  });
  const api = {activateGift: async id => {
    calls.push(id);
    if (calls.length > 1) throw {code: 'gift_already_activated'};
    return {success: true};
  }};
  const action = new vm.Script(script, {importModuleDynamically: async url => {
    assert.equal(url, origin + '/js/store.A1-b.js');
    const module = new vm.SyntheticModule(['gift'], function () {
      this.setExport('gift', api);
    }, {context: frame});
    await module.link(() => {});
    await module.evaluate();
    return module;
  }});
  action.runInContext(frame, {timeout: 1000});
  if (parent !== 'https://web.telegram.org') return assert.equal(events.load, undefined);
  await events.load();
  if (!supported) return assert.deepEqual(out, ['unsupported']);
  assert.deepEqual(out, ['ready']);
  const id = '12345678-1000-4321-a123-123456789012';
  await port.onmessage({data: '../bad'});
  assert.equal(calls.length, 0);
  await port.onmessage({data: id});
  await port.onmessage({data: id});
  events.pagehide();
  assert.deepEqual(calls, [id, id]);
  assert.deepEqual(out, ['ready', id + ':ok', id + ':taken', 'closed']);
}

Promise.all([test('https://web.telegram.org', true), test('https://web.telegram.org', false),
  test('https://web.telegram.org.invalid', true)]).catch(error => {
  console.error(error);
  process.exitCode = 1;
});
