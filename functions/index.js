'use strict';

const dns = require('node:dns').promises;
const net = require('node:net');
const { Readable } = require('node:stream');
const { onRequest } = require('firebase-functions/v2/https');

const ALLOWED_CONTENT_PREFIXES = [
  'audio/',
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
    const parts = ip.split('.').map((n) => Number(n));
    const [a, b] = parts;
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
    if (low.startsWith('::ffff:')) {
      return isPrivateIp(low.slice(7));
    }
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
    if (isPrivateIp(host)) throw new Error('Endereço IP privado bloqueado.');
    return parsed;
  }
  const records = await dns.lookup(host, { all: true });
  if (!records.length || records.some((r) => isPrivateIp(r.address))) {
    throw new Error('Destino resolvido para rede privada ou inválida.');
  }
  return parsed;
}

function isAllowedContentType(contentType) {
  if (!contentType) return true;
  const low = contentType.toLowerCase().split(';')[0].trim();
  return ALLOWED_CONTENT_PREFIXES.some((prefix) => low.startsWith(prefix));
}

exports.corsProxy = onRequest(
  { region: 'europe-west1', timeoutSeconds: 60, maxInstances: 10 },
  async (req, res) => {
    res.set('Access-Control-Allow-Origin', '*');
    res.set('Access-Control-Allow-Methods', 'GET, HEAD, OPTIONS');
    res.set('Access-Control-Allow-Headers', 'Range, Content-Type');

    if (req.method === 'OPTIONS') {
      res.status(204).end();
      return;
    }
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      res.status(405).json({ error: 'Método não permitido.' });
      return;
    }

    const targetParam = typeof req.query.url === 'string' ? req.query.url.trim() : '';
    if (!targetParam || targetParam.length > 2048) {
      res.status(400).json({ error: 'Parâmetro url ausente ou inválido.' });
      return;
    }

    let safeUrl;
    try {
      safeUrl = await assertPublicHttpUrl(targetParam);
    } catch (err) {
      res.status(400).json({ error: err.message || 'URL bloqueada.' });
      return;
    }

    const headers = { 'User-Agent': 'LydraWebProxy/1.0' };
    if (typeof req.headers.range === 'string') {
      headers.Range = req.headers.range;
    }

    try {
      const upstream = await fetch(safeUrl.toString(), {
        method: req.method,
        headers,
        redirect: 'manual',
        signal: AbortSignal.timeout(25000),
      });

      if (upstream.status >= 300 && upstream.status < 400) {
        const location = upstream.headers.get('location');
        if (!location) {
          res.status(502).json({ error: 'Redirecionamento inválido.' });
          return;
        }
        const redirected = await assertPublicHttpUrl(new URL(location, safeUrl).toString());
        const second = await fetch(redirected.toString(), {
          method: req.method,
          headers,
          redirect: 'manual',
          signal: AbortSignal.timeout(25000),
        });
        await pipeResponse(second, res);
        return;
      }

      await pipeResponse(upstream, res);
    } catch {
      if (!res.headersSent) {
        res.status(502).json({ error: 'Falha ao obter o recurso remoto.' });
      }
    }
  }
);

async function pipeResponse(upstream, res) {
  const ct = upstream.headers.get('content-type') || '';
  if (!isAllowedContentType(ct)) {
    res.status(415).json({ error: 'Tipo de conteúdo não suportado.' });
    return;
  }
  res.status(upstream.status);
  if (ct) res.set('Content-Type', ct);
  const acceptRanges = upstream.headers.get('accept-ranges');
  if (acceptRanges) res.set('Accept-Ranges', acceptRanges);
  const contentRange = upstream.headers.get('content-range');
  if (contentRange) res.set('Content-Range', contentRange);
  const contentLength = upstream.headers.get('content-length');
  if (contentLength) res.set('Content-Length', contentLength);
  res.set('Cache-Control', 'public, max-age=120');

  if (!upstream.body) {
    res.end();
    return;
  }
  const nodeStream = Readable.fromWeb(upstream.body);
  nodeStream.on('error', () => {
    if (!res.headersSent) res.status(502).end();
    else res.end();
  });
  nodeStream.pipe(res);
}
