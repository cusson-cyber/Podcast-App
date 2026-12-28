import dns from 'node:dns/promises';
import fs from 'node:fs';
import http from 'node:http';
import net from 'node:net';
import path from 'node:path';
import { Readable } from 'node:stream';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DIST_DIR = path.resolve(__dirname, 'dist');
const PORT = Number(process.env.PORT || 8080);
const HOST = '0.0.0.0';

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.woff2': 'font/woff2',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
};

const ALLOWED_PROXY_TYPES = [
  'audio/',
  'image/',
  'text/html',
  'application/rss+xml',
  'application/atom+xml',
  'application/xml',
  'text/xml',
  'text/vtt',
  'text/plain',
  'application/json',
  'application/x-mpegurl',
  'application/vnd.apple.mpegurl',
  'application/octet-stream',
];

function isPrivateIp(ip) {
  const ver = net.isIP(ip);
  if (ver === 4) {
    const [a, b] = ip.split('.').map(Number);
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a === 100 && b >= 64 && b <= 127) return true;
    if (a >= 224) return true;
    return false;
  }
  if (ver === 6) {
    const low = ip.toLowerCase();
    if (low === '::' || low === '::1') return true;
    if (low.startsWith('fc') || low.startsWith('fd') || low.startsWith('fe80:')) return true;
    if (low.startsWith('::ffff:')) return isPrivateIp(low.slice(7));
    return false;
  }
  return true;
}

async function assertPublicHttpUrl(rawUrl) {
  let parsed;
  try {
    parsed = new URL(rawUrl);
  } catch {
    throw new Error('URL inválida.');
  }
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Apenas HTTP/HTTPS são permitidos.');
  }
  const host = parsed.hostname.toLowerCase();
  if (host === 'localhost' || host.endsWith('.local') || host === 'metadata.google.internal') {
    throw new Error('Destino não permitido.');
  }
  if (net.isIP(host)) {
    if (isPrivateIp(host)) throw new Error('Endereço privado bloqueado.');
    return parsed;
  }
  const records = await dns.lookup(host, { all: true });
  if (!records.length || records.some((r) => isPrivateIp(r.address))) {
    throw new Error('Destino resolvido para rede privada.');
  }
  return parsed;
}

function isAllowedContentType(contentType) {
  if (!contentType) return true;
  const low = contentType.toLowerCase().split(';')[0].trim();
  return ALLOWED_PROXY_TYPES.some((prefix) => low.startsWith(prefix));
}

function sendJson(res, status, payload) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(payload));
}

async function handleProxy(req, res, urlObj) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, HEAD, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Range, Content-Type');

  if (req.method === 'OPTIONS') {
    res.writeHead(204);
    res.end();
    return;
  }
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    sendJson(res, 405, { error: 'Método não permitido.' });
    return;
  }

  const target = (urlObj.searchParams.get('url') || '').trim();
  if (!target || target.length > 2048) {
    sendJson(res, 400, { error: 'Parâmetro url ausente ou inválido.' });
    return;
  }

  let currentUrl;
  try {
    currentUrl = await assertPublicHttpUrl(target);
  } catch (err) {
    sendJson(res, 400, { error: err.message || 'URL bloqueada.' });
    return;
  }

  const headers = { 'User-Agent': 'LydraCloudRunProxy/1.0' };
  if (typeof req.headers.range === 'string') {
    headers.Range = req.headers.range;
  }

  try {
    let upstream = null;
    for (let hop = 0; hop < 5; hop += 1) {
      upstream = await fetch(currentUrl.toString(), {
        method: req.method,
        headers,
        redirect: 'manual',
        signal: AbortSignal.timeout(25000),
      });
      if (upstream.status >= 300 && upstream.status < 400) {
        const location = upstream.headers.get('location');
        if (!location) {
          sendJson(res, 502, { error: 'Redirecionamento inválido.' });
          return;
        }
        currentUrl = await assertPublicHttpUrl(new URL(location, currentUrl).toString());
        continue;
      }
      break;
    }

    if (!upstream) {
      sendJson(res, 502, { error: 'Sem resposta do servidor remoto.' });
      return;
    }

    const ct = upstream.headers.get('content-type') || '';
    if (!isAllowedContentType(ct)) {
      sendJson(res, 415, { error: 'Tipo de conteúdo não suportado.' });
      return;
    }

    const outHeaders = { 'Cache-Control': 'public, max-age=120' };
    if (ct) outHeaders['Content-Type'] = ct;
    for (const h of ['accept-ranges', 'content-range', 'content-length']) {
      const val = upstream.headers.get(h);
      if (val) outHeaders[h] = val;
    }
    res.writeHead(upstream.status, outHeaders);

    if (!upstream.body || req.method === 'HEAD') {
      res.end();
      return;
    }
    const stream = Readable.fromWeb(upstream.body);
    stream.on('error', () => res.end());
    stream.pipe(res);
  } catch {
    if (!res.headersSent) sendJson(res, 502, { error: 'Falha ao obter o recurso remoto.' });
  }
}

function serveStatic(req, res, pathname) {
  let decoded;
  try {
    decoded = decodeURIComponent(pathname);
  } catch {
    res.writeHead(400);
    res.end('Bad Request');
    return;
  }

  const candidate = path.resolve(DIST_DIR, `.${decoded === '/' ? '/index.html' : decoded}`);
  if (candidate !== DIST_DIR && !candidate.startsWith(`${DIST_DIR}${path.sep}`)) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }

  let filePath = candidate;
  if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    filePath = path.join(DIST_DIR, 'index.html');
  }
  if (!fs.existsSync(filePath)) {
    res.writeHead(404);
    res.end('Build not found. Run npm run build.');
    return;
  }

  const ext = path.extname(filePath).toLowerCase();
  const base = path.basename(filePath);
  const headers = {
    'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
    'X-Content-Type-Options': 'nosniff',
    'Referrer-Policy': 'strict-origin-when-cross-origin',
    'Cache-Control':
      base === 'sw.js' || base === 'index.html'
        ? 'no-cache'
        : filePath.includes(`${path.sep}assets${path.sep}`)
        ? 'public, max-age=31536000, immutable'
        : 'public, max-age=3600',
  };

  res.writeHead(200, headers);
  if (req.method === 'HEAD') {
    res.end();
    return;
  }
  fs.createReadStream(filePath).pipe(res);
}

const server = http.createServer(async (req, res) => {
  const urlObj = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (urlObj.pathname === '/healthz') {
    sendJson(res, 200, { status: 'ok' });
    return;
  }

  if (urlObj.pathname === '/env-config.js') {
    const runtimeConfig = {
      apiKey: process.env.VITE_FIREBASE_API_KEY || '',
      authDomain: process.env.VITE_FIREBASE_AUTH_DOMAIN || '',
      projectId: process.env.VITE_FIREBASE_PROJECT_ID || '',
      storageBucket: process.env.VITE_FIREBASE_STORAGE_BUCKET || '',
      messagingSenderId: process.env.VITE_FIREBASE_MESSAGING_SENDER_ID || '',
      appId: process.env.VITE_FIREBASE_APP_ID || '',
      databaseId: process.env.VITE_FIREBASE_DATABASE_ID || '',
    };
    const hasAny = Boolean(runtimeConfig.apiKey || runtimeConfig.projectId || runtimeConfig.appId);
    const body = hasAny
      ? `window.__LYDRA_FIREBASE_CONFIG__ = ${JSON.stringify(runtimeConfig)};\n`
      : 'window.__LYDRA_FIREBASE_CONFIG__ = window.__LYDRA_FIREBASE_CONFIG__ || {};\n';
    res.writeHead(200, {
      'Content-Type': 'text/javascript; charset=utf-8',
      'Cache-Control': 'no-cache',
      'X-Content-Type-Options': 'nosniff',
    });
    res.end(body);
    return;
  }

  if (urlObj.pathname === '/api/proxy') {
    await handleProxy(req, res, urlObj);
    return;
  }

  if (req.method !== 'GET' && req.method !== 'HEAD') {
    res.writeHead(405);
    res.end('Method Not Allowed');
    return;
  }

  serveStatic(req, res, urlObj.pathname);
});

server.listen(PORT, HOST, () => {
  console.log(`Lydra Web server running on http://${HOST}:${PORT}`);
});
