// Durable Object SQLite database for DeepRead cloud library / accounts.
// Single serialized object keeps counts and uniqueness checks consistent.

const SESSION_MS = 30 * 24 * 3600 * 1000;
// Cloudflare Workers Free/Pro incoming request body limit is 100 MB.
const MAX_BOOK_BYTES = 100 * 1024 * 1024;
const ALLOWED_FORMATS = new Set(['TXT', 'MD', 'EPUB', 'PDF', 'DOCX']);
const encoder = new TextEncoder();

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store' },
  });
}
function fail(status, error, code = '', extra = {}) {
  return json({ ok: false, error, code, ...extra }, status);
}
function b64url(bytes) {
  let bin = '';
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}
function randomToken() {
  const b = new Uint8Array(32);
  crypto.getRandomValues(b);
  return b64url(b);
}
function randomCode() {
  const b = new Uint8Array(4);
  crypto.getRandomValues(b);
  const n = ((b[0] << 24) | (b[1] << 16) | (b[2] << 8) | b[3]) >>> 0;
  return String(n % 1000000).padStart(6, '0');
}
function toB64(bytes) {
  let bin = '';
  for (let i = 0; i < bytes.length; i += 0x8000) {
    bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(bin);
}
function fromB64(s) {
  const bin = atob(s);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}
async function sha256Hex(text) {
  const digest = await crypto.subtle.digest('SHA-256', encoder.encode(text));
  return [...new Uint8Array(digest)].map((b) => b.toString(16).padStart(2, '0')).join('');
}
async function hashPassword(password) {
  const salt = new Uint8Array(16);
  crypto.getRandomValues(salt);
  const iterations = 100000;
  const key = await crypto.subtle.importKey(
    'raw', encoder.encode(password), 'PBKDF2', false, ['deriveBits']
  );
  const bits = await crypto.subtle.deriveBits(
    { name: 'PBKDF2', salt, iterations, hash: 'SHA-256' }, key, 256
  );
  return `pbkdf2_sha256$${iterations}$${toB64(salt)}$${toB64(new Uint8Array(bits))}`;
}
async function verifyPassword(password, stored) {
  const parts = String(stored || '').split('$');
  if (parts.length !== 4 || parts[0] !== 'pbkdf2_sha256') return false;
  const iterations = Number(parts[1]);
  const salt = fromB64(parts[2]);
  const expected = fromB64(parts[3]);
  const key = await crypto.subtle.importKey(
    'raw', encoder.encode(password), 'PBKDF2', false, ['deriveBits']
  );
  const bits = new Uint8Array(await crypto.subtle.deriveBits(
    { name: 'PBKDF2', salt, iterations, hash: 'SHA-256' }, key, 256
  ));
  if (bits.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < bits.length; i++) diff |= bits[i] ^ expected[i];
  return diff === 0;
}
function normalizeEmail(v) {
  return String(v || '').trim().toLowerCase();
}
function normalizeName(v) {
  return String(v || '').trim().replace(/\s+/g, ' ');
}
function emailValid(email) {
  return /^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$/i.test(email);
}
function escapeLike(q) {
  return q.replace(/[\\%_]/g, (m) => '\\' + m);
}
function publicUser(row) {
  return { id: row.id, email: row.email, nickname: row.nickname, createdAt: Number(row.created_at) };
}

export class LibraryState {
  constructor(state, env) {
    this.state = state;
    this.env = env;
    this.sql = state.storage.sql;
    this.sql.exec(`CREATE TABLE IF NOT EXISTS users (
      id TEXT PRIMARY KEY, email TEXT NOT NULL UNIQUE, nickname TEXT NOT NULL,
      password_hash TEXT NOT NULL, created_at INTEGER NOT NULL
    )`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL, expires_at INTEGER NOT NULL,
      created_at INTEGER NOT NULL
    )`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS email_codes (
      email TEXT NOT NULL, purpose TEXT NOT NULL, code_hash TEXT NOT NULL,
      expires_at INTEGER NOT NULL, attempts INTEGER NOT NULL DEFAULT 0,
      created_at INTEGER NOT NULL, PRIMARY KEY (email, purpose)
    )`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS books (
      id TEXT PRIMARY KEY, owner_id TEXT NOT NULL, title TEXT NOT NULL, author TEXT,
      format TEXT NOT NULL, filename TEXT NOT NULL, size INTEGER NOT NULL DEFAULT 0,
      sha256 TEXT, r2_key TEXT NOT NULL, cover_key TEXT, status TEXT NOT NULL DEFAULT 'draft',
      downloads INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL
    )`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS progress (
      user_id TEXT NOT NULL, book_key TEXT NOT NULL, position TEXT NOT NULL,
      progress REAL NOT NULL DEFAULT 0, updated_at INTEGER NOT NULL,
      PRIMARY KEY (user_id, book_key)
    )`);
    this.sql.exec(`CREATE TABLE IF NOT EXISTS rate_limits (
      k TEXT PRIMARY KEY, count INTEGER NOT NULL, reset_at INTEGER NOT NULL
    )`);
    const bookCols = this.sql.exec(`PRAGMA table_info(books)`).toArray();
    if (!bookCols.some((c) => c.name === 'category')) {
      this.sql.exec(`ALTER TABLE books ADD COLUMN category TEXT`);
    }
    this.sql.exec(`CREATE TABLE IF NOT EXISTS categories (
      name TEXT COLLATE NOCASE PRIMARY KEY, created_by TEXT, created_at INTEGER NOT NULL
    )`);
    this.sql.exec(`INSERT OR IGNORE INTO categories (name, created_by, created_at) VALUES ('小说', NULL, 1)`);
    this.sql.exec(`INSERT OR IGNORE INTO categories (name, created_by, created_at) VALUES ('数学', NULL, 2)`);
    this.sql.exec(`CREATE INDEX IF NOT EXISTS books_status_created ON books (status, created_at DESC)`);
    this.sql.exec(`CREATE INDEX IF NOT EXISTS sessions_user ON sessions (user_id)`);
    this.sql.exec(`CREATE INDEX IF NOT EXISTS progress_user ON progress (user_id)`);
  }

  async fetch(request) {
    const url = new URL(request.url);
    let body = {};
    if (request.method !== 'GET' && request.method !== 'HEAD') {
      try { body = await request.json(); } catch { body = {}; }
    }
    try {
      const handler = this.routes[url.pathname];
      if (!handler) return fail(404, '接口不存在', 'NOT_FOUND');
      return await handler.call(this, body, url);
    } catch (e) {
      return fail(500, `服务内部错误：${String(e && e.message ? e.message : e)}`, 'INTERNAL');
    }
  }

  get routes() {
    return {
      '/rate': this.handleRate,
      '/register-code': this.handleRegisterCode,
      '/reset-code': this.handleResetCode,
      '/code-clear': this.handleCodeClear,
      '/register': this.handleRegister,
      '/login': this.handleLogin,
      '/me': this.handleMe,
      '/logout': this.handleLogout,
      '/reset': this.handleReset,
      '/categories/list': this.handleCategoriesList,
      '/books/list': this.handleBooksList,
      '/books/get': this.handleBookGet,
      '/books/init': this.handleBooksInit,
      '/books/upload-check': this.handleUploadCheck,
      '/books/cover-check': this.handleCoverCheck,
      '/books/file-uploaded': this.handleFileUploaded,
      '/books/cover-uploaded': this.handleCoverUploaded,
      '/books/update-meta': this.handleUpdateMeta,
      '/books/complete': this.handleBookComplete,
      '/books/cover': this.handleBookCover,
      '/books/download': this.handleBookDownload,
      '/books/delete': this.handleBookDelete,
      '/progress/get': this.handleProgressGet,
      '/progress/put': this.handleProgressPut,
    };
  }

  consumeRate(keys) {
    const now = Date.now();
    for (const spec of keys) {
      const row = this.sql.exec('SELECT count, reset_at FROM rate_limits WHERE k = ?', spec.k).toArray()[0];
      if (!row || Number(row.reset_at) <= now) {
        this.sql.exec('INSERT OR REPLACE INTO rate_limits (k, count, reset_at) VALUES (?, 1, ?)', spec.k, now + spec.window * 1000);
        continue;
      }
      if (Number(row.count) >= spec.limit) {
        return { ok: false, retryAfter: Math.max(1, Math.ceil((Number(row.reset_at) - now) / 1000)), key: spec.k };
      }
      this.sql.exec('UPDATE rate_limits SET count = count + 1 WHERE k = ?', spec.k);
    }
    return { ok: true };
  }

  handleRate(body) {
    const r = this.consumeRate(body.keys || []);
    return json(r);
  }

  async authUser(token) {
    if (!token) return null;
    const tokenHash = await sha256Hex(String(token));
    const row = this.sql.exec(
      `SELECT u.* FROM sessions s JOIN users u ON u.id = s.user_id
       WHERE s.token_hash = ? AND s.expires_at > ?`, tokenHash, Date.now()
    ).toArray()[0];
    return row || null;
  }

  async createSession(userId) {
    const token = randomToken();
    const now = Date.now();
    this.sql.exec(
      'INSERT INTO sessions (token_hash, user_id, expires_at, created_at) VALUES (?, ?, ?, ?)',
      await sha256Hex(token), userId, now + SESSION_MS, now
    );
    return token;
  }

  async issueCode(email, purpose, ip) {
    const now = Date.now();
    const existing = this.sql.exec(
      'SELECT created_at FROM email_codes WHERE email = ? AND purpose = ?', email, purpose
    ).toArray()[0];
    if (existing && now - Number(existing.created_at) < 60000) {
      return fail(429, '验证码发送太频繁，请稍后再试', 'RATE_LIMITED', {
        retryAfter: Math.ceil((60000 - (now - Number(existing.created_at))) / 1000),
      });
    }
    const rl = this.consumeRate([
      { k: `email-code-email:${email}:${purpose}`, limit: 5, window: 3600 },
      { k: `email-code-ip:${ip || 'unknown'}`, limit: 30, window: 3600 },
    ]);
    if (!rl.ok) return fail(429, '验证码请求太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    const code = randomCode();
    const codeHash = await sha256Hex(`${purpose}:${email}:${code}`);
    this.sql.exec(
      `INSERT OR REPLACE INTO email_codes (email, purpose, code_hash, expires_at, attempts, created_at)
       VALUES (?, ?, ?, ?, 0, ?)`, email, purpose, codeHash, now + 10 * 60000, now
    );
    return json({ ok: true, code, ttl: 600 });
  }

  async handleRegisterCode(body) {
    const email = normalizeEmail(body.email);
    if (!emailValid(email)) return fail(400, '邮箱格式不正确', 'INVALID_EMAIL');
    const exists = this.sql.exec('SELECT id FROM users WHERE email = ?', email).toArray()[0];
    if (exists) return fail(409, '该邮箱已注册，请直接登录', 'EMAIL_EXISTS');
    return await this.issueCode(email, 'register', body.ip);
  }

  async handleResetCode(body) {
    const email = normalizeEmail(body.email);
    if (!emailValid(email)) return fail(400, '邮箱格式不正确', 'INVALID_EMAIL');
    const rl = this.consumeRate([
      { k: `reset-code-ip:${body.ip || 'unknown'}`, limit: 30, window: 3600 },
      { k: `reset-code-email:${email}`, limit: 5, window: 3600 },
    ]);
    if (!rl.ok) return fail(429, '验证码请求太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    const user = this.sql.exec('SELECT id FROM users WHERE email = ?', email).toArray()[0];
    if (!user) return json({ ok: true, exists: false });
    const issued = await this.issueCode(email, 'reset', body.ip);
    // issueCode returns a Response; it's internal here, so use a direct generator when needed.
    if (!issued.ok) return issued;
    const data = await issued.json();
    return json({ ok: true, exists: true, code: data.code, ttl: data.ttl });
  }

  handleCodeClear(body) {
    const email = normalizeEmail(body.email);
    const purpose = String(body.purpose || '');
    if (email && purpose) {
      this.sql.exec('DELETE FROM email_codes WHERE email = ? AND purpose = ?', email, purpose);
    }
    return json({ ok: true });
  }

  async verifyEmailCode(email, purpose, code) {
    const row = this.sql.exec(
      'SELECT * FROM email_codes WHERE email = ? AND purpose = ?', email, purpose
    ).toArray()[0];
    if (!row) return fail(400, '验证码不存在或已失效，请重新获取', 'CODE_INVALID');
    if (Number(row.expires_at) < Date.now()) return fail(400, '验证码已过期，请重新获取', 'CODE_INVALID');
    if (Number(row.attempts) >= 5) return fail(429, '验证码错误次数过多，请重新获取', 'CODE_INVALID');
    const expected = String(row.code_hash);
    const actual = await sha256Hex(`${purpose}:${email}:${String(code || '').trim()}`);
    if (actual !== expected) {
      this.sql.exec('UPDATE email_codes SET attempts = attempts + 1 WHERE email = ? AND purpose = ?', email, purpose);
      return fail(400, '验证码不正确', 'CODE_INVALID');
    }
    return { ok: true };
  }

  async handleRegister(body) {
    const email = normalizeEmail(body.email);
    const password = String(body.password || '');
    let nickname = normalizeName(body.nickname);
    if (!emailValid(email)) return fail(400, '邮箱格式不正确', 'INVALID_EMAIL');
    if (password.length < 8 || password.length > 128) return fail(400, '密码长度需要 8-128 位', 'INVALID_PASSWORD');
    if (nickname.length > 32) return fail(400, '昵称最多 32 个字符', 'INVALID_NICKNAME');
    const rl = this.consumeRate([{ k: `register-ip:${body.ip || 'unknown'}`, limit: 20, window: 3600 }]);
    if (!rl.ok) return fail(429, '注册太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    if (!nickname) nickname = email.split('@')[0].slice(0, 20);
    const codeResult = await this.verifyEmailCode(email, 'register', body.code);
    if (codeResult instanceof Response) return codeResult;
    if (this.sql.exec('SELECT id FROM users WHERE email = ?', email).toArray()[0]) {
      return fail(409, '该邮箱已注册，请直接登录', 'EMAIL_EXISTS');
    }
    let finalNickname = nickname;
    if (this.sql.exec('SELECT id FROM users WHERE lower(nickname) = lower(?)', finalNickname).toArray()[0]) {
      finalNickname = `${nickname.slice(0, 24)}-${randomCode().slice(0, 4)}`;
    }
    const id = crypto.randomUUID();
    const now = Date.now();
    const passwordHash = await hashPassword(password);
    this.sql.exec(
      'INSERT INTO users (id, email, nickname, password_hash, created_at) VALUES (?, ?, ?, ?, ?)',
      id, email, finalNickname, passwordHash, now
    );
    this.sql.exec('DELETE FROM email_codes WHERE email = ? AND purpose = ?', email, 'register');
    const token = await this.createSession(id);
    return json({ ok: true, token, user: { id, email, nickname: finalNickname, createdAt: now } });
  }

  async handleLogin(body) {
    const raw = String(body.account || '').trim();
    const account = raw.toLowerCase();
    const password = String(body.password || '');
    if (!account || !password) return fail(400, '请输入账号和密码', 'INVALID_INPUT');
    const rl = this.consumeRate([
      { k: `login-ip:${body.ip || 'unknown'}`, limit: 60, window: 900 },
      { k: `login-account:${account}`, limit: 20, window: 900 },
    ]);
    if (!rl.ok) return fail(429, '登录尝试太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    const user = this.sql.exec(
      'SELECT * FROM users WHERE lower(email) = ? OR lower(nickname) = ? LIMIT 1', account, account
    ).toArray()[0];
    if (!user || !(await verifyPassword(password, user.password_hash))) {
      return fail(401, '账号或密码错误', 'INVALID_CREDENTIALS');
    }
    const token = await this.createSession(user.id);
    return json({ ok: true, token, user: publicUser(user) });
  }

  async handleMe(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '登录已失效，请重新登录', 'UNAUTHORIZED');
    return json({ ok: true, user: publicUser(user) });
  }

  async handleLogout(body) {
    if (body.token) {
      this.sql.exec('DELETE FROM sessions WHERE token_hash = ?', await sha256Hex(String(body.token)));
    }
    return json({ ok: true });
  }

  async handleReset(body) {
    const email = normalizeEmail(body.email);
    const password = String(body.password || '');
    if (!emailValid(email)) return fail(400, '邮箱格式不正确', 'INVALID_EMAIL');
    if (password.length < 8 || password.length > 128) return fail(400, '密码长度需要 8-128 位', 'INVALID_PASSWORD');
    const codeResult = await this.verifyEmailCode(email, 'reset', body.code);
    if (codeResult instanceof Response) return codeResult;
    const user = this.sql.exec('SELECT id FROM users WHERE email = ?', email).toArray()[0];
    if (!user) return fail(400, '该邮箱尚未注册', 'NOT_REGISTERED');
    this.sql.exec('UPDATE users SET password_hash = ? WHERE id = ?', await hashPassword(password), user.id);
    this.sql.exec('DELETE FROM sessions WHERE user_id = ?', user.id);
    this.sql.exec('DELETE FROM email_codes WHERE email = ? AND purpose = ?', email, 'reset');
    return json({ ok: true });
  }

  async handleBooksList(body) {
    const q = String(body.q || '').trim().slice(0, 60);
    const category = normalizeName(body.category || '').slice(0, 50);
    const limit = Math.max(1, Math.min(100, Number(body.limit) || 60));
    const offset = Math.max(0, Number(body.offset) || 0);
    const like = `%${escapeLike(q)}%`;
    const rows = this.sql.exec(
      `SELECT b.id, b.owner_id, b.title, b.author, b.category, b.format, b.size, b.created_at, b.updated_at,
              (b.cover_key IS NOT NULL) AS has_cover, u.nickname AS owner_nickname
       FROM books b LEFT JOIN users u ON u.id = b.owner_id
       WHERE b.status = 'ready' AND (? = '' OR b.title LIKE ? ESCAPE '\\' OR IFNULL(b.author, '') LIKE ? ESCAPE '\\')
         AND (? = '' OR IFNULL(b.category, '') = ? COLLATE NOCASE)
       ORDER BY b.created_at DESC LIMIT ? OFFSET ?`,
      q, like, like, category, category, limit, offset
    ).toArray();
    const total = Number(this.sql.exec(
      `SELECT COUNT(*) AS c FROM books WHERE status = 'ready' AND (? = '' OR title LIKE ? ESCAPE '\\' OR IFNULL(author, '') LIKE ? ESCAPE '\\') AND (? = '' OR IFNULL(category, '') = ? COLLATE NOCASE)`,
      q, like, like, category, category
    ).toArray()[0].c);
    return json({
      ok: true,
      total,
      books: rows.map((r) => ({
        id: r.id,
        title: r.title,
        author: r.author || null,
        category: r.category || null,
        format: r.format,
        size: Number(r.size),
        createdAt: Number(r.created_at),
        updatedAt: Number(r.updated_at || 0),
        ownerId: r.owner_id || null,
        ownerNickname: r.owner_nickname || null,
        hasCover: Number(r.has_cover) === 1,
      })),
    });
  }

  async handleBooksInit(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const title = normalizeName(body.title).slice(0, 200);
    const author = normalizeName(body.author).slice(0, 100);
    const format = String(body.format || '').toUpperCase();
    const size = Number(body.size);
    const filename = String(body.filename || '').replace(/[\\/:*?"<>|\r\n]/g, '_').slice(0, 180) || `book.${format.toLowerCase()}`;
    if (!title) return fail(400, '书名不能为空', 'INVALID_TITLE');
    if (!ALLOWED_FORMATS.has(format)) return fail(400, '不支持的图书格式', 'INVALID_FORMAT');
    if (!Number.isInteger(size) || size <= 0 || size > MAX_BOOK_BYTES) {
      return fail(413, '文件大小需要在 1 字节到 100MB 之间（Cloudflare 请求体上限）', 'FILE_TOO_LARGE');
    }
    const resolved = this.resolveCategory(body.category, user.id);
    if (resolved.error) return resolved.error;
    const rl = this.consumeRate([
      { k: `upload-user-hour:${user.id}`, limit: 20, window: 3600 },
      { k: `upload-ip-hour:${body.ip || 'unknown'}`, limit: 40, window: 3600 },
    ]);
    if (!rl.ok) return fail(429, '上传太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    const id = crypto.randomUUID();
    const now = Date.now();
    this.sql.exec(
      `INSERT INTO books (id, owner_id, title, author, category, format, filename, size, sha256, r2_key, status, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, ?, 'draft', ?, ?)`,
      id, user.id, title, author || null, resolved.name, format, filename, String(body.sha256 || '').toLowerCase().slice(0, 64),
      `books/${id}/file`, now, now
    );
    return json({ ok: true, id });
  }

  resolveCategory(raw, userId) {
    const name = normalizeName(raw).slice(0, 50);
    if (!name) return { error: fail(400, '请选择或填写图书分类', 'CATEGORY_REQUIRED') };
    const existing = this.sql.exec(
      'SELECT name FROM categories WHERE name = ? COLLATE NOCASE', name
    ).toArray()[0];
    if (existing) return { name: existing.name };
    this.sql.exec(
      'INSERT INTO categories (name, created_by, created_at) VALUES (?, ?, ?)',
      name, userId, Date.now()
    );
    return { name };
  }

  async handleCategoriesList() {
    const rows = this.sql.exec(
      'SELECT name FROM categories ORDER BY created_at ASC, name ASC'
    ).toArray();
    return json({ ok: true, categories: rows.map((r) => r.name) });
  }

  async handleBookGet(body) {
    const row = this.sql.exec(
      `SELECT b.*, u.nickname AS owner_nickname
       FROM books b LEFT JOIN users u ON u.id = b.owner_id
       WHERE b.id = ? AND b.status = 'ready'`,
      String(body.id || '')
    ).toArray()[0];
    if (!row) return fail(404, '图书不存在', 'BOOK_NOT_FOUND');
    return json({ ok: true, book: this.mapBook(row) });
  }

  async findOwnedBook(user, id) {
    const book = this.sql.exec('SELECT * FROM books WHERE id = ?', String(id || '')).toArray()[0];
    if (!book) return { error: fail(404, '图书不存在', 'BOOK_NOT_FOUND') };
    if (book.owner_id !== user.id) return { error: fail(403, '只能操作自己上传的图书', 'FORBIDDEN') };
    return { book };
  }

  async handleUploadCheck(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    if (owned.book.status !== 'draft') return fail(409, '该图书已上传完成', 'ALREADY_READY');
    return json({ ok: true, r2Key: owned.book.r2_key, coverKey: `books/${owned.book.id}/cover` });
  }

  async handleCoverCheck(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    return json({ ok: true, coverKey: `books/${owned.book.id}/cover` });
  }

  async handleUpdateMeta(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    const now = Date.now();
    if (Object.prototype.hasOwnProperty.call(body, 'author')) {
      const author = normalizeName(body.author).slice(0, 100);
      this.sql.exec('UPDATE books SET author = ?, updated_at = ? WHERE id = ?', author || null, now, owned.book.id);
    }
    if (Object.prototype.hasOwnProperty.call(body, 'category')) {
      const resolved = this.resolveCategory(body.category, user.id);
      if (resolved.error) return resolved.error;
      this.sql.exec('UPDATE books SET category = ?, updated_at = ? WHERE id = ?', resolved.name, now, owned.book.id);
    }
    const row = this.sql.exec(
      `SELECT b.*, u.nickname AS owner_nickname FROM books b LEFT JOIN users u ON u.id = b.owner_id WHERE b.id = ?`,
      owned.book.id
    ).toArray()[0];
    return json({ ok: true, book: this.mapBook(row) });
  }

  async handleFileUploaded(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    const size = Number(body.size);
    if (!Number.isInteger(size) || size <= 0 || size > MAX_BOOK_BYTES) return fail(413, '文件大小无效', 'FILE_TOO_LARGE');
    this.sql.exec('UPDATE books SET size = ?, updated_at = ? WHERE id = ?', size, Date.now(), owned.book.id);
    return json({ ok: true });
  }

  async handleCoverUploaded(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    const coverKey = `books/${owned.book.id}/cover`;
    this.sql.exec('UPDATE books SET cover_key = ?, updated_at = ? WHERE id = ?', coverKey, Date.now(), owned.book.id);
    const row = this.sql.exec(
      `SELECT b.*, u.nickname AS owner_nickname FROM books b LEFT JOIN users u ON u.id = b.owner_id WHERE b.id = ?`,
      owned.book.id
    ).toArray()[0];
    return json({ ok: true, book: this.mapBook(row) });
  }

  async handleBookComplete(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    if (Number(owned.book.size) <= 0) return fail(400, '文件尚未上传完成', 'NO_FILE');
    if (owned.book.status !== 'ready') {
      this.sql.exec(`UPDATE books SET status = 'ready', updated_at = ? WHERE id = ?`, Date.now(), owned.book.id);
    }
    const book = this.sql.exec(
      `SELECT b.*, u.nickname AS owner_nickname FROM books b LEFT JOIN users u ON u.id = b.owner_id WHERE b.id = ?`,
      owned.book.id
    ).toArray()[0];
    return json({ ok: true, book: this.mapBook(book) });
  }

  mapBook(r) {
    return {
      id: r.id,
      title: r.title,
      author: r.author || null,
      category: r.category || null,
      format: r.format,
      size: Number(r.size),
      createdAt: Number(r.created_at),
      updatedAt: Number(r.updated_at || 0),
      ownerId: r.owner_id || null,
      ownerNickname: r.owner_nickname || null,
      hasCover: !!r.cover_key,
    };
  }

  async handleBookCover(body) {
    const row = this.sql.exec('SELECT cover_key, status FROM books WHERE id = ?', String(body.id || '')).toArray()[0];
    if (!row || row.status !== 'ready' || !row.cover_key) return json({ ok: true, coverKey: null });
    return json({ ok: true, coverKey: row.cover_key });
  }

  async handleBookDownload(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const rl = this.consumeRate([
      { k: `download-user-hour:${user.id}`, limit: 60, window: 3600 },
      { k: `download-user-day:${user.id}`, limit: 200, window: 86400 },
      { k: `download-ip-hour:${body.ip || 'unknown'}`, limit: 120, window: 3600 },
    ]);
    if (!rl.ok) return fail(429, '下载太频繁，请稍后再试', 'RATE_LIMITED', { retryAfter: rl.retryAfter });
    const book = this.sql.exec(
      `SELECT * FROM books WHERE id = ? AND status = 'ready'`, String(body.id || '')
    ).toArray()[0];
    if (!book) return fail(404, '图书不存在或尚未开放下载', 'BOOK_NOT_FOUND');
    this.sql.exec('UPDATE books SET downloads = downloads + 1 WHERE id = ?', book.id);
    return json({
      ok: true,
      r2Key: book.r2_key,
      filename: book.filename,
      size: Number(book.size),
      format: book.format,
      title: book.title,
      author: book.author || null,
    });
  }

  async handleBookDelete(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const owned = await this.findOwnedBook(user, body.id);
    if (owned.error) return owned.error;
    this.sql.exec('DELETE FROM books WHERE id = ?', owned.book.id);
    return json({ ok: true, r2Key: owned.book.r2_key, coverKey: owned.book.cover_key || null });
  }

  async handleProgressGet(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const rows = this.sql.exec(
      'SELECT book_key, position, progress, updated_at FROM progress WHERE user_id = ?', user.id
    ).toArray();
    return json({
      ok: true,
      items: rows.map((r) => ({
        bookKey: r.book_key, position: r.position, progress: Number(r.progress), updatedAt: Number(r.updated_at),
      })),
    });
  }

  async handleProgressPut(body) {
    const user = await this.authUser(body.token);
    if (!user) return fail(401, '请先登录', 'UNAUTHORIZED');
    const bookKey = String(body.bookKey || '').trim().slice(0, 200);
    const position = String(body.position || '').trim().slice(0, 200);
    const progress = Math.max(0, Math.min(1, Number(body.progress) || 0));
    if (!bookKey || !position) return fail(400, '进度参数不完整', 'INVALID_INPUT');
    const now = Date.now();
    const existing = this.sql.exec(
      'SELECT updated_at FROM progress WHERE user_id = ? AND book_key = ?', user.id, bookKey
    ).toArray()[0];
    if (existing && Number(existing.updated_at) > now + 60000) {
      // ignore obviously future timestamps; normal path updates
    }
    this.sql.exec(
      `INSERT INTO progress (user_id, book_key, position, progress, updated_at) VALUES (?, ?, ?, ?, ?)
       ON CONFLICT(user_id, book_key) DO UPDATE SET position = excluded.position, progress = excluded.progress, updated_at = excluded.updated_at
       WHERE excluded.updated_at >= progress.updated_at`,
      user.id, bookKey, position, progress, now
    );
    return json({ ok: true, updatedAt: now });
  }

}
