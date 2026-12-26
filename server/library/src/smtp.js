// Minimal SMTP-over-TLS client for Cloudflare Workers (163 SMTP uses port 465 implicit TLS).
// Uses `cloudflare:sockets` connect(); never wraps the socket in a stream transform.
import { connect } from 'cloudflare:sockets';

const encoder = new TextEncoder();
const decoder = new TextDecoder();

function bytesToBase64(bytes) {
  let binary = '';
  const chunk = 0x8000;
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk));
  }
  return btoa(binary);
}

function base64Utf8(text) {
  return bytesToBase64(encoder.encode(text));
}

function wrapBase64(text) {
  const b64 = base64Utf8(text);
  const lines = [];
  for (let i = 0; i < b64.length; i += 76) lines.push(b64.slice(i, i + 76));
  return lines.join('\r\n');
}

export async function sendMail(env, { to, subject, text }) {
  const host = (env.SMTP_HOST || 'smtp.163.com').trim();
  const port = Number(env.SMTP_PORT || 465);
  const user = (env.SMTP_USER || '').trim();
  const pass = (env.SMTP_PASS || '').trim();
  const from = (env.SMTP_FROM || user).trim();
  if (!user || !pass || !from) {
    throw new Error('SMTP 未配置');
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(to || ''))) {
    throw new Error('收件邮箱格式错误');
  }

  const socket = connect({ hostname: host, port }, { secureTransport: 'on' });
  const reader = socket.readable.getReader();
  const writer = socket.writable.getWriter();
  let buffer = '';

  async function readLine() {
    while (true) {
      const idx = buffer.indexOf('\r\n');
      if (idx >= 0) {
        const line = buffer.slice(0, idx);
        buffer = buffer.slice(idx + 2);
        return line;
      }
      const { value, done } = await reader.read();
      if (done) throw new Error('SMTP 连接提前关闭');
      buffer += decoder.decode(value, { stream: true });
      if (buffer.length > 256 * 1024) throw new Error('SMTP 响应过长');
    }
  }

  async function readResponse() {
    const lines = [];
    while (true) {
      const line = await readLine();
      lines.push(line);
      if (/^\d{3} /.test(line)) return { code: Number(line.slice(0, 3)), lines };
    }
  }

  async function writeRaw(text) {
    await writer.write(encoder.encode(text));
  }

  async function command(text, expected) {
    await writeRaw(text + '\r\n');
    const resp = await readResponse();
    if (!expected.includes(resp.code)) {
      throw new Error(`SMTP 命令失败 ${resp.code}: ${resp.lines.join(' | ').slice(0, 300)}`);
    }
    return resp;
  }

  try {
    const greeting = await readResponse();
    if (greeting.code !== 220) {
      throw new Error(`SMTP 欢迎响应异常: ${greeting.code}`);
    }
    await command(`EHLO ${env.SMTP_EHLO_DOMAIN || 'deepread.workers.dev'}`, [250]);
    await command('AUTH LOGIN', [334]);
    await command(bytesToBase64(encoder.encode(user)), [334]);
    await command(bytesToBase64(encoder.encode(pass)), [235]);
    await command(`MAIL FROM:<${from}>`, [250]);
    await command(`RCPT TO:<${to}>`, [250, 251]);
    await command('DATA', [354]);

    const message = [
      `From: "DeepRead 图书馆" <${from}>`,
      `To: <${to}>`,
      `Subject: =?UTF-8?B?${base64Utf8(subject)}?=`,
      'MIME-Version: 1.0',
      'Content-Type: text/plain; charset=UTF-8',
      'Content-Transfer-Encoding: base64',
      `Date: ${new Date().toUTCString()}`,
      '',
      wrapBase64(text),
      ''
    ].join('\r\n');
    await writeRaw(message + '\r\n.\r\n');
    const dataResp = await readResponse();
    if (dataResp.code !== 250) {
      throw new Error(`SMTP 发送失败 ${dataResp.code}: ${dataResp.lines.join(' | ').slice(0, 300)}`);
    }
    try {
      await command('QUIT', [221]);
    } catch {
      // ignore QUIT errors after successful DATA
    }
  } finally {
    try { reader.releaseLock(); } catch {}
    try { writer.releaseLock(); } catch {}
    try { await socket.close(); } catch {}
  }
}