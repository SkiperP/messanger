const loginView = document.getElementById('loginView');
const appView = document.getElementById('appView');
const logoutBtn = document.getElementById('logoutBtn');
const projectPanel = document.getElementById('projectPanel');

async function api(path, options = {}) {
  const response = await fetch(path, {
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(data.error || 'Ошибка запроса');
    error.status = response.status;
    throw error;
  }
  return data;
}

function show(el, on) {
  el.hidden = !on;
}

function setError(id, message) {
  const el = document.getElementById(id);
  el.textContent = message || '';
  el.hidden = !message;
}

async function refreshSession() {
  const session = await api('/api/admin/session');
  show(loginView, !session.ok);
  show(appView, session.ok);
  show(logoutBtn, session.ok);
  if (session.ok) await loadApp();
}

async function loadApp() {
  const { projects } = await api('/api/admin/projects');
  const list = document.getElementById('projectList');
  list.replaceChildren();
  for (const project of projects) {
    const button = document.createElement('button');
    button.className = 'project';
    button.type = 'button';
    const name = document.createElement('strong');
    name.textContent = project.name;
    const meta = document.createElement('span');
    meta.className = 'bd-mono';
    meta.textContent = project.slug;
    button.append(name, meta);
    button.addEventListener('click', () => openProject(project));
    list.append(button);
  }
}

async function openProject(project) {
  if (project.slug !== 'pishi') return;
  show(projectPanel, true);
  await Promise.all([loadAllowlist(), loadMail()]);
}

async function loadAllowlist() {
  const { entries } = await api('/api/admin/allowlist');
  const body = document.getElementById('allowBody');
  body.replaceChildren();
  if (!entries.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 4;
    cell.textContent = 'Пока никого нет.';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const entry of entries) {
    const row = document.createElement('tr');
    const phoneCell = document.createElement('td');
    phoneCell.className = 'allow-phone';
    phoneCell.textContent = entry.phone;
    const emailCell = document.createElement('td');
    emailCell.className = 'allow-email';
    emailCell.textContent = entry.email;
    const statusCell = document.createElement('td');
    statusCell.textContent = entry.registeredAt ? (entry.userName || 'зарегистрирован') : 'ждёт регистрацию';
    row.append(phoneCell, emailCell, statusCell);
    const action = document.createElement('td');
    action.className = 'allow-actions';
    const remove = document.createElement('button');
    remove.className = 'bd-button light allow-remove';
    remove.type = 'button';
    remove.textContent = 'Удалить';
    remove.setAttribute('aria-label', `Удалить ${entry.phone}`);
    remove.addEventListener('click', () => removeAllowlistEntry(entry));
    action.append(remove);
    row.append(action);
    body.append(row);
  }
}

async function removeAllowlistEntry(entry) {
  setError('allowError', '');
  setError('allowOk', '');
  try {
    const result = await api(`/api/admin/allowlist/${entry.id}`, { method: 'DELETE' });
    document.getElementById('allowOk').hidden = false;
    document.getElementById('allowOk').textContent = `Удалён ${result.phone}`;
    await loadAllowlist();
  } catch (err) {
    setError('allowError', err.message);
  }
}

async function loadMail() {
  const data = await api('/api/admin/mail-outbox');
  document.getElementById('mailNote').textContent = data.note;
  const body = document.getElementById('mailBody');
  body.replaceChildren();
  if (!data.messages.length) {
    const row = document.createElement('tr');
    const cell = document.createElement('td');
    cell.colSpan = 4;
    cell.textContent = 'Кодов пока не было.';
    row.append(cell);
    body.append(row);
    return;
  }
  for (const message of data.messages) {
    const row = document.createElement('tr');
    for (const value of [message.at, message.to, message.purpose, message.code]) {
      const cell = document.createElement('td');
      cell.textContent = value;
      row.append(cell);
    }
    body.append(row);
  }
}

document.getElementById('loginForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  setError('loginError', '');
  try {
    await api('/api/admin/login', {
      method: 'POST',
      body: JSON.stringify({ password: document.getElementById('loginPassword').value }),
    });
    await refreshSession();
  } catch (err) {
    setError('loginError', err.message);
  }
});

logoutBtn.addEventListener('click', async () => {
  await api('/api/admin/logout', { method: 'POST', body: '{}' });
  document.getElementById('loginPassword').value = '';
  show(projectPanel, false);
  await refreshSession();
});

document.getElementById('allowForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  setError('allowError', '');
  setError('allowOk', '');
  try {
    const result = await api('/api/admin/allowlist', {
      method: 'POST',
      body: JSON.stringify({
        phone: document.getElementById('phoneInput').value,
        email: document.getElementById('emailInput').value,
      }),
    });
    document.getElementById('allowOk').hidden = false;
    document.getElementById('allowOk').textContent = `Добавлен ${result.phone}`;
    document.getElementById('phoneInput').value = '';
    document.getElementById('emailInput').value = '';
    await loadAllowlist();
  } catch (err) {
    setError('allowError', err.message);
  }
});

document.getElementById('passwordForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  setError('passwordError', '');
  try {
    await api('/api/admin/password', {
      method: 'POST',
      body: JSON.stringify({
        current: document.getElementById('currentPassword').value,
        next: document.getElementById('nextPassword').value,
      }),
    });
    document.getElementById('loginPassword').value = '';
    document.getElementById('currentPassword').value = '';
    document.getElementById('nextPassword').value = '';
    show(projectPanel, false);
    await refreshSession();
  } catch (err) {
    setError('passwordError', err.message);
  }
});

refreshSession().catch(() => {
  show(loginView, true);
});
