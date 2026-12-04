import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { API_BASE, getStoredToken, resolveApiUrl, setOnUnauthorized, setStoredToken } from '../src/lib/api.ts';
import { streamAiChat, uploadAiDocument } from '../src/lib/aiApi.ts';

function withMockStorageAndFetch(
  mockFetch: typeof globalThis.fetch,
  fn: () => Promise<void>
): Promise<void> {
  const store = new Map<string, string>();
  const prevStorage = (globalThis as any).localStorage;
  const prevFetch = globalThis.fetch;

  (globalThis as any).localStorage = {
    getItem: (k: string) => store.get(k) ?? null,
    setItem: (k: string, v: string) => store.set(k, String(v)),
    removeItem: (k: string) => store.delete(k),
  };
  globalThis.fetch = mockFetch;

  return fn().finally(() => {
    (globalThis as any).localStorage = prevStorage;
    globalThis.fetch = prevFetch;
    setOnUnauthorized(() => {});
  });
}

test('Block4 AI 1: resolveApiUrl unifies API_BASE handling', () => {
  assert.equal(resolveApiUrl('/api/v1/ai/chat/stream'), `${API_BASE}/api/v1/ai/chat/stream`);
  assert.equal(resolveApiUrl('https://example.test/x'), 'https://example.test/x');
});

test('Block4 AI 2: streamAiChat handles HTTP 401 consistently without breaking streaming', async () => {
  let unauthorizedMsg: string | undefined;
  let capturedUrl = '';
  let errorPayload: { message: string; code?: string } | null = null;

  await withMockStorageAndFetch(
    (async (input: RequestInfo | URL) => {
      capturedUrl = String(input);
      return new Response(JSON.stringify({ error: 'Token expirado' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      });
    }) as typeof fetch,
    async () => {
      setStoredToken('expired-jwt');
      setOnUnauthorized((msg) => {
        unauthorizedMsg = msg;
      });

      await streamAiChat(
        { mode: 'FAST', prompt: 'Hola' },
        {
          onDelta: () => {},
          onDone: () => {},
          onError: (err) => {
            errorPayload = err;
          },
        }
      );

      assert.equal(capturedUrl, resolveApiUrl('/api/v1/ai/chat/stream'));
      assert.equal(getStoredToken(), null);
      assert.equal(unauthorizedMsg, 'Token expirado');
      assert.deepEqual(errorPayload, { message: 'Token expirado', code: 'AI_UNAUTHORIZED' });
    }
  );
});

test('Block4 AI 3: streamAiChat preserves SSE streaming when response is 200 OK', async () => {
  const deltas: string[] = [];
  let doneConvId = '';
  let streamError: any = null;

  const sseBody = [
    'data: {"type":"meta","conversationId":"c1","mode":"FAST","provider":"ollama","model":"qwen2.5:3b"}\n\n',
    'data: {"type":"delta","delta":"Hola "}\n\n',
    'data: {"type":"delta","delta":"Scrum"}\n\n',
    'data: {"type":"done","conversationId":"c1","message":{"id":"m1","content":"Hola Scrum"}}\n\n',
  ].join('');

  await withMockStorageAndFetch(
    (async () =>
      new Response(sseBody, {
        status: 200,
        headers: { 'Content-Type': 'text/event-stream' },
      })) as typeof fetch,
    async () => {
      await streamAiChat(
        { mode: 'FAST', prompt: 'Hola' },
        {
          onDelta: (d) => deltas.push(d),
          onDone: (p) => {
            doneConvId = p.conversationId;
          },
          onError: (e) => {
            streamError = e;
          },
        }
      );

      assert.equal(streamError, null);
      assert.deepEqual(deltas, ['Hola ', 'Scrum']);
      assert.equal(doneConvId, 'c1');
    }
  );
});

test('Block4 AI 4: uploadAiDocument handles HTTP 401 and uses unified API_BASE', async () => {
  let unauthorizedCalled = false;
  let capturedUrl = '';

  await withMockStorageAndFetch(
    (async (input: RequestInfo | URL) => {
      capturedUrl = String(input);
      return new Response(JSON.stringify({ message: 'No autorizado' }), {
        status: 401,
        headers: { 'Content-Type': 'application/json' },
      });
    }) as typeof fetch,
    async () => {
      setStoredToken('expired-jwt');
      setOnUnauthorized(() => {
        unauthorizedCalled = true;
      });

      const file = new File(['hola'], 'notas.txt', { type: 'text/plain' });
      await assert.rejects(() => uploadAiDocument(file), /No autorizado/);
      assert.equal(capturedUrl, resolveApiUrl('/api/v1/ai/documents/parse'));
      assert.equal(unauthorizedCalled, true);
      assert.equal(getStoredToken(), null);
    }
  );
});

test('Block4 Frontend 5: App.tsx avoids reloading workspace on tab switch and resets stale state on user/project switch', () => {
  const appSource = fs.readFileSync(path.resolve(process.cwd(), 'src/App.tsx'), 'utf8');
  assert.match(appSource, /loadedWorkspaceProjectIdRef/);
  assert.match(appSource, /loadedUserIdRef/);
  assert.match(appSource, /activeWorkspaceRequestRef/);
  const wsStart = appSource.indexOf('const loadProjectWorkspace = useCallback(');
  const wsEnd = appSource.indexOf('// Sync URL and reset stale state', wsStart);
  assert.ok(wsStart > 0 && wsEnd > wsStart);
  const wsBody = appSource.slice(wsStart, wsEnd);
  assert.doesNotMatch(wsBody, /\/api\/v1\/notifications/);
});
