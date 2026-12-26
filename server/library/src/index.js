import { LibraryState } from './library_do.js';
import { sendMail } from './smtp.js';

export { LibraryState };

// Cloudflare Workers Free/Pro incoming request body limit is 100 MB.
const MAX_BOOK_BYTES = 100 * 1024 * 1024;
const MAX_COVER_BYTES = 2 * 1024 * 1024;
const CORS = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': 'authorization,content-type',
  'access-control-allow-methods': 'GET,POST,PUT,DELETE,OPTIONS',
};
const JSON_HEADERS = {
  'content-type': 'application/json; charset=utf-8',
  'cache-control': 'no-store',
  ...CORS,
};

function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: JSON_HEADERS });
}
function fail(status, error, code = '', extra = {}) {
  return json({ ok: false, error, code, ...extra }, status);
}

function tokenOf(request) {
  const raw = request.headers.get('authorization') || '';
  return raw.toLowerCase().startsWith('bearer ') ? raw.slice(7).trim() : '';
}
function ipOf(request) {
  return request.headers.get('cf-connecting-ip') || '0.0.0.0';
}
function clientIp(request) {
  return ipOf(request);
}

async function doJson(env, path, body) {
  const stub = env.LIBRARY.get(env.LIBRARY.idFromName('library-main'));
  const res = await stub.fetch(`https://library.internal${path}`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify(body || {}),
  });
  const text = await res.text();
  let data = null;
  try { data = JSON.parse(text); } catch { data = { ok: false, error: '后端返回格式错误' }; }
  return { status: res.status, data };
}

function decorateBook(book, origin) {
  return {
    ...book,
    coverUrl: book && book.hasCover
      ? `${origin}/api/books/${encodeURIComponent(book.id)}/cover?v=${book.updatedAt || 0}`
      : null,
    downloadUrl: book ? `${origin}/api/books/${encodeURIComponent(book.id)}/download` : null,
  };
}

async function sendCodeMail(env, { to, purpose, code }) {
  const isReset = purpose === 'reset';
  const subject = isReset ? '【DeepRead】找回密码验证码' : '【DeepRead】注册验证码';
  const text = [
    '你好，',
    '',
    isReset
      ? `你正在找回 DeepRead 账号密码，验证码：${code}（10 分钟内有效）。`
      : `你正在注册 DeepRead 账号，验证码：${code}（10 分钟内有效）。`,
    '如果这不是你本人的操作，请忽略这封邮件。',
    '',
    'DeepRead 图书馆',
  ].join('\r\n');
  await sendMail(env, { to, subject, text });
}

async function handleRegisterCode(request, env) {
  const body = await request.json().catch(() => ({}));
  const email = String(body.email || '').trim().toLowerCase();
  const r = await doJson(env, '/register-code', { email, ip: ipOf(request) });
  if (r.status !== 200) return json(r.data, r.status);
  try {
    await sendCodeMail(env, { to: email, purpose: 'register', code: r.data.code });
  } catch (e) {
    await doJson(env, '/code-clear', { email, purpose: 'register' });
    return fail(502, '验证码邮件发送失败，请稍后重试', 'MAIL_FAILED');
  }
  return json({ ok: true, message: '验证码已发送到邮箱' });
}

async function handleResetCode(request, env) {
  const body = await request.json().catch(() => ({}));
  const email = String(body.email || '').trim().toLowerCase();
  const r = await doJson(env, '/reset-code', { email, ip: ipOf(request) });
  if (r.status !== 200) return json(r.data, r.status);
  if (!r.data.exists) return json({ ok: true, message: '如果该邮箱已注册，验证码会发送到邮箱' });
  try {
    await sendCodeMail(env, { to: email, purpose: 'reset', code: r.data.code });
  } catch (e) {
    await doJson(env, '/code-clear', { email, purpose: 'reset' });
    return fail(502, '验证码邮件发送失败，请稍后重试', 'MAIL_FAILED');
  }
  return json({ ok: true, message: '如果该邮箱已注册，验证码会发送到邮箱' });
}

async function handleBookCover(request, env, id) {
  const r = await doJson(env, '/books/cover', { id });
  if (r.status !== 200 || !r.data.coverKey) return new Response('Not found', { status: 404, headers: CORS });
  const obj = await env.BUCKET.get(r.data.coverKey);
  if (!obj || !obj.body) return new Response('Not found', { status: 404, headers: CORS });
  return new Response(obj.body, {
    status: 200,
    headers: {
      'content-type': (obj.httpMetadata && obj.httpMetadata.contentType) || 'image/jpeg',
      'cache-control': 'public, max-age=31536000, immutable',
      'x-content-type-options': 'nosniff',
      etag: obj.etag || '',
      ...CORS,
    },
  });
}

async function handleUploadFile(request, env, id, token) {
  const check = await doJson(env, '/books/upload-check', { token, id });
  if (check.status !== 200) return json(check.data, check.status);
  const declared = Number(request.headers.get('content-length') || 0);
  if (declared > MAX_BOOK_BYTES) return fail(413, '文件太大，最多 100MB（Cloudflare 请求体上限）', 'FILE_TOO_LARGE');
  if (!request.body) return fail(400, '缺少文件内容', 'EMPTY_FILE');
  const put = await env.BUCKET.put(check.data.r2Key, request.body, {
    httpMetadata: { contentType: 'application/octet-stream' },
  });
  const size = Number(put.size || declared || 0);
  if (size <= 0) return fail(400, '文件为空', 'EMPTY_FILE');
  const done = await doJson(env, '/books/file-uploaded', { token, id, size });
  if (done.status !== 200) {
    await env.BUCKET.delete(check.data.r2Key).catch(() => {});
    return json(done.data, done.status);
  }
  return json({ ok: true, size });
}

async function handleUploadCover(request, env, id, token) {
  const check = await doJson(env, '/books/cover-check', { token, id });
  if (check.status !== 200) return json(check.data, check.status);
  const type = (request.headers.get('content-type') || '').split(';')[0].trim().toLowerCase();
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(type)) return fail(400, '封面仅支持 JPG/PNG/WebP', 'INVALID_COVER');
  const buf = await request.arrayBuffer();
  if (buf.byteLength <= 0 || buf.byteLength > MAX_COVER_BYTES) return fail(413, '封面过大，最多 2MB', 'COVER_TOO_LARGE');
  await env.BUCKET.put(check.data.coverKey, buf, { httpMetadata: { contentType: type } });
  const done = await doJson(env, '/books/cover-uploaded', { token, id });
  if (done.status !== 200) return json(done.data, done.status);
  const origin = new URL(request.url).origin;
  return json({ ok: true, book: decorateBook(done.data.book, origin) });
}

async function handleDownload(request, env, id, token) {
  if (request.method === 'HEAD') {
    const check = await doJson(env, '/books/download', { token, id, ip: ipOf(request) });
    if (check.status !== 200) return json(check.data, check.status);
    const head = await env.BUCKET.head(check.data.r2Key);
    if (!head) return fail(404, '文件不存在', 'FILE_MISSING');
    return new Response(null, { status: 200, headers: downloadHeaders(check.data, head.size) });
  }
  const meta = await doJson(env, '/books/download', { token, id, ip: ipOf(request) });
  if (meta.status !== 200) return json(meta.data, meta.status);
  const obj = await env.BUCKET.get(meta.data.r2Key);
  if (!obj || !obj.body) return fail(502, '文件读取失败，请稍后再试', 'READ_FAILED');
  return new Response(obj.body, { status: 200, headers: downloadHeaders(meta.data, obj.size) });
}

function downloadHeaders(meta, size) {
  const mime = {
    TXT: 'text/plain; charset=utf-8',
    MD: 'text/markdown; charset=utf-8',
    EPUB: 'application/epub+zip',
    PDF: 'application/pdf',
    DOCX: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  }[String(meta.format || '').toUpperCase()] || 'application/octet-stream';
  const safeName = String(meta.filename || `${meta.title}.${String(meta.format || 'txt').toLowerCase()}`)
    .replace(/[\r\n"]/g, '_');
  return {
    'content-type': mime,
    'content-length': String(size || 0),
    'content-disposition': `attachment; filename*=UTF-8''${encodeURIComponent(safeName)}`,
    'cache-control': 'private, no-store',
    'x-content-type-options': 'nosniff',
    ...CORS,
  };
}

async function route(request, env) {
  if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });
  const url = new URL(request.url);
  const path = url.pathname;
  const method = request.method.toUpperCase();
  const origin = url.origin;

  if (path === '/api/health' && method === 'GET') return json({ ok: true, service: 'deepread-library' });

  if (path === '/api/auth/register/code' && method === 'POST') return handleRegisterCode(request, env);
  if (path === '/api/auth/reset/code' && method === 'POST') return handleResetCode(request, env);
  if (path === '/api/auth/register' && method === 'POST') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/register', { ...body, ip: ipOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/auth/login' && method === 'POST') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/login', { ...body, ip: ipOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/auth/me' && method === 'GET') {
    const r = await doJson(env, '/me', { token: tokenOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/auth/logout' && method === 'POST') {
    const r = await doJson(env, '/logout', { token: tokenOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/auth/reset' && method === 'POST') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/reset', body);
    return json(r.data, r.status);
  }

  if (path === '/api/categories' && method === 'GET') {
    const r = await doJson(env, '/categories/list', {});
    return json(r.data, r.status);
  }
  if (path === '/api/books' && method === 'GET') {
    const r = await doJson(env, '/books/list', {
      q: url.searchParams.get('q') || '',
      category: url.searchParams.get('category') || '',
      limit: url.searchParams.get('limit') || 60,
      offset: url.searchParams.get('offset') || 0,
    });
    if (r.status === 200 && Array.isArray(r.data.books)) {
      r.data.books = r.data.books.map((b) => decorateBook(b, origin));
    }
    return json(r.data, r.status);
  }
  if (path === '/api/books/init' && method === 'POST') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/books/init', { ...body, token: tokenOf(request), ip: ipOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/progress' && method === 'GET') {
    const r = await doJson(env, '/progress/get', { token: tokenOf(request) });
    return json(r.data, r.status);
  }
  if (path === '/api/progress' && method === 'PUT') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/progress/put', { ...body, token: tokenOf(request) });
    return json(r.data, r.status);
  }

  let m = path.match(/^\/api\/books\/([^/]+)\/cover$/);
  if (m) {
    const id = decodeURIComponent(m[1]);
    if (method === 'GET') return handleBookCover(request, env, id);
    if (method === 'PUT') return handleUploadCover(request, env, id, tokenOf(request));
  }
  m = path.match(/^\/api\/books\/([^/]+)\/file$/);
  if (m && method === 'PUT') return handleUploadFile(request, env, decodeURIComponent(m[1]), tokenOf(request));
  m = path.match(/^\/api\/books\/([^/]+)\/complete$/);
  if (m && method === 'POST') {
    const r = await doJson(env, '/books/complete', { token: tokenOf(request), id: decodeURIComponent(m[1]) });
    if (r.status === 200 && r.data.book) r.data.book = decorateBook(r.data.book, origin);
    return json(r.data, r.status);
  }
  m = path.match(/^\/api\/books\/([^/]+)\/meta$/);
  if (m && method === 'POST') {
    const body = await request.json().catch(() => ({}));
    const r = await doJson(env, '/books/update-meta', {
      token: tokenOf(request),
      id: decodeURIComponent(m[1]),
      author: body.author,
      category: body.category,
    });
    if (r.status === 200 && r.data.book) r.data.book = decorateBook(r.data.book, origin);
    return json(r.data, r.status);
  }
  m = path.match(/^\/api\/books\/([^/]+)\/download$/);
  if (m) return handleDownload(request, env, decodeURIComponent(m[1]), tokenOf(request));
  m = path.match(/^\/api\/books\/([^/]+)$/);
  if (m && method === 'GET') {
    const r = await doJson(env, '/books/get', { id: decodeURIComponent(m[1]) });
    if (r.status === 200 && r.data.book) r.data.book = decorateBook(r.data.book, origin);
    return json(r.data, r.status);
  }
  if (m && method === 'DELETE') {
    const r = await doJson(env, '/books/delete', { token: tokenOf(request), id: decodeURIComponent(m[1]) });
    if (r.status === 200) {
      if (r.data.r2Key) await env.BUCKET.delete(r.data.r2Key).catch(() => {});
      if (r.data.coverKey) await env.BUCKET.delete(r.data.coverKey).catch(() => {});
    }
    return json({ ok: r.data.ok, error: r.data.error, code: r.data.code }, r.status);
  }

  return fail(404, '接口不存在', 'NOT_FOUND');
}

export default {
  async fetch(request, env, ctx) {
    try {
      return await route(request, env);
    } catch (e) {
      return fail(500, `服务暂时不可用：${String(e && e.message ? e.message : e)}`, 'INTERNAL');
    }
  },
};
