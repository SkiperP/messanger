const { test } = require('node:test');
const assert = require('node:assert/strict');
const { createMailSender, readSmtpConfig, SmtpMailSender } = require('../src/mail');

test('mail stays on the stub until SMTP_HOST and SMTP_FROM are set', () => {
  const empty = readSmtpConfig({});
  assert.equal(empty.configured, false);
  const sender = createMailSender({ env: {} });
  assert.equal(sender.transport, 'stub');
});

test('SMTP sender uses the server mail setting names and does not keep the code', async () => {
  const env = {
    SMTP_HOST: 'smtp.example.test',
    SMTP_PORT: '587',
    SMTP_USER: 'noreply@example.test',
    SMTP_PASSWORD: 'secret',
    SMTP_FROM: 'noreply@example.test',
  };
  const config = readSmtpConfig(env);
  assert.equal(config.configured, true);
  assert.equal(config.host, 'smtp.example.test');
  assert.equal(config.port, 587);

  const sent = [];
  const sender = new SmtpMailSender({
    ...config,
    sendMail: async (message) => {
      sent.push(message);
    },
  });
  await sender.sendAuthCode({
    to: 'anna@example.com',
    phone: '+79001112233',
    code: '123456',
    purpose: 'login',
  });
  assert.equal(sender.transport, 'smtp');
  assert.equal(sent.length, 1);
  assert.equal(sent[0].to, 'anna@example.com');
  assert.match(sent[0].text, /123456/);
  assert.equal(sender.outbox[0].delivered, true);
  assert.equal(sender.outbox[0].code, undefined);
});
