const fs = require('fs');
const path = require('path');
const express = require('express');
const multer = require('multer');
const { openDatabase, ensureAdminPassword } = require('./db');
const { createMailSender } = require('./mail');
const { NoopPushNotifier } = require('./push');
const {
  randomToken,
  sha256,
  hashPassword,
  verifyPassword,
  sixDigitCode,
  normalizePhone,
  normalizeEmail,
} = require('./crypto-util');

const PORT = Number(process.env.PORT || 8787);
const DATA_DIR = process.env.PISHI_DATA_DIR || path.join(__dirname, '..', 'data');
const DB_PATH = path.join(DATA_DIR, 'pishi.db');
const MAIL_LOG = path.join(DATA_DIR, 'mail-outbox.jsonl');
const ADMIN_COOKIE = 'pishi_admin';
const CODE_TTL_MS = 10 * 60 * 1000;
const PUBLIC_DIR = path.join(__dirname, '..', 'public');

fs.mkdirSync(DATA_DIR, { recursive: true });

const db = openDatabase(DB_PATH);
const boot = ensureAdminPassword(db);
const mailer = createMailSender({ outboxPath: MAIL_LOG });
const push = new NoopPushNotifier();

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '1mb' }));

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 8 * 1024 * 1024 },
});

function nowIso() {
  return new Date().toISOString();
}

function publicUser(row) {
  if (!row) return null;
  return {
    id: row.id,
    phone: row.phone,
    email: row.email,
    name: row.name,
    publicKey: row.public_key,
    registered: Boolean(row.registered_at && row.password_hash),
  };
}

function readCookie(req, name) {
  const header = req.headers.cookie || '';
  const parts = header.split(';');
  for (const part of parts) {
    const [key, ...rest] = part.trim().split('=');
    if (key === name) return decodeURIComponent(rest.join('='));
  }
  return null;
}

function setAdminCookie(res, token) {
  res.setHeader(
    'Set-Cookie',
    `${ADMIN_COOKIE}=${encodeURIComponent(token)}; HttpOnly; Path=/; SameSite=Lax; Max-Age=604800`
  );
}

function clearAdminCookie(res) {
  res.setHeader('Set-Cookie', `${ADMIN_COOKIE}=; HttpOnly; Path=/; SameSite=Lax; Max-Age=0`);
}

function requireUser(req, res, next) {
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : null;
  if (!token) return res.status(401).json({ error: 'Нужна авторизация' });
  const session = db.prepare('SELECT user_id FROM sessions WHERE token_hash = ?').get(sha256(token));
  if (!session) return res.status(401).json({ error: 'Сессия недействительна' });
  const user = db.prepare('SELECT * FROM users WHERE id = ?').get(session.user_id);
  if (!user || !user.registered_at) return res.status(401).json({ error: 'Сессия недействительна' });
  req.user = user;
  req.token = token;
  next();
}

function requireAdmin(req, res, next) {
  const token = readCookie(req, ADMIN_COOKIE);
  if (!token) return res.status(401).json({ error: 'Нужен вход администратора' });
  const session = db.prepare('SELECT token_hash FROM admin_sessions WHERE token_hash = ?').get(sha256(token));
  if (!session) return res.status(401).json({ error: 'Нужен вход администратора' });
  next();
}

function issueUserSession(userId) {
  const token = randomToken();
  db.prepare('INSERT INTO sessions (token_hash, user_id, created_at) VALUES (?, ?, ?)').run(
    sha256(token),
    userId,
    nowIso()
  );
  return token;
}

function memberOf(chatId, userId) {
  return db.prepare('SELECT 1 FROM chat_members WHERE chat_id = ? AND user_id = ?').get(chatId, userId);
}

function chatPayload(chat, viewerId) {
  const members = db
    .prepare(
      `SELECT u.id, u.name, u.phone, u.public_key AS publicKey
       FROM chat_members m JOIN users u ON u.id = m.user_id
       WHERE m.chat_id = ?
       ORDER BY u.name COLLATE NOCASE`
    )
    .all(chat.id);
  const last = db
    .prepare('SELECT id, sender_id AS senderId, envelope, created_at AS createdAt FROM messages WHERE chat_id = ? ORDER BY id DESC LIMIT 1')
    .get(chat.id);
  let title = chat.title;
  if (chat.kind === 'direct') {
    const other = members.find((m) => m.id !== viewerId);
    title = other ? other.name || other.phone : 'Диалог';
  }
  return {
    id: chat.id,
    kind: chat.kind,
    title,
    members,
    lastMessage: last || null,
    createdAt: chat.created_at,
  };
}

async function createChallenge(phone, purpose) {
  const listed = db.prepare('SELECT * FROM allowlist WHERE phone = ?').get(phone);
  if (!listed) {
    const error = new Error('NOT_LISTED');
    error.code = 'NOT_LISTED';
    throw error;
  }
  const code = sixDigitCode();
  db.prepare(
    'INSERT INTO challenges (phone, purpose, code_hash, expires_at, created_at) VALUES (?, ?, ?, ?, ?)'
  ).run(phone, purpose, sha256(code), Date.now() + CODE_TTL_MS, nowIso());
  await mailer.sendAuthCode({ to: listed.email, phone, code, purpose });
  return { emailHint: maskEmail(listed.email) };
}

function maskEmail(email) {
  const [name, domain] = email.split('@');
  const visible = name.slice(0, 1);
  return `${visible}***@${domain}`;
}

function consumeChallenge(phone, purpose, code) {
  const row = db
    .prepare(
      `SELECT * FROM challenges
       WHERE phone = ? AND purpose = ? AND consumed = 0
       ORDER BY id DESC LIMIT 1`
    )
    .get(phone, purpose);
  if (!row) return false;
  if (row.expires_at < Date.now()) return false;
  if (row.code_hash !== sha256(String(code || '').trim())) return false;
  db.prepare('UPDATE challenges SET consumed = 1 WHERE id = ?').run(row.id);
  return true;
}

app.get('/api/health', (_req, res) => {
  res.json({ ok: true, name: 'Пиши', mail: mailer.transport === 'smtp' ? 'smtp' : 'stub', push: 'hook-only' });
});

app.post('/api/auth/phone', async (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  if (!phone) return res.status(400).json({ error: 'Введите номер телефона' });
  const listed = db.prepare('SELECT * FROM allowlist WHERE phone = ?').get(phone);
  if (!listed) {
    return res.status(403).json({
      error: 'Этого номера нет в списке. Напишите владельцу, чтобы вас добавили.',
      code: 'NOT_LISTED',
    });
  }
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  const purpose = user && user.registered_at ? 'login' : 'register';
  try {
    const result = await createChallenge(phone, purpose);
    res.json({
      ok: true,
      phone,
      purpose,
      registered: purpose === 'login',
      emailHint: result.emailHint,
    });
  } catch (err) {
    res.status(500).json({ error: 'Не удалось отправить код' });
  }
});

app.post('/api/auth/verify-code', (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  const code = String((req.body && req.body.code) || '').trim();
  const purpose = String((req.body && req.body.purpose) || '');
  if (!phone || !code || !['register', 'login', 'reset'].includes(purpose)) {
    return res.status(400).json({ error: 'Проверьте номер и код' });
  }
  if (!consumeChallenge(phone, purpose, code)) {
    return res.status(400).json({ error: 'Неверный или просроченный код' });
  }
  const ticket = randomToken(16);
  db.prepare('INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value').run(
    `ticket:${phone}:${purpose}`,
    JSON.stringify({ ticket: sha256(ticket), expires: Date.now() + CODE_TTL_MS })
  );
  res.json({ ok: true, ticket, purpose, phone });
});

function readTicket(phone, purpose, ticket) {
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get(`ticket:${phone}:${purpose}`);
  if (!row) return false;
  try {
    const data = JSON.parse(row.value);
    if (data.expires < Date.now()) return false;
    return data.ticket === sha256(ticket);
  } catch (_err) {
    return false;
  }
}

function clearTicket(phone, purpose) {
  db.prepare('DELETE FROM settings WHERE key = ?').run(`ticket:${phone}:${purpose}`);
}

app.post('/api/auth/register', (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  const ticket = String((req.body && req.body.ticket) || '');
  const name = String((req.body && req.body.name) || '').trim();
  const password = String((req.body && req.body.password) || '');
  if (!phone || !readTicket(phone, 'register', ticket)) {
    return res.status(400).json({ error: 'Сначала подтвердите код из письма' });
  }
  if (name.length < 2) return res.status(400).json({ error: 'Укажите имя' });
  if (password.length < 6) return res.status(400).json({ error: 'Пароль не короче 6 символов' });
  const listed = db.prepare('SELECT * FROM allowlist WHERE phone = ?').get(phone);
  if (!listed) {
    return res.status(403).json({
      error: 'Этого номера нет в списке. Напишите владельцу, чтобы вас добавили.',
      code: 'NOT_LISTED',
    });
  }
  const existing = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (existing && existing.registered_at) {
    return res.status(409).json({ error: 'Этот номер уже зарегистрирован' });
  }
  if (existing) {
    db.prepare('UPDATE users SET email = ?, name = ?, password_hash = ?, registered_at = ? WHERE id = ?').run(
      listed.email,
      name,
      hashPassword(password),
      nowIso(),
      existing.id
    );
  } else {
    db.prepare(
      'INSERT INTO users (phone, email, name, password_hash, registered_at, created_at) VALUES (?, ?, ?, ?, ?, ?)'
    ).run(phone, listed.email, name, hashPassword(password), nowIso(), nowIso());
  }
  clearTicket(phone, 'register');
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  const token = issueUserSession(user.id);
  res.json({ ok: true, token, user: publicUser(user) });
});

app.post('/api/auth/login', (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  const ticket = String((req.body && req.body.ticket) || '');
  const password = String((req.body && req.body.password) || '');
  if (!phone || !readTicket(phone, 'login', ticket)) {
    return res.status(400).json({ error: 'Сначала подтвердите код из письма' });
  }
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (!user || !user.password_hash || !verifyPassword(password, user.password_hash)) {
    return res.status(401).json({ error: 'Неверный пароль' });
  }
  clearTicket(phone, 'login');
  const token = issueUserSession(user.id);
  res.json({ ok: true, token, user: publicUser(user) });
});

app.post('/api/auth/forgot', async (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  if (!phone) return res.status(400).json({ error: 'Введите номер телефона' });
  const listed = db.prepare('SELECT * FROM allowlist WHERE phone = ?').get(phone);
  if (!listed) {
    return res.status(403).json({
      error: 'Этого номера нет в списке. Напишите владельцу, чтобы вас добавили.',
      code: 'NOT_LISTED',
    });
  }
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (!user || !user.registered_at) {
    return res.status(400).json({ error: 'Сначала завершите регистрацию' });
  }
  const result = await createChallenge(phone, 'reset');
  res.json({ ok: true, phone, purpose: 'reset', emailHint: result.emailHint });
});

app.post('/api/auth/reset', (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  const ticket = String((req.body && req.body.ticket) || '');
  const password = String((req.body && req.body.password) || '');
  if (!phone || !readTicket(phone, 'reset', ticket)) {
    return res.status(400).json({ error: 'Сначала подтвердите код из письма' });
  }
  if (password.length < 6) return res.status(400).json({ error: 'Пароль не короче 6 символов' });
  const user = db.prepare('SELECT * FROM users WHERE phone = ?').get(phone);
  if (!user) return res.status(400).json({ error: 'Пользователь не найден' });
  db.prepare('UPDATE users SET password_hash = ? WHERE id = ?').run(hashPassword(password), user.id);
  db.prepare('DELETE FROM sessions WHERE user_id = ?').run(user.id);
  clearTicket(phone, 'reset');
  res.json({ ok: true });
});

app.post('/api/auth/logout', requireUser, (req, res) => {
  db.prepare('DELETE FROM sessions WHERE token_hash = ?').run(sha256(req.token));
  res.json({ ok: true });
});

app.get('/api/me', requireUser, (req, res) => {
  res.json({ user: publicUser(req.user) });
});

app.put('/api/me/key', requireUser, (req, res) => {
  const publicKey = String((req.body && req.body.publicKey) || '').trim();
  if (publicKey.length < 16) return res.status(400).json({ error: 'Нужен открытый ключ устройства' });
  db.prepare('UPDATE users SET public_key = ? WHERE id = ?').run(publicKey, req.user.id);
  res.json({ ok: true });
});

app.get('/api/directory', requireUser, (_req, res) => {
  const users = db
    .prepare(
      `SELECT id, phone, email, name, public_key AS publicKey
       FROM users WHERE registered_at IS NOT NULL
       ORDER BY name COLLATE NOCASE`
    )
    .all();
  res.json({ users });
});

app.post('/api/devices/push-token', requireUser, (req, res) => {
  const token = String((req.body && req.body.token) || '').trim();
  const platform = String((req.body && req.body.platform) || 'android');
  if (!token) return res.status(400).json({ error: 'Нужен токен устройства' });
  db.prepare(
    `INSERT INTO push_tokens (user_id, token, platform, updated_at) VALUES (?, ?, ?, ?)
     ON CONFLICT(user_id, token) DO UPDATE SET platform = excluded.platform, updated_at = excluded.updated_at`
  ).run(req.user.id, token, platform, nowIso());
  res.json({ ok: true, wired: false, note: 'FCM is not connected in this build' });
});

app.get('/api/chats', requireUser, (req, res) => {
  const chats = db
    .prepare(
      `SELECT c.* FROM chats c
       JOIN chat_members m ON m.chat_id = c.id
       WHERE m.user_id = ?
       ORDER BY c.id DESC`
    )
    .all(req.user.id)
    .map((chat) => chatPayload(chat, req.user.id));
  res.json({ chats });
});

app.post('/api/chats/direct', requireUser, (req, res) => {
  const otherId = Number(req.body && req.body.userId);
  if (!otherId || otherId === req.user.id) return res.status(400).json({ error: 'Выберите собеседника' });
  const other = db.prepare('SELECT * FROM users WHERE id = ? AND registered_at IS NOT NULL').get(otherId);
  if (!other) return res.status(404).json({ error: 'Пользователь не найден' });
  const existing = db
    .prepare(
      `SELECT c.* FROM chats c
       JOIN chat_members a ON a.chat_id = c.id AND a.user_id = ?
       JOIN chat_members b ON b.chat_id = c.id AND b.user_id = ?
       WHERE c.kind = 'direct'`
    )
    .get(req.user.id, otherId);
  if (existing) return res.json({ chat: chatPayload(existing, req.user.id) });
  const info = db.prepare('INSERT INTO chats (kind, title, created_by, created_at) VALUES (?, ?, ?, ?)').run(
    'direct',
    null,
    req.user.id,
    nowIso()
  );
  const chatId = Number(info.lastInsertRowid);
  const insertMember = db.prepare('INSERT INTO chat_members (chat_id, user_id, joined_at) VALUES (?, ?, ?)');
  insertMember.run(chatId, req.user.id, nowIso());
  insertMember.run(chatId, otherId, nowIso());
  const chat = db.prepare('SELECT * FROM chats WHERE id = ?').get(chatId);
  res.json({ chat: chatPayload(chat, req.user.id) });
});

app.post('/api/chats/group', requireUser, (req, res) => {
  const title = String((req.body && req.body.title) || '').trim();
  const memberIds = Array.isArray(req.body && req.body.memberIds) ? req.body.memberIds.map(Number) : [];
  if (title.length < 1) return res.status(400).json({ error: 'Укажите название группы' });
  const unique = [...new Set([req.user.id, ...memberIds.filter((id) => id && id !== req.user.id)])];
  if (unique.length < 2) return res.status(400).json({ error: 'Добавьте хотя бы одного участника' });
  for (const id of unique) {
    const user = db.prepare('SELECT id FROM users WHERE id = ? AND registered_at IS NOT NULL').get(id);
    if (!user) return res.status(400).json({ error: 'Можно добавлять только людей из списка' });
  }
  const info = db.prepare('INSERT INTO chats (kind, title, created_by, created_at) VALUES (?, ?, ?, ?)').run(
    'group',
    title,
    req.user.id,
    nowIso()
  );
  const chatId = Number(info.lastInsertRowid);
  const insertMember = db.prepare('INSERT INTO chat_members (chat_id, user_id, joined_at) VALUES (?, ?, ?)');
  for (const id of unique) insertMember.run(chatId, id, nowIso());
  const chat = db.prepare('SELECT * FROM chats WHERE id = ?').get(chatId);
  res.json({ chat: chatPayload(chat, req.user.id) });
});

app.get('/api/chats/:id', requireUser, (req, res) => {
  const chat = db.prepare('SELECT * FROM chats WHERE id = ?').get(Number(req.params.id));
  if (!chat || !memberOf(chat.id, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  res.json({ chat: chatPayload(chat, req.user.id) });
});

app.put('/api/chats/:id/keys', requireUser, (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf(chatId, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  const wraps = Array.isArray(req.body && req.body.wraps) ? req.body.wraps : [];
  const upsert = db.prepare(
    `INSERT INTO chat_key_wraps (chat_id, user_id, wrapped_key, updated_at) VALUES (?, ?, ?, ?)
     ON CONFLICT(chat_id, user_id) DO UPDATE SET wrapped_key = excluded.wrapped_key, updated_at = excluded.updated_at`
  );
  for (const wrap of wraps) {
    const userId = Number(wrap.userId);
    const wrappedKey = String(wrap.wrappedKey || '');
    if (!memberOf(chatId, userId) || wrappedKey.length < 8) continue;
    upsert.run(chatId, userId, wrappedKey, nowIso());
  }
  res.json({ ok: true });
});

app.get('/api/chats/:id/keys/me', requireUser, (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf(chatId, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  const row = db.prepare('SELECT wrapped_key AS wrappedKey FROM chat_key_wraps WHERE chat_id = ? AND user_id = ?').get(
    chatId,
    req.user.id
  );
  res.json({ wrappedKey: row ? row.wrappedKey : null });
});

app.get('/api/chats/:id/messages', requireUser, (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf(chatId, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  const after = Number(req.query.after || 0);
  const messages = db
    .prepare(
      `SELECT id, chat_id AS chatId, sender_id AS senderId, envelope, created_at AS createdAt
       FROM messages WHERE chat_id = ? AND id > ? ORDER BY id ASC LIMIT 200`
    )
    .all(chatId, after);
  res.json({ messages });
});

app.post('/api/chats/:id/messages', requireUser, async (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf(chatId, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  const envelope = req.body && req.body.envelope;
  if (!envelope || typeof envelope !== 'object') {
    return res.status(400).json({ error: 'Нужен зашифрованный конверт' });
  }
  if (!envelope.ciphertext || !envelope.nonce) {
    return res.status(400).json({ error: 'Конверт должен содержать ciphertext и nonce' });
  }
  const stored = JSON.stringify(envelope);
  if (stored.length > 64 * 1024) return res.status(400).json({ error: 'Сообщение слишком большое' });
  const info = db.prepare('INSERT INTO messages (chat_id, sender_id, envelope, created_at) VALUES (?, ?, ?, ?)').run(
    chatId,
    req.user.id,
    stored,
    nowIso()
  );
  const messageId = Number(info.lastInsertRowid);
  const members = db.prepare('SELECT user_id FROM chat_members WHERE chat_id = ? AND user_id != ?').all(chatId, req.user.id);
  for (const member of members) {
    await push.notifyNewMessage({ userId: member.user_id, chatId, messageId });
  }
  const message = db
    .prepare(
      `SELECT id, chat_id AS chatId, sender_id AS senderId, envelope, created_at AS createdAt
       FROM messages WHERE id = ?`
    )
    .get(messageId);
  res.json({ message: { ...message, envelope: JSON.parse(message.envelope) } });
});

app.post('/api/chats/:id/attachments', requireUser, upload.single('file'), (req, res) => {
  const chatId = Number(req.params.id);
  if (!memberOf(chatId, req.user.id)) return res.status(404).json({ error: 'Чат не найден' });
  if (!req.file) return res.status(400).json({ error: 'Нужен зашифрованный файл' });
  const mime = String((req.body && req.body.mime) || 'application/octet-stream');
  const info = db
    .prepare('INSERT INTO attachments (chat_id, uploader_id, mime, ciphertext, created_at) VALUES (?, ?, ?, ?, ?)')
    .run(chatId, req.user.id, mime, req.file.buffer, nowIso());
  res.json({ attachmentId: Number(info.lastInsertRowid) });
});

app.get('/api/attachments/:id', requireUser, (req, res) => {
  const row = db.prepare('SELECT * FROM attachments WHERE id = ?').get(Number(req.params.id));
  if (!row || !memberOf(row.chat_id, req.user.id)) return res.status(404).json({ error: 'Файл не найден' });
  res.setHeader('Content-Type', 'application/octet-stream');
  res.setHeader('X-Pishi-Mime', row.mime);
  res.send(row.ciphertext);
});

app.post('/api/admin/login', (req, res) => {
  const password = String((req.body && req.body.password) || '');
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get('admin_password_hash');
  if (!row || !verifyPassword(password, row.value)) {
    return res.status(401).json({ error: 'Неверный пароль' });
  }
  const token = randomToken();
  db.prepare('INSERT INTO admin_sessions (token_hash, created_at) VALUES (?, ?)').run(sha256(token), nowIso());
  setAdminCookie(res, token);
  res.json({ ok: true });
});

app.post('/api/admin/logout', (req, res) => {
  const token = readCookie(req, ADMIN_COOKIE);
  if (token) db.prepare('DELETE FROM admin_sessions WHERE token_hash = ?').run(sha256(token));
  clearAdminCookie(res);
  res.json({ ok: true });
});

app.get('/api/admin/session', (req, res) => {
  const token = readCookie(req, ADMIN_COOKIE);
  const ok = Boolean(token && db.prepare('SELECT 1 FROM admin_sessions WHERE token_hash = ?').get(sha256(token)));
  res.json({ ok });
});

app.get('/api/admin/projects', requireAdmin, (_req, res) => {
  const projects = db.prepare('SELECT id, slug, name, created_at AS createdAt FROM projects ORDER BY id').all();
  res.json({ projects });
});

app.get('/api/admin/allowlist', requireAdmin, (_req, res) => {
  const entries = db
    .prepare(
      `SELECT a.id, a.phone, a.email, a.created_at AS createdAt,
              u.name AS userName, u.registered_at AS registeredAt
       FROM allowlist a
       LEFT JOIN users u ON u.phone = a.phone
       ORDER BY a.id DESC`
    )
    .all();
  res.json({ entries });
});

app.post('/api/admin/allowlist', requireAdmin, (req, res) => {
  const phone = normalizePhone(req.body && req.body.phone);
  const email = normalizeEmail(req.body && req.body.email);
  if (!phone) return res.status(400).json({ error: 'Введите корректный телефон' });
  if (!email) return res.status(400).json({ error: 'Введите корректную почту' });
  try {
    db.prepare('INSERT INTO allowlist (phone, email, created_at) VALUES (?, ?, ?)').run(phone, email, nowIso());
  } catch (_err) {
    return res.status(409).json({ error: 'Этот телефон уже в списке' });
  }
  const existing = db.prepare('SELECT id FROM users WHERE phone = ?').get(phone);
  if (!existing) {
    db.prepare('INSERT INTO users (phone, email, created_at) VALUES (?, ?, ?)').run(phone, email, nowIso());
  } else {
    db.prepare('UPDATE users SET email = ? WHERE phone = ? AND registered_at IS NULL').run(email, phone);
  }
  res.json({ ok: true, phone, email });
});

app.delete('/api/admin/allowlist/:id', requireAdmin, (req, res) => {
  const id = Number(req.params.id);
  if (!id) return res.status(400).json({ error: 'Укажите запись списка' });
  const entry = db.prepare('SELECT id, phone FROM allowlist WHERE id = ?').get(id);
  if (!entry) return res.status(404).json({ error: 'Этого номера нет в списке' });
  db.prepare('DELETE FROM allowlist WHERE id = ?').run(id);
  res.json({ ok: true, phone: entry.phone });
});

app.post('/api/admin/password', requireAdmin, (req, res) => {
  const current = String((req.body && req.body.current) || '');
  const next = String((req.body && req.body.next) || '');
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get('admin_password_hash');
  if (!row || !verifyPassword(current, row.value)) {
    return res.status(401).json({ error: 'Текущий пароль неверный' });
  }
  if (next.length < 8) return res.status(400).json({ error: 'Новый пароль не короче 8 символов' });
  db.prepare('UPDATE settings SET value = ? WHERE key = ?').run(hashPassword(next), 'admin_password_hash');
  db.prepare('DELETE FROM admin_sessions').run();
  clearAdminCookie(res);
  res.json({ ok: true });
});

app.get('/api/admin/mail-outbox', requireAdmin, (_req, res) => {
  const smtp = mailer.transport === 'smtp';
  res.json({
    transport: smtp ? 'smtp' : 'console-stub',
    note: smtp
      ? 'Коды уходят на привязанную почту. Здесь виден журнал отправки без самих кодов.'
      : 'Письма не отправляются. Коды видны здесь и в журнале сервера.',
    messages: mailer.outbox,
  });
});

app.use('/admin/pishi', express.static(path.join(PUBLIC_DIR, 'admin')));
app.get(['/admin/pishi', '/admin/pishi/'], (_req, res) => {
  res.sendFile(path.join(PUBLIC_DIR, 'admin', 'index.html'));
});

app.get('/', (_req, res) => {
  res.redirect('/admin/pishi');
});

function start(port = PORT) {
  return app.listen(port, '0.0.0.0', () => {
    console.log(`Пиши слушает http://127.0.0.1:${port}`);
    console.log(`Админка: http://127.0.0.1:${port}/admin/pishi`);
    if (boot.created) {
      console.log(`Локальный пароль администратора: ${boot.password}`);
      console.log(
        mailer.transport === 'smtp'
          ? 'Смените его в админке. Коды входа отправляются на привязанную почту.'
          : 'Смените его в админке. SMTP не задан: коды пишутся в журнал и в раздел «Почта».'
      );
    }
  });
}

if (require.main === module) {
  start();
}

module.exports = { app, start, db, mailer, DATA_DIR };
