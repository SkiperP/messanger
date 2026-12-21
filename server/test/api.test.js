const { test, before, after } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const crypto = require('crypto');

const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pishi-test-'));
process.env.PISHI_DATA_DIR = dataDir;
process.env.PISHI_ADMIN_PASSWORD = 'test-admin-pass';
process.env.PORT = '0';

const { start, mailer } = require('../src/index');

let server;
let base;

before(async () => {
  server = start(0);
  await new Promise((resolve) => server.once('listening', resolve));
  const { port } = server.address();
  base = `http://127.0.0.1:${port}`;
});

after(async () => {
  await new Promise((resolve) => server.close(resolve));
});

async function json(pathName, options = {}) {
  const { headers, ...rest } = options;
  const response = await fetch(base + pathName, {
    ...rest,
    headers: { 'Content-Type': 'application/json', ...(headers || {}) },
  });
  const body = await response.json().catch(() => ({}));
  return { status: response.status, body, headers: response.headers };
}

function cookieFrom(headers) {
  const raw = headers.get('set-cookie') || '';
  return raw.split(';')[0];
}

test('health and closed registration', async () => {
  const health = await json('/api/health');
  assert.equal(health.status, 200);
  assert.equal(health.body.mail, 'stub');
  assert.equal(mailer.transport, 'stub');

  const unknown = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233' }),
  });
  assert.equal(unknown.status, 403);
  assert.equal(unknown.body.code, 'NOT_LISTED');
  assert.match(unknown.body.error, /нет в списке/);
  assert.doesNotMatch(unknown.body.error, /@|sh\.b\.r|gmail/i);
});

test('admin allowlist, register, login, chat ciphertext', async () => {
  const login = await json('/api/admin/login', {
    method: 'POST',
    body: JSON.stringify({ password: 'test-admin-pass' }),
  });
  assert.equal(login.status, 200);
  const cookie = cookieFrom(login.headers);

  const projects = await json('/api/admin/projects', { headers: { cookie } });
  assert.equal(projects.body.projects[0].name, 'Пиши');

  const addA = await json('/api/admin/allowlist', {
    method: 'POST',
    headers: { cookie },
    body: JSON.stringify({ phone: '8 900 111-22-33', email: 'anna@example.com' }),
  });
  assert.equal(addA.status, 200);
  const addB = await json('/api/admin/allowlist', {
    method: 'POST',
    headers: { cookie },
    body: JSON.stringify({ phone: '+79004445566', email: 'boris@example.com' }),
  });
  assert.equal(addB.status, 200);

  const phoneA = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233' }),
  });
  assert.equal(phoneA.status, 200);
  assert.equal(phoneA.body.purpose, 'register');
  const codeA = mailer.outbox.find((item) => item.phone === '+79001112233').code;

  const verifyA = await json('/api/auth/verify-code', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233', code: codeA, purpose: 'register' }),
  });
  assert.equal(verifyA.status, 200);

  const registerA = await json('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({
      phone: '+79001112233',
      ticket: verifyA.body.ticket,
      name: 'Анна',
      password: 'secret-a',
    }),
  });
  assert.equal(registerA.status, 200);
  assert.equal(registerA.body.user.email, 'anna@example.com');

  const phoneB = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79004445566' }),
  });
  const codeB = mailer.outbox.find((item) => item.phone === '+79004445566' && item.purpose === 'register').code;
  const verifyB = await json('/api/auth/verify-code', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79004445566', code: codeB, purpose: 'register' }),
  });
  const registerB = await json('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({
      phone: '+79004445566',
      ticket: verifyB.body.ticket,
      name: 'Борис',
      password: 'secret-b',
    }),
  });
  assert.equal(registerB.status, 200);

  const tokenA = registerA.body.token;
  const tokenB = registerB.body.token;
  const authA = { Authorization: `Bearer ${tokenA}` };
  const authB = { Authorization: `Bearer ${tokenB}` };
  const meA = await json('/api/me', { headers: authA });
  assert.equal(meA.status, 200);
  assert.equal(meA.body.user.phone, '+79001112233');

  await json('/api/me/key', {
    method: 'PUT',
    headers: authA,
    body: JSON.stringify({ publicKey: 'pub-anna-device-key-0001' }),
  });
  await json('/api/me/key', {
    method: 'PUT',
    headers: authB,
    body: JSON.stringify({ publicKey: 'pub-boris-device-key-0001' }),
  });

  const direct = await json('/api/chats/direct', {
    method: 'POST',
    headers: authA,
    body: JSON.stringify({ userId: registerB.body.user.id }),
  });
  assert.equal(direct.status, 200);
  const chatId = direct.body.chat.id;

  const envelope = {
    v: 1,
    alg: 'AES-256-GCM',
    nonce: crypto.randomBytes(12).toString('base64'),
    ciphertext: Buffer.from('not-the-plaintext-hello').toString('base64'),
    kind: 'sealed',
  };
  const sent = await json(`/api/chats/${chatId}/messages`, {
    method: 'POST',
    headers: authA,
    body: JSON.stringify({ envelope }),
  });
  assert.equal(sent.status, 200);
  assert.equal(sent.body.message.envelope.ciphertext, envelope.ciphertext);
  assert.equal(JSON.stringify(sent.body).includes('Привет'), false);

  const inbox = await json(`/api/chats/${chatId}/messages`, { headers: authB });
  assert.equal(inbox.body.messages.length, 1);
  assert.equal(inbox.body.messages[0].envelope.includes('hello') || inbox.body.messages[0].envelope.includes('Привет'), false);

  const loginPhone = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233' }),
  });
  assert.equal(loginPhone.body.purpose, 'login');
  const loginCode = mailer.outbox.find((item) => item.phone === '+79001112233' && item.purpose === 'login').code;
  const loginVerify = await json('/api/auth/verify-code', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233', code: loginCode, purpose: 'login' }),
  });
  const badPass = await json('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233', ticket: loginVerify.body.ticket, password: 'wrong' }),
  });
  assert.equal(badPass.status, 401);

  const forgot = await json('/api/auth/forgot', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233' }),
  });
  assert.equal(forgot.status, 200);
  const resetCode = mailer.outbox.find((item) => item.purpose === 'reset').code;
  const resetVerify = await json('/api/auth/verify-code', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233', code: resetCode, purpose: 'reset' }),
  });
  const reset = await json('/api/auth/reset', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79001112233', ticket: resetVerify.body.ticket, password: 'secret-a2' }),
  });
  assert.equal(reset.status, 200);

  const mail = await json('/api/admin/mail-outbox', { headers: { cookie } });
  assert.ok(mail.body.messages.length >= 1);
  assert.equal(mail.body.transport, 'console-stub');
});

test('admin can delete allowlist number', async () => {
  const login = await json('/api/admin/login', {
    method: 'POST',
    body: JSON.stringify({ password: 'test-admin-pass' }),
  });
  assert.equal(login.status, 200);
  const cookie = cookieFrom(login.headers);

  const added = await json('/api/admin/allowlist', {
    method: 'POST',
    headers: { cookie },
    body: JSON.stringify({ phone: '+79007778899', email: 'vera@example.com' }),
  });
  assert.equal(added.status, 200);

  const listed = await json('/api/admin/allowlist', { headers: { cookie } });
  const entry = listed.body.entries.find((item) => item.phone === '+79007778899');
  assert.ok(entry);

  const unauth = await json(`/api/admin/allowlist/${entry.id}`, { method: 'DELETE' });
  assert.equal(unauth.status, 401);

  const startBefore = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79007778899' }),
  });
  assert.equal(startBefore.status, 200);

  const removed = await json(`/api/admin/allowlist/${entry.id}`, {
    method: 'DELETE',
    headers: { cookie },
  });
  assert.equal(removed.status, 200);
  assert.equal(removed.body.phone, '+79007778899');

  const afterList = await json('/api/admin/allowlist', { headers: { cookie } });
  assert.equal(
    afterList.body.entries.some((item) => item.phone === '+79007778899'),
    false
  );

  const startAfter = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79007778899' }),
  });
  assert.equal(startAfter.status, 403);
  assert.equal(startAfter.body.code, 'NOT_LISTED');

  const missing = await json(`/api/admin/allowlist/${entry.id}`, {
    method: 'DELETE',
    headers: { cookie },
  });
  assert.equal(missing.status, 404);

  const addedRegistered = await json('/api/admin/allowlist', {
    method: 'POST',
    headers: { cookie },
    body: JSON.stringify({ phone: '+79006667788', email: 'dima@example.com' }),
  });
  assert.equal(addedRegistered.status, 200);

  const phoneRegistered = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79006667788' }),
  });
  assert.equal(phoneRegistered.status, 200);
  const codeRegistered = mailer.outbox.find((item) => item.phone === '+79006667788' && item.purpose === 'register').code;
  const verifyRegistered = await json('/api/auth/verify-code', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79006667788', code: codeRegistered, purpose: 'register' }),
  });
  const register = await json('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({
      phone: '+79006667788',
      ticket: verifyRegistered.body.ticket,
      name: 'Дима',
      password: 'secret-d',
    }),
  });
  assert.equal(register.status, 200);

  const registeredList = await json('/api/admin/allowlist', { headers: { cookie } });
  const registeredEntry = registeredList.body.entries.find((item) => item.phone === '+79006667788');
  const removedRegistered = await json(`/api/admin/allowlist/${registeredEntry.id}`, {
    method: 'DELETE',
    headers: { cookie },
  });
  assert.equal(removedRegistered.status, 200);

  const startRegistered = await json('/api/auth/phone', {
    method: 'POST',
    body: JSON.stringify({ phone: '+79006667788' }),
  });
  assert.equal(startRegistered.status, 403);
  assert.equal(startRegistered.body.code, 'NOT_LISTED');

  const stillMe = await json('/api/me', { headers: { Authorization: `Bearer ${register.body.token}` } });
  assert.equal(stillMe.status, 200);
  assert.equal(stillMe.body.user.phone, '+79006667788');
  assert.equal(stillMe.body.user.name, 'Дима');
});
