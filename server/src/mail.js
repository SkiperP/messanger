/**
 * Mail delivery interface.
 *
 * Real SMTP / provider sending is intentionally not wired in this first build.
 * Swap ConsoleMailSender for a class that implements the same `sendAuthCode`
 * method when mail is ready.
 */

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
    this.log = options.log || ((line) => console.log(line));
    this.outboxPath = options.outboxPath || null;
    this.outbox = [];
  }

  async sendAuthCode(message) {
    const record = {
      at: new Date().toISOString(),
      to: message.to,
      phone: message.phone,
      purpose: message.purpose,
      code: message.code,
      delivered: false,
      transport: 'console-stub',
    };
    this.outbox.unshift(record);
    if (this.outbox.length > 200) this.outbox.length = 200;
    this.log(
      `[mail-stub] purpose=${record.purpose} phone=${record.phone} to=${record.to} code=${record.code} (not sent)`
    );
    if (this.outboxPath) {
      const fs = require('fs');
      fs.appendFileSync(this.outboxPath, JSON.stringify(record) + '\n');
    }
  }
}

module.exports = { MailSender, ConsoleMailSender };
