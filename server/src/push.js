/**
 * Push notification hook.
 *
 * Google / FCM accounts are not wired in this first build.
 * Replace NoopPushNotifier with an FCM implementation later:
 *   - Android registers a device token via POST /api/devices/push-token
 *   - After a message is stored, call notifyNewMessage for each recipient
 * The payload must not include plaintext message bodies.
 */

class PushNotifier {
  /**
   * @param {{ userId: number, chatId: number, messageId: number }} event
   * @returns {Promise<void>}
   */
  async notifyNewMessage(_event) {
    throw new Error('PushNotifier.notifyNewMessage must be implemented');
  }
}

class NoopPushNotifier extends PushNotifier {
  constructor(options = {}) {
    super();
    this.log = options.log || ((line) => console.log(line));
    this.events = [];
  }

  async notifyNewMessage(event) {
    this.events.push({ at: new Date().toISOString(), ...event, sent: false });
    if (this.events.length > 200) this.events.length = 200;
    this.log(
      `[push-hook] chat=${event.chatId} message=${event.messageId} user=${event.userId} (FCM not wired)`
    );
  }
}

module.exports = { PushNotifier, NoopPushNotifier };
