import type { Request, Response, NextFunction } from 'express';

export function resolveGatewayConfig(env: NodeJS.ProcessEnv, args: string[] = []) {
  const production = env.NODE_ENV === 'production' || args.includes('--prod') || args.includes('--production');
  const localStore = env.USE_LOCAL_STORE === 'true';
  if (production && localStore) throw new Error('USE_LOCAL_STORE is forbidden in production; PostgreSQL is required.');
  const upstream = new URL(env.SPRING_BACKEND_URL || 'http://127.0.0.1:8080');
  if (!['http:', 'https:'].includes(upstream.protocol) || upstream.username || upstream.password || upstream.pathname !== '/' || upstream.search || upstream.hash) {
    throw new Error('SPRING_BACKEND_URL must be an HTTP(S) origin without credentials or path.');
  }
  return { production, localStore, upstream: upstream.origin };
}

const MAX_UPLOAD_BYTES = 6 * 1024 * 1024;
export async function readBoundedBody(request: AsyncIterable<Uint8Array>, maxBytes = MAX_UPLOAD_BYTES): Promise<Buffer> {
  const chunks: Buffer[] = [];
  let total = 0;
  for await (const chunk of request) {
    total += chunk.length;
    if (total > maxBytes) throw new RangeError('Upload limit exceeded');
    chunks.push(Buffer.from(chunk));
  }
  return Buffer.concat(chunks, total);
}

export function createSpringProxy(upstream: string) {
  return async (req: Request, res: Response, _next: NextFunction) => {
    const abortController = new AbortController();
    const timeout = setTimeout(() => abortController.abort(), 180_000);
    res.on('close', () => { if (!res.writableFinished) abortController.abort(); });
    try {
      const contentType = req.headers['content-type'] || '';
      const headers: Record<string, string> = {};
      for (const name of ['authorization', 'content-type', 'accept', 'last-event-id']) {
        const value = req.headers[name];
        if (typeof value === 'string') headers[name] = value;
      }
      let body: string | Uint8Array<ArrayBuffer> | undefined;
      if (['POST', 'PUT', 'PATCH'].includes(req.method)) {
        if (contentType.includes('multipart/form-data')) {
          if (Number(req.headers['content-length']) > MAX_UPLOAD_BYTES) {
            res.status(413).json({ error: 'El archivo excede el limite permitido.' });
            return;
          }
          body = new Uint8Array(await readBoundedBody(req));
        } else if (req.body !== undefined) {
          body = JSON.stringify(req.body);
        }
      }
      const response = await fetch(upstream + req.originalUrl, { method: req.method, headers, body, signal: abortController.signal, redirect: 'manual' });
      res.status(response.status);
      for (const name of ['content-type', 'cache-control', 'retry-after']) {
        const value = response.headers.get(name);
        if (value) res.setHeader(name, value);
      }
      if (response.headers.get('content-type')?.includes('text/event-stream') && response.body) {
        res.setHeader('Cache-Control', 'no-cache, no-transform');
        res.setHeader('X-Accel-Buffering', 'no');
        res.flushHeaders();
        const reader = response.body.getReader();
        try {
          while (!res.writableEnded) {
            const { done, value } = await reader.read();
            if (done) break;
            res.write(Buffer.from(value));
          }
        } finally { await reader.cancel().catch(() => {}); }
        res.end();
      } else {
        res.send(await response.text());
      }
    } catch (error) {
      if (res.headersSent) { if (!res.writableEnded) res.end(); return; }
      res.status(error instanceof RangeError ? 413 : 503).json({
        error: error instanceof RangeError ? 'El archivo excede el limite permitido.' : 'El servicio principal no esta disponible. Intenta nuevamente.'
      });
    } finally { clearTimeout(timeout); }
  };
}
