/**
 * Mail delivery for authorization codes.
 *
 * Uses the same SMTP_* names as the badger-budget server mail settings:
 *   SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASSWORD, SMTP_FROM
 * MAIL_FROM is accepted when SMTP_FROM is empty.
 *
 * When SMTP_HOST or the From address is missing, ConsoleMailSender keeps the
 * local stub so tests and a laptop run still show codes.
 */

const nodemailer = require('nodemailer');

class MailSender {
  /**
   * @param {{ to: string, phone: string, code: string, purpose: 'register' | 'login' | 'reset' }} message
   * @returns {Promise<void>}
   */
  async sendAuthCode(_message) {
    throw new Error('MailSender.sendAuthCode must be implemented');
  }
}

class ConsoleMailSender extends MailSender {
  /**
   * @param {{ log?: (line: string) => void, outboxPath?: string }} [options]
   */
  constructor(options = {}) {
    super();
    this.transport = 'stub';
    this.log = options.log || ((line) => console.log(line));
    this.outboxPath = options.outboxPath || null;
    this.outbox = [];
  }

  async sendAuthCode(message) {
    const record = remember(this, {
      to: message.to,
      phone: message.phone,
      purpose: message.purpose,
      code: message.code,
      delivered: false,
      transport: 'console-stub',
    });
    this.log(
      `[mail-stub] purpose=${record.purpose} phone=${record.phone} to=${record.to} code=${record.code} (not sent)`
    );
  }
}

class SmtpMailSender extends MailSender {
  /**
   * @param {{
   *   host: string,
   *   port: number,
   *   user?: string,
   *   password?: string,
   *   from: string,
   *   log?: (line: string) => void,
   *   outboxPath?: string,
   *   sendMail?: (message: object) => Promise<void>,
   * }} options
   */
  constructor(options) {
    super();
    this.transport = 'smtp';
    this.host = options.host;
    this.port = Number(options.port || 587);
    this.user = options.user || '';
    this.password = options.password || '';
    this.from = options.from;
    this.log = options.log || ((line) => console.log(line));
    this.outboxPath = options.outboxPath || null;
    this.outbox = [];
    this.sendMail = options.sendMail || createSmtpSend(this);
  }

  async sendAuthCode(message) {
    const mail = authMail(this.from, message);
    try {
      await this.sendMail(mail);
    } catch (err) {
      remember(this, {
        to: message.to,
        phone: message.phone,
        purpose: message.purpose,
        delivered: false,
        transport: 'smtp',
        error: 'send-failed',
      });
      this.log(`[mail-smtp] purpose=${message.purpose} phone=${message.phone} to=${message.to} failed`);
      throw err;
    }
    remember(this, {
      to: message.to,
      phone: message.phone,
      purpose: message.purpose,
      delivered: true,
      transport: 'smtp',
    });
    this.log(`[mail-smtp] purpose=${message.purpose} phone=${message.phone} to=${message.to} sent`);
  }
}

function authMail(from, message) {
  const subjects = {
    register: 'Код регистрации в Пиши',
    login: 'Код входа в Пиши',
    reset: 'Код восстановления пароля в Пиши',
  };
  return {
    from: `Пиши <${from}>`,
    to: message.to,
    subject: subjects[message.purpose] || 'Код подтверждения в Пиши',
    text: [
      `Ваш код: ${message.code}`,
      'Он действует 10 минут.',
      'Если это не вы, просто проигнорируйте письмо.',
    ].join('\n'),
  };
}

function createSmtpSend(config) {
  const transporter = nodemailer.createTransport({
    host: config.host,
    port: config.port,
    secure: config.port === 465,
    auth: config.user ? { user: config.user, pass: config.password } : undefined,
  });
  return (message) => transporter.sendMail(message);
}

function readSmtpConfig(env = process.env) {
  const host = String(env.SMTP_HOST || '').trim();
  const from = String(env.SMTP_FROM || env.MAIL_FROM || '').trim();
  const port = Number(env.SMTP_PORT || 587);
  return {
    host,
    from,
    port: Number.isFinite(port) && port > 0 ? port : 587,
    user: String(env.SMTP_USER || '').trim(),
    password: String(env.SMTP_PASSWORD || ''),
    configured: Boolean(host && from),
  };
}

function createMailSender(options = {}) {
  const config = readSmtpConfig(options.env || process.env);
  if (!config.configured) return new ConsoleMailSender(options);
  return new SmtpMailSender({ ...config, ...options });
}

function remember(mailer, fields) {
  const record = { at: new Date().toISOString(), ...fields };
  mailer.outbox.unshift(record);
  if (mailer.outbox.length > 200) mailer.outbox.length = 200;
  if (mailer.outboxPath) {
    const fs = require('fs');
    fs.appendFileSync(mailer.outboxPath, JSON.stringify(record) + '\n');
  }
  return record;
}

module.exports = {
  MailSender,
  ConsoleMailSender,
  SmtpMailSender,
  createMailSender,
  readSmtpConfig,
};
