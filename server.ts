import 'dotenv/config';
import express, { type Request, type Response, type NextFunction } from 'express';
import path from 'path';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { GoogleGenAI, Type } from '@google/genai';
import { createServer as createViteServer } from 'vite';
import { store, type StoredUser } from './server/store';
import { sendPasswordResetEmail, getEmailServiceStatus } from './server/emailService';
import type { ScrumRole, StoryPriority, TaskStatus } from './src/types/scrum';

const PORT = 3000;
const JWT_SECRET = process.env.JWT_SECRET || 'agile-velocity-scrum-dev-secret-2026-hmac256';
const AI_TIMEOUT_MS = 8000;

// Production Fail-Fast Security Guarantee: refuse to boot with default/short secret
if (process.env.NODE_ENV === 'production') {
  const secret = process.env.JWT_SECRET;
  if (!secret || secret.includes('dev-secret') || secret.length < 32) {
    console.error('====================================================================');
    console.error('FATAL PRODUCTION ERROR: JWT_SECRET environment variable is missing,');
    console.error('contains default development values, or is less than 32 characters.');
    console.error('Application will not start in production with an insecure secret.');
    console.error('====================================================================');
    process.exit(1);
  }
}

// In-memory brute force protection tracking
interface RateLimitBucket {
  count: number;
  resetAt: number;
}
const loginAttempts = new Map<string, RateLimitBucket>();
const forgotAttempts = new Map<string, RateLimitBucket>();

function checkRateLimit(
  map: Map<string, RateLimitBucket>,
  key: string,
  maxAttempts: number,
  windowMs: number
): { allowed: boolean; remainingSec: number } {
  const now = Date.now();
  const bucket = map.get(key);
  if (!bucket || bucket.resetAt < now) {
    map.set(key, { count: 1, resetAt: now + windowMs });
    return { allowed: true, remainingSec: Math.ceil(windowMs / 1000) };
  }
  if (bucket.count >= maxAttempts) {
    const remainingSec = Math.max(1, Math.ceil((bucket.resetAt - now) / 1000));
    return { allowed: false, remainingSec };
  }
  bucket.count++;
  return { allowed: true, remainingSec: Math.ceil((bucket.resetAt - now) / 1000) };
}

interface AuthRequest extends Request {
  user?: StoredUser;
}

const aiClient = process.env.GEMINI_API_KEY
  ? new GoogleGenAI({
    apiKey: process.env.GEMINI_API_KEY,
    httpOptions: {
      headers: {
        'User-Agent': 'aistudio-build',
      },
    },
  })
  : null;

function authenticateToken(req: AuthRequest, res: Response, next: NextFunction) {
  const authHeader = req.headers.authorization;
  const token = authHeader?.startsWith('Bearer ') ? authHeader.slice(7) : null;

  if (!token) {
    res.status(401).json({ error: 'Token de autenticación requerido' });
    return;
  }

  try {
    const decoded = jwt.verify(token, JWT_SECRET, { algorithms: ['HS256'] }) as { userId: number };
    const user = store.findUserById(decoded.userId);
    if (!user) {
      res.status(401).json({ error: 'Sesión inválida o usuario inexistente' });
      return;
    }
    req.user = user;
    next();
  } catch {
    res.status(401).json({ error: 'Tu sesión ha expirado. Por favor, ingresa nuevamente' });
  }
}

function getEffectiveRole(user: StoredUser, projectId: number): ScrumRole | 'ADMIN' | null {
  if (user.globalRole === 'ADMIN') return 'ADMIN';
  const membership = store.getMembership(user.id, projectId);
  return membership ? membership.scrumRole : null;
  return store.getEffectiveRole(user, projectId);
}

function getProjectRole(user: StoredUser, projectId: number): ScrumRole | null {
  return store.getProjectRole(user, projectId);
}

function requireProjectAccess(allowedRoles?: Array<ScrumRole | 'ADMIN'>) {
  return (req: AuthRequest, res: Response, next: NextFunction) => {
    const user = req.user!;
    const projectId = Number(req.params.projectId || req.body?.projectId);
    if (!projectId || Number.isNaN(projectId)) {
      res.status(400).json({ error: 'ID de proyecto inválido' });
      return;
    }
    const role = getEffectiveRole(user, projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes membresía activa en este proyecto' });
      return;
    }
    if (allowedRoles && !allowedRoles.includes(role)) {
      res.status(403).json({ error: 'No tienes permisos suficientes para realizar esta acción' });
      return;
    }
    next();
  };
}

async function startServer() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', 1);
  app.use((req, res, next) => {
    const ct = req.headers['content-type'] || '';
    if (ct.includes('multipart/form-data')) {
      return next();
    }
    express.json({ limit: '2mb' })(req, res, next);
  });

  // Modern Content-Security-Policy & Defensive Headers (OWASP)
  const isProd =
    process.env.NODE_ENV === 'production' ||
    process.argv.includes('--prod') ||
    process.argv.includes('--production');
  const cspDirectives = [
    "default-src 'self'",
    isProd
      ? "script-src 'self'"
      : "script-src 'self' 'unsafe-inline' 'unsafe-eval'",
    "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com",
    "font-src 'self' https://fonts.gstatic.com data:",
    "img-src 'self' data: blob:",
    "connect-src 'self' ws: wss: https://generativelanguage.googleapis.com",
    "frame-ancestors 'self'",
    "base-uri 'self'",
    "form-action 'self'",
  ].join('; ');

  app.use((req, res, next) => {
    res.setHeader('Content-Security-Policy', cspDirectives);
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('X-Frame-Options', 'SAMEORIGIN');
    res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
    res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');

    if (req.secure || req.headers['x-forwarded-proto'] === 'https') {
      res.setHeader('Strict-Transport-Security', 'max-age=31536000; includeSubDomains; preload');
    }
    next();
  });

  // Hybrid Bridge to Spring Boot Backend on Port 8080 (supports SSE streaming & multipart uploads)
  app.use('/api/v1', async (req, res, next) => {
    if (process.env.USE_LOCAL_STORE === 'true') {
      return next();
    }
    const springBootUrl = `http://localhost:8080${req.originalUrl}`;
    try {
      const headers: Record<string, string> = {};
      for (const [k, v] of Object.entries(req.headers)) {
        const lower = k.toLowerCase();
        if (lower !== 'host' && lower !== 'content-length' && lower !== 'expect' && lower !== 'connection' && v) {
          headers[k] = Array.isArray(v) ? v.join(', ') : String(v);
        }
      }
      const ct = req.headers['content-type'] || '';
      let bodyToSend: any = undefined;
      if (['POST', 'PUT', 'PATCH'].includes(req.method)) {
        if (ct.includes('multipart/form-data')) {
          const chunks: Buffer[] = [];
          for await (const chunk of req) {
            chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
          }
          bodyToSend = Buffer.concat(chunks);
        } else if (req.body && Object.keys(req.body).length > 0) {
          bodyToSend = JSON.stringify(req.body);
        }
      }
      const abortController = new AbortController();
      res.on('close', () => {
        if (!res.writableFinished) {
          abortController.abort();
        }
      });

      const resp = await fetch(springBootUrl, {
        method: req.method,
        headers,
        body: bodyToSend,
        signal: abortController.signal,
      });
      res.status(resp.status);
      resp.headers.forEach((val, key) => {
        if (key.toLowerCase() !== 'content-encoding' && key.toLowerCase() !== 'transfer-encoding') {
          res.setHeader(key, val);
        }
      });
      const respCt = resp.headers.get('content-type') || '';
      if (respCt.includes('text/event-stream') && resp.body) {
        res.setHeader('Cache-Control', 'no-cache, no-transform');
        res.setHeader('Connection', 'keep-alive');
        res.setHeader('X-Accel-Buffering', 'no');
        res.flushHeaders?.();
        const reader = resp.body.getReader();
        try {
          while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            if (!res.writableEnded) {
              res.write(Buffer.from(value));
            }
          }
        } finally {
          reader.cancel().catch(() => {});
          if (!res.writableEnded) {
            res.end();
          }
        }
        return;
      }
      const data = await resp.text();
      res.send(data);
    } catch (err: any) {
      if (err?.name === 'AbortError' || res.headersSent) {
        if (!res.writableEnded) res.end();
        return;
      }
      // Spring Boot is not active -> fallback to Express store
      next();
    }
  });

  // Healthcheck
  app.get('/api/v1/health', (_req, res) => {
    res.json({ status: 'ok', timestamp: new Date().toISOString() });
  });

  // Explicit robots.txt endpoint for SEO & privacy compliance
  app.get('/robots.txt', (_req, res) => {
    res.type('text/plain');
    res.send('# Agile Velocity - Scrum Project Management Platform\nUser-agent: *\nAllow: /\nDisallow: /api/\n');
  });

  // --- AUTH ---
  app.post('/api/v1/auth/login', (req, res) => {
    const clientIp = req.ip || req.socket.remoteAddress || 'unknown';
    const rateCheck = checkRateLimit(loginAttempts, clientIp, 10, 15 * 60 * 1000);
    if (!rateCheck.allowed) {
      res.setHeader('Retry-After', String(rateCheck.remainingSec));
      res.status(429).json({
        error: `Demasiados intentos fallidos. Por seguridad, espera ${Math.ceil(rateCheck.remainingSec / 60)} minutos antes de reintentar.`,
      });
      return;
    }

    const { email, password } = req.body ?? {};
    if (!email || !password) {
      res.status(400).json({ error: 'Ingresa tu correo y contraseña' });
      return;
    }
    const user = store.findUserByEmail(String(email));
    if (!user || !bcrypt.compareSync(String(password), user.passwordHash)) {
      res.status(401).json({ error: 'Credenciales inválidas. Verifica tu correo y contraseña' });
      return;
    }

    // Reset rate limiter on successful authentication
    loginAttempts.delete(clientIp);

    // Audit log (RNF-06)
    store.logAuditEvent({
      userId: user.id,
      userName: user.fullName,
      userEmail: user.email,
      action: 'USER_LOGIN',
      entityType: 'USER',
      entityId: user.id,
      details: `Inicio de sesión exitoso desde IP: ${clientIp}`,
    });

    const token = jwt.sign({ userId: user.id, role: user.globalRole }, JWT_SECRET, {
      expiresIn: '24h',
      algorithm: 'HS256',
    });
    res.json({
      token,
      user: store.sanitizeUser(user),
    });
  });

  app.get('/api/v1/auth/me', authenticateToken, (req: AuthRequest, res) => {
    res.json({ user: store.sanitizeUser(req.user!) });
  });

  app.post('/api/v1/auth/forgot-password', async (req, res) => {
    const clientIp = req.ip || req.socket.remoteAddress || 'unknown';
    const { email } = req.body ?? {};
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(email))) {
      res.status(400).json({ error: 'Ingresa un correo electrónico válido' });
      return;
    }

    const rateKey = `${clientIp}_${String(email).toLowerCase()}`;
    const rateCheck = checkRateLimit(forgotAttempts, rateKey, 5, 15 * 60 * 1000);
    if (!rateCheck.allowed) {
      res.setHeader('Retry-After', String(rateCheck.remainingSec));
      res.status(429).json({
        error: `Demasiadas solicitudes de recuperación de contraseña. Por favor espera ${Math.ceil(rateCheck.remainingSec / 60)} minutos.`,
      });
      return;
    }

    const token = store.createResetToken(String(email));
    if (token) {
      await sendPasswordResetEmail(String(email), token);
    }

    // RF-16 neutral response; demoToken is included strictly for local evaluation when present
    res.json({
      message:
        'Si el correo existe en nuestro sistema, recibirás instrucciones para restablecer tu contraseña en los próximos minutos.',
      ...(process.env.NODE_ENV !== 'production' && token ? { demoToken: token } : {}),
    });
  });

  // System security audit endpoint (Admin only)
  app.get('/api/v1/system/status', authenticateToken, (req: AuthRequest, res) => {
    if (req.user!.globalRole !== 'ADMIN') {
      res.status(403).json({ error: 'Acceso restringido a Administradores' });
      return;
    }
    res.json({
      environment: process.env.NODE_ENV || 'development',
      emailService: getEmailServiceStatus(),
      databaseMode: 'local_json_atomic',
      backupAvailable: true,
      jwtAlgorithm: 'HS256',
      timestamp: new Date().toISOString(),
    });
  });

  app.post('/api/v1/auth/reset-password', (req, res) => {
    const { token, newPassword } = req.body ?? {};
    if (!token || !newPassword || String(newPassword).length < 8) {
      res.status(400).json({ error: 'La contraseña debe tener al menos 8 caracteres' });
      return;
    }
    try {
      store.resetPasswordWithToken(String(token), String(newPassword));
      res.json({ message: 'Contraseña actualizada correctamente' });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- USERS (Admin CRUD + Team lookup) ---
  app.get('/api/v1/users', authenticateToken, (_req, res) => {
    res.json({ users: store.getUsers() });
  });

  app.post('/api/v1/users', authenticateToken, (req: AuthRequest, res) => {
    if (req.user!.globalRole !== 'ADMIN') {
      res.status(403).json({ error: 'Solo los administradores pueden registrar usuarios' });
      return;
    }
    const { email, password, fullName, globalRole, title } = req.body ?? {};
    if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(String(email))) {
      res.status(400).json({ error: 'El correo electrónico no es válido' });
      return;
    }
    if (!password || String(password).length < 8) {
      res.status(400).json({ error: 'La contraseña debe tener al menos 8 caracteres' });
      return;
    }
    if (!fullName || String(fullName).trim().length < 2) {
      res.status(400).json({ error: 'El nombre completo es obligatorio' });
      return;
    }
    try {
      const user = store.createUser({
        email: String(email),
        password: String(password),
        fullName: String(fullName),
        globalRole: globalRole === 'ADMIN' ? 'ADMIN' : 'USER',
        title: title ? String(title) : undefined,
      });
      res.status(201).json({ user });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- PROJECTS ---
  app.get('/api/v1/projects', authenticateToken, (req: AuthRequest, res) => {
    res.json({ projects: store.getProjectsForUser(req.user!) });
  });

  app.post('/api/v1/projects', authenticateToken, (req: AuthRequest, res) => {
    if (req.user!.globalRole !== 'ADMIN') {
      res.status(403).json({ error: 'Solo el Administrador puede crear proyectos' });
      return;
    }
    const { name, description, code } = req.body ?? {};
    if (!name || !String(name).trim()) {
      res.status(400).json({ error: 'El nombre del proyecto es obligatorio' });
      return;
    }
    const project = store.createProject(
      { name: String(name), description: String(description || ''), code: code ? String(code) : undefined },
      req.user!.id
    );
    res.status(201).json({ project });
  });

  app.delete('/api/v1/projects/:projectId', authenticateToken, (req: AuthRequest, res) => {
    if (req.user!.globalRole !== 'ADMIN') {
      res.status(403).json({ error: 'Solo el Administrador puede eliminar proyectos' });
      return;
    }
    try {
      store.deleteProject(Number(req.params.projectId));
      res.json({ ok: true });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.get(
    '/api/v1/projects/:projectId/workspace',
    authenticateToken,
    requireProjectAccess(),
    (req: AuthRequest, res) => {
      const projectId = Number(req.params.projectId);
      const projects = store.getProjectsForUser(req.user!);
      const project = projects.find((p) => p.id === projectId);
      if (!project) {
        res.status(404).json({ error: 'Proyecto no encontrado' });
        return;
      }
      res.json({
        project,
        sprints: store.getSprintsByProject(projectId),
        stories: store.getStoriesByProject(projectId),
        tasks: store.getTasksByProject(projectId),
        metrics: store.getProjectMetrics(projectId),
        epics: store.getEpicsByProject(projectId),
      });
    }
  );

  // Memberships (RF-03)
  app.post(
    '/api/v1/projects/:projectId/memberships',
    authenticateToken,
    (req: AuthRequest, res) => {
      if (req.user!.globalRole !== 'ADMIN') {
        res.status(403).json({ error: 'Solo el Administrador puede gestionar membresías' });
        return;
      }
      const projectId = Number(req.params.projectId);
      const { userId, scrumRole } = req.body ?? {};
      if (!userId || !['PRODUCT_OWNER', 'SCRUM_MASTER', 'DEVELOPER'].includes(scrumRole)) {
        res.status(400).json({ error: 'Usuario o rol Scrum inválido' });
        return;
      }
      try {
        const membership = store.upsertMembership(projectId, Number(userId), scrumRole);
        res.status(201).json({ membership });
      } catch (err: any) {
        res.status(err.status || 400).json({ error: err.message });
      }
    }
  );

  app.delete(
    '/api/v1/projects/:projectId/memberships/:userId',
    authenticateToken,
    (req: AuthRequest, res) => {
      if (req.user!.globalRole !== 'ADMIN') {
        res.status(403).json({ error: 'Solo el Administrador puede gestionar membresías' });
        return;
      }
      store.removeMembership(Number(req.params.projectId), Number(req.params.userId));
      res.json({ ok: true });
    }
  );

  // --- USER STORIES (RF-04, RF-06) ---
  app.post(
    '/api/v1/projects/:projectId/stories',
    authenticateToken,
    requireProjectAccess(['ADMIN', 'PRODUCT_OWNER']),
    (req: AuthRequest, res) => {
      const projectId = Number(req.params.projectId);
      const { title, description, acceptanceCriteria, priority, storyPoints, epicId } = req.body ?? {};

      if (!title || !String(title).trim()) {
        res.status(400).json({ error: 'El título es obligatorio' });
        return;
      }
      if (!['HIGH', 'MEDIUM', 'LOW'].includes(priority)) {
        res.status(400).json({ error: 'La prioridad es obligatoria' });
        return;
      }
      const pts = Number(storyPoints ?? 0);
      if (!Number.isInteger(pts) || pts < 0) {
        res.status(400).json({ error: 'Los Story Points deben ser un entero mayor o igual a 0' });
        return;
      }

      try {
        const parsedEpicId =
          epicId !== undefined && epicId !== null && epicId !== '' ? Number(epicId) : null;
        const story = store.createStory(projectId, {
          title: String(title),
          description: String(description || ''),
          acceptanceCriteria: Array.isArray(acceptanceCriteria)
            ? acceptanceCriteria.map(String)
            : [],
          priority: priority as StoryPriority,
          storyPoints: pts,
          epicId: parsedEpicId,
        });
        res.status(201).json({ story });
      } catch (err: any) {
        res.status(err.status || 400).json({ error: err.message });
      }
    }
  );

  app.patch('/api/v1/stories/:storyId', authenticateToken, (req: AuthRequest, res) => {
    const storyId = Number(req.params.storyId);
    const story = store.getStoryById(storyId);
    if (!story) {
      res.status(404).json({ error: 'Historia no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'Sin acceso al proyecto' });
      return;
    }
    const { title, description, acceptanceCriteria, priority, storyPoints, epicId } = req.body ?? {};
    const isOnlyPointsUpdate =
      storyPoints !== undefined &&
      title === undefined &&
      description === undefined &&
      acceptanceCriteria === undefined &&
      priority === undefined &&
      epicId === undefined;

    if (!isOnlyPointsUpdate && role !== 'ADMIN' && role !== 'PRODUCT_OWNER') {
      res.status(403).json({ error: 'Solo Product Owner o Admin pueden editar detalles de historias' });
      return;
    }

    try {
      const parsedEpicId =
        epicId !== undefined
          ? epicId === null || epicId === ''
            ? null
            : Number(epicId)
          : undefined;
      const updated = store.updateStory(storyId, {
        ...(title !== undefined ? { title: String(title) } : {}),
        ...(description !== undefined ? { description: String(description) } : {}),
        ...(acceptanceCriteria !== undefined
          ? { acceptanceCriteria: Array.isArray(acceptanceCriteria) ? acceptanceCriteria.map(String) : [] }
          : {}),
        ...(priority !== undefined ? { priority } : {}),
        ...(storyPoints !== undefined ? { storyPoints: Number(storyPoints) } : {}),
        ...(parsedEpicId !== undefined ? { epicId: parsedEpicId } : {}),
      });
      res.json({ story: updated });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.delete('/api/v1/stories/:storyId', authenticateToken, (req: AuthRequest, res) => {
    const storyId = Number(req.params.storyId);
    const story = store.getStoryById(storyId);
    if (!story) {
      res.status(404).json({ error: 'Historia no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (role !== 'ADMIN' && role !== 'PRODUCT_OWNER') {
      res.status(403).json({ error: 'No tienes permiso para eliminar historias' });
      return;
    }
    try {
      store.deleteStory(storyId);
      res.json({ ok: true });
    } catch (err: any) {
      res.status(err.status || 409).json({ error: err.message });
    }
  });

  app.patch('/api/v1/stories/:storyId/sprint', authenticateToken, (req: AuthRequest, res) => {
    const storyId = Number(req.params.storyId);
    const story = store.getStoryById(storyId);
    if (!story) {
      res.status(404).json({ error: 'Historia no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role || role === 'DEVELOPER') {
      res.status(403).json({ error: 'Solo Scrum Master, Product Owner o Admin pueden planificar Sprints' });
      return;
    }
    const sprintId = req.body?.sprintId === null ? null : Number(req.body?.sprintId);
    try {
      const updated = store.assignStoryToSprint(storyId, sprintId);
      res.json({ story: updated });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- SPRINTS (RF-07, RF-08, RF-13) ---
  app.post(
    '/api/v1/projects/:projectId/sprints',
    authenticateToken,
    requireProjectAccess(['ADMIN', 'PRODUCT_OWNER', 'SCRUM_MASTER']),
    (req: AuthRequest, res) => {
      const pathProjectId = Number(req.params.projectId);
      const { projectId: bodyProjectId, name, goal, startDate, endDate } = req.body ?? {};
      if (bodyProjectId !== undefined && bodyProjectId !== null && Number(bodyProjectId) !== pathProjectId) {
        res.status(400).json({ error: `El ID del proyecto en la ruta (${pathProjectId}) no coincide con el del cuerpo (${bodyProjectId})` });
        return;
      }
      const projectId = pathProjectId || Number(bodyProjectId);
      if (!projectId || isNaN(projectId)) {
        res.status(400).json({ error: 'El ID del proyecto es requerido' });
        return;
      }
      if (!name || !startDate || !endDate) {
        res.status(400).json({ error: 'Nombre y rango de fechas son obligatorios' });
        return;
      }
      try {
        const sprint = store.createSprint(projectId, {
          name: String(name),
          goal: String(goal || ''),
          startDate: String(startDate),
          endDate: String(endDate),
        });
        res.status(201).json({ sprint });
      } catch (err: any) {
        res.status(err.status || 400).json({ error: err.message });
      }
    }
  );

  app.post('/api/v1/sprints/:sprintId/start', authenticateToken, (req: AuthRequest, res) => {
    const sprint = store.getSprintById(Number(req.params.sprintId));
    if (!sprint) {
      res.status(404).json({ error: 'Sprint no encontrado' });
      return;
    }
    const role = getEffectiveRole(req.user!, sprint.projectId);
    if (!role || role === 'DEVELOPER') {
      res.status(403).json({ error: 'Solo Scrum Master, Product Owner o Admin pueden iniciar Sprints' });
      return;
    }
    try {
      const started = store.startSprint(sprint.id);
      res.json({ sprint: started });
    } catch (err: any) {
      res.status(err.status || 409).json({ error: err.message });
    }
  });

  app.post('/api/v1/sprints/:sprintId/close', authenticateToken, (req: AuthRequest, res) => {
    const sprint = store.getSprintById(Number(req.params.sprintId));
    if (!sprint) {
      res.status(404).json({ error: 'Sprint no encontrado' });
      return;
    }
    // RF6 / HU #10: Restringido estrictamente al Scrum Master del proyecto
    if (!store.canCloseSprint(req.user!, sprint.projectId)) {
      res.status(403).json({
        error: 'Solo el Scrum Master asignado al proyecto puede cerrar Sprints (RF6 / HU #10)',
      });
      return;
    }
    const { destination, targetSprintId } = req.body ?? {};
    try {
      const summary = store.closeSprint(sprint.id, {
        destination,
        targetSprintId: targetSprintId ? Number(targetSprintId) : null,
        actor: { id: req.user!.id, fullName: req.user!.fullName, email: req.user!.email },
      });
      res.json({ summary });
    } catch (err: any) {
      res.status(err.status || 409).json({ error: err.message });
    }
  });

  // --- TASKS (RF-09, RF-10, RF-11, Mi Trabajo) ---
  app.get('/api/v1/users/me/tasks', authenticateToken, (req: AuthRequest, res) => {
    try {
      const scope = req.query.scope === 'all' ? 'all' : 'me';
      const tasks = store.getUserAssignedTasks(req.user!, scope);
      res.json({ tasks });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.post('/api/v1/stories/:storyId/tasks', authenticateToken, (req: AuthRequest, res) => {
    const storyId = Number(req.params.storyId);
    if (!storyId || Number.isNaN(storyId)) {
      res.status(400).json({ error: 'ID de historia de usuario inválido' });
      return;
    }
    const story = store.getStoryById(storyId);
    if (!story) {
      res.status(404).json({ error: 'Historia de usuario no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes acceso a este proyecto' });
      return;
    }
    const { description, assignedToId } = req.body ?? {};
    if (!description || typeof description !== 'string' || description.trim().length < 3) {
      res.status(400).json({ error: 'La descripción técnica debe tener al menos 3 caracteres' });
      return;
    }
    if (description.trim().length > 500) {
      res.status(400).json({ error: 'La descripción técnica no puede exceder 500 caracteres' });
      return;
    }
    const parsedAssigneeId =
      assignedToId === null || assignedToId === undefined || assignedToId === ''
        ? null
        : Number(assignedToId);
    if (parsedAssigneeId !== null && Number.isNaN(parsedAssigneeId)) {
      res.status(400).json({ error: 'Identificador de responsable asignado inválido' });
      return;
    }
    try {
      const result = store.createTask(storyId, {
        description: description.trim(),
        assignedToId: parsedAssigneeId,
      });
      res.status(201).json(result);
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.patch('/api/v1/tasks/:taskId', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    if (!taskId || Number.isNaN(taskId)) {
      res.status(400).json({ error: 'ID de tarea inválido' });
      return;
    }
    const existingTask = store.getTaskById(taskId);
    if (!existingTask) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(existingTask.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes acceso a este proyecto' });
      return;
    }

    const { status, assignedToId, description } = req.body ?? {};
    if (status !== undefined && !['TODO', 'IN_PROGRESS', 'TESTING', 'DONE'].includes(status)) {
      res.status(400).json({ error: 'Estado de tarea inválido. Debe ser: TODO, IN_PROGRESS, TESTING o DONE' });
      return;
    }
    if (description !== undefined) {
      if (typeof description !== 'string' || description.trim().length < 3) {
        res.status(400).json({ error: 'La descripción técnica debe tener al menos 3 caracteres' });
        return;
      }
      if (description.trim().length > 500) {
        res.status(400).json({ error: 'La descripción técnica no puede exceder 500 caracteres' });
        return;
      }
    }
    const parsedAssigneeId =
      assignedToId === null || assignedToId === undefined || assignedToId === ''
        ? (assignedToId === null ? null : undefined)
        : Number(assignedToId);
    if (parsedAssigneeId !== undefined && parsedAssigneeId !== null && Number.isNaN(parsedAssigneeId)) {
      res.status(400).json({ error: 'Identificador de responsable asignado inválido' });
      return;
    }

    try {
      const result = store.updateTask(taskId, {
        ...(status !== undefined ? { status: status as TaskStatus } : {}),
        ...(parsedAssigneeId !== undefined ? { assignedToId: parsedAssigneeId } : {}),
        ...(description !== undefined ? { description: description.trim() } : {}),
      });
      res.json(result);
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.delete('/api/v1/tasks/:taskId', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    if (!taskId || Number.isNaN(taskId)) {
      res.status(400).json({ error: 'ID de tarea inválido' });
      return;
    }
    const existingTask = store.getTaskById(taskId);
    if (!existingTask) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(existingTask.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes acceso a este proyecto' });
      return;
    }

    try {
      store.deleteTask(taskId);
      res.json({ ok: true });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- EPICS (RF3, HU #4) ---
  app.get(
    '/api/v1/projects/:projectId/epics',
    authenticateToken,
    requireProjectAccess(['ADMIN', 'PRODUCT_OWNER', 'SCRUM_MASTER', 'DEVELOPER']),
    (req: AuthRequest, res) => {
      const projectId = Number(req.params.projectId);
      res.json({ epics: store.getEpicsByProject(projectId) });
    }
  );

  app.post(
    '/api/v1/projects/:projectId/epics',
    authenticateToken,
    requireProjectAccess(['ADMIN', 'PRODUCT_OWNER', 'SCRUM_MASTER']),
    (req: AuthRequest, res) => {
      const projectId = Number(req.params.projectId);
      const { name, description, colorHex } = req.body ?? {};

      if (!name || typeof name !== 'string' || name.trim().length < 3) {
        res.status(400).json({ error: 'El nombre de la Épica debe tener al menos 3 caracteres' });
        return;
      }
      if (name.trim().length > 100) {
        res.status(400).json({ error: 'El nombre de la Épica no puede exceder 100 caracteres' });
        return;
      }
      if (colorHex && !/^#([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6})$/.test(colorHex.trim())) {
        res.status(400).json({ error: 'El color debe tener un formato hexadecimal válido (ej: #8B5CF6)' });
        return;
      }

      try {
        const epic = store.createEpic(projectId, {
          name: name.trim(),
          description: typeof description === 'string' ? description.trim() : '',
          colorHex: colorHex ? colorHex.trim() : '#8B5CF6',
        });
        res.status(201).json({ epic });
      } catch (err: any) {
        res.status(err.status || 400).json({ error: err.message });
      }
    }
  );

  app.patch('/api/v1/epics/:epicId', authenticateToken, (req: AuthRequest, res) => {
    const epicId = Number(req.params.epicId);
    if (!epicId || Number.isNaN(epicId)) {
      res.status(400).json({ error: 'ID de Épica inválido' });
      return;
    }
    const existingEpic = store.getEpicById(epicId);
    if (!existingEpic) {
      res.status(404).json({ error: 'Épica no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, existingEpic.projectId);
    if (!role || (role !== 'ADMIN' && role !== 'PRODUCT_OWNER' && role !== 'SCRUM_MASTER')) {
      res.status(403).json({ error: 'No tienes permisos para modificar Épicas en este proyecto' });
      return;
    }

    const { name, description, colorHex } = req.body ?? {};
    if (name !== undefined && (typeof name !== 'string' || name.trim().length < 3)) {
      res.status(400).json({ error: 'El nombre de la Épica debe tener al menos 3 caracteres' });
      return;
    }
    if (colorHex !== undefined && !/^#([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6})$/.test(String(colorHex).trim())) {
      res.status(400).json({ error: 'El color debe tener un formato hexadecimal válido (ej: #8B5CF6)' });
      return;
    }

    try {
      const updated = store.updateEpic(epicId, {
        ...(name !== undefined ? { name: name.trim() } : {}),
        ...(description !== undefined ? { description: String(description).trim() } : {}),
        ...(colorHex !== undefined ? { colorHex: String(colorHex).trim() } : {}),
      });
      res.json({ epic: updated });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.delete('/api/v1/epics/:epicId', authenticateToken, (req: AuthRequest, res) => {
    const epicId = Number(req.params.epicId);
    if (!epicId || Number.isNaN(epicId)) {
      res.status(400).json({ error: 'ID de Épica inválido' });
      return;
    }
    const existingEpic = store.getEpicById(epicId);
    if (!existingEpic) {
      res.status(404).json({ error: 'Épica no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, existingEpic.projectId);
    if (!role || (role !== 'ADMIN' && role !== 'PRODUCT_OWNER' && role !== 'SCRUM_MASTER')) {
      res.status(403).json({ error: 'No tienes permisos para eliminar Épicas en este proyecto' });
      return;
    }

    try {
      store.deleteEpic(epicId);
      res.json({ ok: true });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- IMPEDIMENTS (RF5, RF6, HU #9) ---
  app.get('/api/v1/tasks/:taskId/impediments', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    const task = store.getTaskById(taskId);
    if (!task) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(task.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes acceso a este proyecto' });
      return;
    }

    res.json({ impediments: store.getImpedimentsByTask(taskId) });
  });

  app.post('/api/v1/tasks/:taskId/impediments', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    const task = store.getTaskById(taskId);
    if (!task) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(task.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }
    // Autorización estricta: Solo Developer y Scrum Master del proyecto pueden registrar impedimentos (RF5 / HU #9)
    if (!store.canReportImpediment(req.user!, story.projectId)) {
      res.status(403).json({
        error: 'Solo los roles Developer y Scrum Master del proyecto pueden registrar impedimentos (RF5 / HU #9)',
      });
      return;
    }

    const { description } = req.body ?? {};
    if (!description || typeof description !== 'string' || description.trim().length < 5) {
      res.status(400).json({ error: 'La descripción del impedimento debe tener al menos 5 caracteres' });
      return;
    }
    if (description.trim().length > 500) {
      res.status(400).json({ error: 'La descripción del impedimento no puede exceder 500 caracteres' });
      return;
    }

    try {
      const impediment = store.createImpediment(taskId, req.user!, { description: description.trim() });
      const updatedTask = store.getTaskById(taskId);
      res.status(201).json({ impediment, task: updatedTask });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  app.patch('/api/v1/impediments/:impedimentId/resolve', authenticateToken, (req: AuthRequest, res) => {
    const impedimentId = Number(req.params.impedimentId);
    const impediment = store.getImpedimentById(impedimentId);
    if (!impediment) {
      res.status(404).json({ error: 'Impedimento no encontrado' });
      return;
    }
    const task = store.getTaskById(impediment.taskId);
    if (!task) {
      res.status(404).json({ error: 'Tarea asociada no encontrada' });
      return;
    }
    const story = store.getStoryById(task.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }

    // Autorización estricta: La resolución de impedimentos corresponde exclusivamente al Scrum Master (RF6 / HU #9)
    if (!store.canResolveImpediment(req.user!, story.projectId)) {
      res.status(403).json({
        error: 'Solo el Scrum Master asignado al proyecto puede resolver impedimentos (RF6 / HU #9)',
      });
      return;
    }

    const { resolutionComment } = req.body ?? {};
    if (!resolutionComment || typeof resolutionComment !== 'string' || resolutionComment.trim().length < 3) {
      res.status(400).json({ error: 'El comentario de resolución debe tener al menos 3 caracteres' });
      return;
    }
    if (resolutionComment.trim().length > 500) {
      res.status(400).json({ error: 'El comentario de resolución no puede exceder 500 caracteres' });
      return;
    }

    try {
      const resolved = store.resolveImpediment(impedimentId, req.user!, {
        resolutionComment: resolutionComment.trim(),
      });
      const updatedTask = store.getTaskById(task.id);
      res.json({ impediment: resolved, task: updatedTask });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- TASK COMMENTS (HU #12, RF6) ---
  app.get('/api/v1/tasks/:taskId/comments', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    const task = store.getTaskById(taskId);
    if (!task) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(task.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }
    // Lectura autorizada: Todos los usuarios con acceso autorizado al proyecto (Developer, SM, PO, Admin)
    const role = getEffectiveRole(req.user!, story.projectId);
    if (!role) {
      res.status(403).json({ error: 'No tienes acceso a este proyecto' });
      return;
    }
    res.json({ comments: store.getCommentsByTask(taskId) });
  });

  app.post('/api/v1/tasks/:taskId/comments', authenticateToken, (req: AuthRequest, res) => {
    const taskId = Number(req.params.taskId);
    const task = store.getTaskById(taskId);
    if (!task) {
      res.status(404).json({ error: 'Tarea no encontrada' });
      return;
    }
    const story = store.getStoryById(task.userStoryId);
    if (!story) {
      res.status(404).json({ error: 'Historia asociada no encontrada' });
      return;
    }

    // Autorización estricta: Publicación restringida a Developer y Scrum Master del proyecto (HU #12)
    if (!store.canPostComment(req.user!, story.projectId)) {
      res.status(403).json({
        error: 'Solo los roles Developer y Scrum Master del proyecto pueden publicar comentarios (HU #12)',
      });
      return;
    }

    const { content } = req.body ?? {};
    if (!content || typeof content !== 'string' || !content.trim()) {
      res.status(400).json({ error: 'El contenido del comentario no puede estar vacío' });
      return;
    }
    if (content.trim().length > 1000) {
      res.status(400).json({ error: 'El comentario no puede exceder 1000 caracteres' });
      return;
    }

    try {
      const comment = store.createTaskComment(taskId, req.user!, content.trim());
      const updatedTask = store.getTaskById(taskId);
      res.status(201).json({ comment, task: updatedTask });
    } catch (err: any) {
      res.status(err.status || 400).json({ error: err.message });
    }
  });

  // --- AUDIT LOGS (RNF-06, RF6) ---
  app.get('/api/v1/audit-logs', authenticateToken, (req: AuthRequest, res) => {
    // Consulta protegida de auditoría: Solo Administrador y Scrum Master (RNF-06)
    if (!store.canViewAuditLogs(req.user!)) {
      res.status(403).json({ error: 'Acceso restringido a Administradores y Scrum Masters' });
      return;
    }

    const { action, limit } = req.query;
    const logs = store.getAuditLogs({
      action: action ? (String(action) as any) : undefined,
      limit: limit ? Number(limit) : 100,
    });
    res.json({ auditLogs: logs });
  });

  // --- NOTIFICATIONS (RF-15) ---
  app.get('/api/v1/notifications', authenticateToken, (req: AuthRequest, res) => {
    res.json({ notifications: store.getNotifications(req.user!.id) });
  });

  app.post('/api/v1/notifications/read', authenticateToken, (req: AuthRequest, res) => {
    const notificationId = req.body?.notificationId ? Number(req.body.notificationId) : undefined;
    store.markNotificationRead(req.user!.id, notificationId);
    res.json({ notifications: store.getNotifications(req.user!.id) });
  });

  // --- AI ASSISTANT (RF-05, 8s strict timeout, server-side @google/genai) ---
  app.post('/api/v1/ai/generate-story', authenticateToken, async (req: AuthRequest, res) => {
    const { prompt, projectId } = req.body ?? {};
    if (!prompt || String(prompt).trim().length < 5) {
      res.status(400).json({ error: 'Ingresa al menos 5 caracteres para asistir a la IA' });
      return;
    }

    if (projectId) {
      const role = getEffectiveRole(req.user!, Number(projectId));
      if (role === 'DEVELOPER') {
        res.status(403).json({
          error: 'Solo Product Owner, Scrum Master o Admin pueden generar historias con IA',
        });
        return;
      }
    }

    if (!aiClient) {
      res.status(503).json({
        error: 'El asistente de IA no está disponible temporalmente. Puedes continuar escribiendo manualmente',
      });
      return;
    }

    const timeoutPromise = new Promise<never>((_, reject) => {
      setTimeout(() => {
        reject(Object.assign(new Error('AI_TIMEOUT'), { status: 504 }));
      }, AI_TIMEOUT_MS);
    });

    try {
      const generationPromise = aiClient.models.generateContent({
        model: 'gemini-4-hydrogen',
        contents: `Genera una historia de usuario Scrum profesional y concisa en español basada en esta idea o título: "${String(prompt).trim()}".`,
        config: {
          systemInstruction:
            'Eres un Product Owner senior experto en metodología Scrum. Responde únicamente con JSON estructurado en español. Los criterios de aceptación deben ser verificables, claros y entre 3 y 4 viñetas.',
          responseMimeType: 'application/json',
          responseSchema: {
            type: Type.OBJECT,
            properties: {
              role: {
                type: Type.STRING,
                description: 'Rol del usuario (ej. usuario móvil, administrador, cliente)',
              },
              action: {
                type: Type.STRING,
                description: 'Acción que desea realizar el usuario',
              },
              benefit: {
                type: Type.STRING,
                description: 'Beneficio o valor de negocio obtenido',
              },
              acceptanceCriteria: {
                type: Type.ARRAY,
                items: { type: Type.STRING },
                description: 'Lista de 3 a 4 criterios de aceptación verificables',
              },
            },
            required: ['role', 'action', 'benefit', 'acceptanceCriteria'],
          },
        },
      });

      const response = await Promise.race([generationPromise, timeoutPromise]);
      const rawText = (response.text ?? '{}').trim();
      const parsed = JSON.parse(rawText);

      res.json({
        draft: {
          role: String(parsed.role || 'usuario del sistema'),
          action: String(parsed.action || String(prompt).trim()),
          benefit: String(parsed.benefit || 'agilizar el flujo operativo'),
          acceptanceCriteria: Array.isArray(parsed.acceptanceCriteria)
            ? parsed.acceptanceCriteria.map(String)
            : [],
        },
      });
    } catch (err: any) {
      console.warn('[AI Assistant]', err?.message || err);
      res.status(err?.status === 504 ? 504 : 503).json({
        error:
          'El asistente de IA no está disponible temporalmente. Puedes continuar escribiendo manualmente',
      });
    }
  });

  // Vite dev middleware or static prod serving
  if (!isProd) {
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(process.cwd(), 'dist');
    app.use(
      express.static(distPath, {
        maxAge: '1y',
        immutable: true,
        setHeaders: (res, filePath) => {
          if (filePath.endsWith('.html')) {
            res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
          } else if (filePath.includes('assets')) {
            res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
          }
        },
      })
    );
    app.get('*', (_req, res) => {
      res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Agile Velocity server running on http://localhost:${PORT}`);
  });
}

startServer();
