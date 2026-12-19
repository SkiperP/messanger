const fs = require('fs');
const path = require('path');
const Database = require('better-sqlite3');
const { hashPassword } = require('./crypto-util');

function openDatabase(dbPath) {
  fs.mkdirSync(path.dirname(dbPath), { recursive: true });
  const db = new Database(dbPath);
  db.pragma('journal_mode = WAL');
  db.pragma('foreign_keys = ON');
  migrate(db);
  return db;
}

function migrate(db) {
  db.exec(`
    CREATE TABLE IF NOT EXISTS settings (
      key TEXT PRIMARY KEY,
      value TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS projects (
      id INTEGER PRIMARY KEY,
      slug TEXT NOT NULL UNIQUE,
      name TEXT NOT NULL,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS allowlist (
      id INTEGER PRIMARY KEY,
      phone TEXT NOT NULL UNIQUE,
      email TEXT NOT NULL,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS users (
      id INTEGER PRIMARY KEY,
      phone TEXT NOT NULL UNIQUE,
      email TEXT NOT NULL,
      name TEXT,
      password_hash TEXT,
      registered_at TEXT,
      public_key TEXT,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS challenges (
      id INTEGER PRIMARY KEY,
      phone TEXT NOT NULL,
      purpose TEXT NOT NULL,
      code_hash TEXT NOT NULL,
      expires_at INTEGER NOT NULL,
      consumed INTEGER NOT NULL DEFAULT 0,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY,
      user_id INTEGER NOT NULL,
      created_at TEXT NOT NULL,
      FOREIGN KEY (user_id) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS admin_sessions (
      token_hash TEXT PRIMARY KEY,
      created_at TEXT NOT NULL
    );

    CREATE TABLE IF NOT EXISTS chats (
      id INTEGER PRIMARY KEY,
      kind TEXT NOT NULL,
      title TEXT,
      created_by INTEGER NOT NULL,
      created_at TEXT NOT NULL,
      FOREIGN KEY (created_by) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS chat_members (
      chat_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      joined_at TEXT NOT NULL,
      PRIMARY KEY (chat_id, user_id),
      FOREIGN KEY (chat_id) REFERENCES chats(id),
      FOREIGN KEY (user_id) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS chat_key_wraps (
      chat_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      wrapped_key TEXT NOT NULL,
      updated_at TEXT NOT NULL,
      PRIMARY KEY (chat_id, user_id),
      FOREIGN KEY (chat_id) REFERENCES chats(id),
      FOREIGN KEY (user_id) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS attachments (
      id INTEGER PRIMARY KEY,
      chat_id INTEGER NOT NULL,
      uploader_id INTEGER NOT NULL,
      mime TEXT NOT NULL,
      ciphertext BLOB NOT NULL,
      created_at TEXT NOT NULL,
      FOREIGN KEY (chat_id) REFERENCES chats(id),
      FOREIGN KEY (uploader_id) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS messages (
      id INTEGER PRIMARY KEY,
      chat_id INTEGER NOT NULL,
      sender_id INTEGER NOT NULL,
      envelope TEXT NOT NULL,
      created_at TEXT NOT NULL,
      FOREIGN KEY (chat_id) REFERENCES chats(id),
      FOREIGN KEY (sender_id) REFERENCES users(id)
    );

    CREATE TABLE IF NOT EXISTS push_tokens (
      user_id INTEGER NOT NULL,
      token TEXT NOT NULL,
      platform TEXT NOT NULL,
      updated_at TEXT NOT NULL,
      PRIMARY KEY (user_id, token),
      FOREIGN KEY (user_id) REFERENCES users(id)
    );
  `);

  const project = db.prepare('SELECT id FROM projects WHERE slug = ?').get('pishi');
  if (!project) {
    db.prepare('INSERT INTO projects (slug, name, created_at) VALUES (?, ?, ?)').run(
      'pishi',
      'Пиши',
      new Date().toISOString()
    );
  }
}

function ensureAdminPassword(db, explicitPassword) {
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get('admin_password_hash');
  if (row) return { created: false, password: null };
  const password = explicitPassword || process.env.PISHI_ADMIN_PASSWORD || 'pishi-local-admin';
  db.prepare('INSERT INTO settings (key, value) VALUES (?, ?)').run(
    'admin_password_hash',
    hashPassword(password)
  );
  return { created: true, password };
}

module.exports = { openDatabase, ensureAdminPassword };
