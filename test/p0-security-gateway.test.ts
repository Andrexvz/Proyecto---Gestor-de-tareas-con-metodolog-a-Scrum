import test from 'node:test';
import assert from 'node:assert/strict';
import express from 'express';
import { once } from 'node:events';
import { createSpringProxy, readBoundedBody, resolveGatewayConfig } from '../server/securityGateway';
import { sendPasswordResetEmail } from '../server/emailService';

test('P0 rejects every production activation with local JSON enabled', () => {
  for (const args of [[], ['--prod'], ['--production']]) {
    const env = args.length ? { USE_LOCAL_STORE: 'true' } : { NODE_ENV: 'production', USE_LOCAL_STORE: 'true' };
    assert.throws(() => resolveGatewayConfig(env, args), /forbidden/);
  }
  assert.equal(resolveGatewayConfig({}).localStore, false);
  assert.equal(resolveGatewayConfig({ USE_LOCAL_STORE: 'true' }).production, false);
});

test('P0 refuses upstream credentials, schemes, and paths', () => {
  for (const origin of ['file:///tmp/server', 'http://user:secret@localhost', 'http://localhost/api', 'http://localhost?key=secret']) {
    assert.throws(() => resolveGatewayConfig({ SPRING_BACKEND_URL: origin }));
  }
});

test('P0 bounds streaming multipart bytes without trusting Content-Length', async () => {
  async function* input() { yield Buffer.alloc(8); yield Buffer.alloc(8); }
  await assert.rejects(readBoundedBody(input(), 10), RangeError);
  assert.equal((await readBoundedBody(input(), 16)).length, 16);
});

test('P0 upstream outage returns 503 without calling JSON fallback', async () => {
  const app = express();
  app.use(express.json());
  let fallbackInvoked = false;
  app.use('/api/v1', createSpringProxy('http://127.0.0.1:1'));
  app.use((_req, res) => { fallbackInvoked = true; res.json({ local: true }); });
  const server = app.listen(0, '127.0.0.1');
  await once(server, 'listening');
  try {
    const address = server.address();
    assert.ok(address && typeof address !== 'string');
    const response = await fetch('http://127.0.0.1:' + address.port + '/api/v1/projects');
    assert.equal(response.status, 503);
    assert.equal(fallbackInvoked, false);
    assert.deepEqual(Object.keys(await response.json()), ['error']);
  } finally { server.closeAllConnections(); await new Promise<void>(resolve => server.close(() => resolve())); }
});

test('P0 legacy recovery never logs a token or pretends to send mail', async () => {
  const output: unknown[][] = [];
  const original = console.log;
  console.log = (...args: unknown[]) => { output.push(args); };
  try {
    const result = await sendPasswordResetEmail('fixture@example.test', 'sensitive-fixture-token');
    assert.equal(result.sent, false);
    assert.equal(output.length, 0);
  } finally { console.log = original; }
});
