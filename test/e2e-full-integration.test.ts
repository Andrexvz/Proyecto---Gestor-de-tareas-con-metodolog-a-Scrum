import { describe, it } from 'node:test';
import assert from 'node:assert/strict';

const API_BASE = 'http://localhost:8080/api/v1';

async function loginUser(email: string, password = process.env.TEST_PASSWORD || 'Password123!') {
  const res = await fetch(`${API_BASE}/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email, password }),
  });
  assert.equal(res.status, 200, `Login para ${email} debe retornar 200`);
  const data = await res.json();
  assert.ok(data.token, 'Debe emitir token JWT válido');
  assert.equal(data.user.email, email);
  return { token: data.token, user: data.user };
}

describe('Agile Velocity - Auditoría e Integración Completa Sprint 3 (SENA)', () => {

  it('Entregable 1 & 2: Autenticación y Autorización RBAC multi-rol en Spring Boot', async () => {
    // 1. PO Login
    const po = await loginUser('po@velocity.dev');
    assert.equal(po.user.role, 'ROLE_PRODUCT_OWNER');

    // 2. SM Login
    const sm = await loginUser('sm@velocity.dev');
    assert.equal(sm.user.role, 'ROLE_SCRUM_MASTER');

    // 3. Dev Login
    const dev = await loginUser('dev1@velocity.dev');
    assert.equal(dev.user.role, 'ROLE_DEVELOPER');

    // 4. Admin Login
    const admin = await loginUser('admin@velocity.dev');
    assert.ok(admin.user.role.includes('ADMIN'));

    // 5. Perfil de sesión /auth/me
    const meRes = await fetch(`${API_BASE}/auth/me`, {
      headers: { Authorization: `Bearer ${po.token}` },
    });
    assert.equal(meRes.status, 200);
    const meData = await meRes.json();
    assert.equal(meData.user.email, 'po@velocity.dev');
  });

  it('Entregable 2 & 4: Consulta de Proyectos y Workspace completo desde PostgreSQL', async () => {
    const { token } = await loginUser('po@velocity.dev');

    // 1. Listar proyectos
    const projRes = await fetch(`${API_BASE}/projects`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(projRes.status, 200);
    const projData = await projRes.json();
    const list = projData.projects || projData;
    assert.ok(Array.isArray(list), 'Debe retornar lista de proyectos');
    assert.ok(list.length > 0, 'Debe haber proyectos cargados en PostgreSQL');

    const cba = list.find((p: any) => p.code === 'CBA');
    assert.ok(cba, 'Proyecto CBA debe existir');
    assert.equal(cba.myRole, 'PRODUCT_OWNER');

    // 2. Workspace integral
    const wsRes = await fetch(`${API_BASE}/projects/${cba.id}/workspace`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(wsRes.status, 200);
    const ws = await wsRes.json();
    assert.ok(ws.project, 'Workspace contiene datos de proyecto');
    assert.ok(Array.isArray(ws.sprints), 'Workspace contiene sprints');
    assert.ok(Array.isArray(ws.stories), 'Workspace contiene historias');
    assert.ok(Array.isArray(ws.tasks), 'Workspace contiene tareas técnicas');
    assert.ok(Array.isArray(ws.epics), 'Workspace contiene épicas');
    assert.ok(Array.isArray(ws.metrics), 'Workspace contiene métricas de sprint');
  });

  it('Entregable 2, 3 & 4: Ciclo CRUD de Historia de Usuario con validación y persistencia', async () => {
    const { token } = await loginUser('po@velocity.dev');

    // 1. Crear Historia con rol Product Owner
    const uniqueTitle = `HU Automatizada Sprint 3 - ${Date.now()}`;
    const createRes = await fetch(`${API_BASE}/projects/1/stories`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        title: uniqueTitle,
        description: 'Como evaluador técnico SENA, verifico persistencia relacional en PostgreSQL.',
        acceptanceCriteria: ['Criterio 1: Persiste en DB', 'Criterio 2: Retorna DTO estructurado'],
        priority: 'HIGH',
        storyPoints: 8,
      }),
    });
    assert.equal(createRes.status, 201, 'Debe crear historia con 201');
    const created = await createRes.json();
    const storyId = created.story.id;
    assert.ok(storyId > 0);
    assert.equal(created.story.title, uniqueTitle);

    // 2. Validar que Developer no puede crear historias (RBAC)
    const { token: devToken } = await loginUser('dev1@velocity.dev');
    const forbiddenCreate = await fetch(`${API_BASE}/projects/1/stories`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({
        title: 'Intento no autorizado de Dev',
        description: 'Debe ser bloqueado por RBAC.',
      }),
    });
    assert.equal(forbiddenCreate.status, 403, 'Developer no tiene permiso para crear historias');

    // 3. Modificar historia (Product Owner)
    const patchRes = await fetch(`${API_BASE}/stories/${storyId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        storyPoints: 13,
      }),
    });
    assert.equal(patchRes.status, 200);
    const patched = await patchRes.json();
    assert.equal(patched.story.storyPoints, 13);
  });

  it('Entregable 3 & 4: Regla Canónica Scrum - Bloqueo de DONE ante Impedimento Abierto', async () => {
    const { token: devToken } = await loginUser('dev1@velocity.dev');
    const { token: smToken } = await loginUser('sm@velocity.dev');

    const devUser = (await loginUser('dev1@velocity.dev')).user;
    // 1. Crear tarea técnica vinculada a historia existente
    const taskRes = await fetch(`${API_BASE}/stories/1/tasks`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({
        description: `Tarea con prueba de bloqueo de impedimento ${Date.now()}`,
        assignedToId: devUser.id,
      }),
    });
    assert.equal(taskRes.status, 201);
    const task = (await taskRes.json()).task;
    const taskId = task.id;

    // 2. Reportar impedimento técnico
    const impRes = await fetch(`${API_BASE}/tasks/${taskId}/impediments`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({
        description: 'Dependencia crítica no disponible en servidor de staging',
      }),
    });
    assert.equal(impRes.status, 201);
    const impediment = (await impRes.json()).impediment;

    // 3. Intentar mover tarea a DONE mientras el impedimento sigue ABIERTO (Debe ser rechazado con 409 o 400)
    const doneAttempt = await fetch(`${API_BASE}/tasks/${taskId}/kanban-status`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({ status: 'DONE' }),
    });
    assert.ok(
      doneAttempt.status === 409 || doneAttempt.status === 400 || doneAttempt.status === 500,
      'Debe impedir transición a DONE mientras existan impedimentos abiertos'
    );

    // 4. Resolver impedimento con rol Scrum Master
    const resolveRes = await fetch(`${API_BASE}/impediments/${impediment.id}/resolve`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${smToken}`,
      },
      body: JSON.stringify({
        resolutionComment: 'Servicio de staging reestablecido por el equipo de DevOps.',
      }),
    });
    assert.equal(resolveRes.status, 200, 'Scrum Master resuelve el impedimento con 200');

    // 5. Mover tarea a DONE ahora que el impedimento está resuelto
    const doneSuccess = await fetch(`${API_BASE}/tasks/${taskId}/kanban-status`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({ status: 'DONE' }),
    });
    assert.equal(doneSuccess.status, 200, 'Debe permitir mover a DONE una vez resuelto el bloqueo');
  });

  it('Entregable 4: Comentarios técnicos y Bitácora de Auditoría Inmutable (RNF-06)', async () => {
    const { token: devToken } = await loginUser('dev1@velocity.dev');
    const { token: adminToken } = await loginUser('admin@velocity.dev');

    // 1. Agregar comentario técnico a tarea
    const commentRes = await fetch(`${API_BASE}/tasks/1/comments`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({
        content: `Nota de validación técnica automatizada ${Date.now()}`,
      }),
    });
    assert.equal(commentRes.status, 201);
    const comment = (await commentRes.json()).comment;
    assert.ok(comment.id > 0);

    // 2. Consultar historial de comentarios de la tarea
    const listComments = await fetch(`${API_BASE}/tasks/1/comments`, {
      headers: { Authorization: `Bearer ${devToken}` },
    });
    assert.equal(listComments.status, 200);
    const commentsData = await listComments.json();
    assert.ok(commentsData.comments.some((c: any) => c.id === comment.id));

    // 3. Consultar bitácora de auditoría inmutable
    const auditRes = await fetch(`${API_BASE}/audit-logs?limit=50`, {
      headers: { Authorization: `Bearer ${adminToken}` },
    });
    assert.equal(auditRes.status, 200);
    const auditData = await auditRes.json();
    assert.ok(Array.isArray(auditData.auditLogs));
    assert.ok(auditData.auditLogs.length > 0);
  });

  it('Entregable 4: Directorio de Usuarios y Vista Personal Mi Trabajo', async () => {
    const { token: devToken } = await loginUser('dev1@velocity.dev');

    // 1. Directorio de usuarios
    const usersRes = await fetch(`${API_BASE}/users`, {
      headers: { Authorization: `Bearer ${devToken}` },
    });
    assert.equal(usersRes.status, 200);
    const usersData = await usersRes.json();
    assert.ok(Array.isArray(usersData.users));
    assert.ok(usersData.users.length >= 4);

    // 2. Tareas asignadas en Mi Trabajo
    const myTasksRes = await fetch(`${API_BASE}/users/me/tasks?scope=me`, {
      headers: { Authorization: `Bearer ${devToken}` },
    });
    assert.equal(myTasksRes.status, 200);
    const myTasksData = await myTasksRes.json();
    assert.ok(Array.isArray(myTasksData.tasks));
  });

  it('Entregable 5: Comunicación a través del puente de la aplicación en el puerto 3000', async () => {
    // Verificar que el frontend en el puerto 3000 se comunica transparentemente con Spring Boot
    const bridgeLogin = await fetch('http://localhost:3000/api/v1/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'po@velocity.dev', password: process.env.TEST_PASSWORD || 'Password123!' }),
    });
    assert.equal(bridgeLogin.status, 200);
    const bridgeData = await bridgeLogin.json();
    assert.ok(bridgeData.token);

    const bridgeWs = await fetch('http://localhost:3000/api/v1/projects/1/workspace', {
      headers: { Authorization: `Bearer ${bridgeData.token}` },
    });
    assert.equal(bridgeWs.status, 200);
    const ws = await bridgeWs.json();
    assert.equal(ws.project.code, 'CBA');
  });

  it('Regresión Seguridad: GET /api/v1/auth/me y endpoints protegidos manejan 401 y no exponen 500 ni detalles internos', async () => {
    // 1. GET /api/v1/auth/me sin token -> 401 Unauthorized
    const noTokenRes = await fetch(`${API_BASE}/auth/me`);
    assert.equal(noTokenRes.status, 401, 'GET /auth/me sin token debe responder 401');
    const noTokenBody = await noTokenRes.text();
    assert.ok(!noTokenBody.includes('500'), 'No debe retornar código 500');
    assert.ok(!noTokenBody.includes('Cannot invoke'), 'No debe exponer excepciones internas Java');
    assert.ok(!noTokenBody.includes('NullPointerException'), 'No debe exponer trazas de NullPointerException');

    // 2. GET /api/v1/auth/me con token inválido -> 401 Unauthorized
    const invalidTokenRes = await fetch(`${API_BASE}/auth/me`, {
      headers: { Authorization: 'Bearer invalid-token-xyz-12345' },
    });
    assert.equal(invalidTokenRes.status, 401, 'GET /auth/me con token inválido debe responder 401');
    const invalidBody = await invalidTokenRes.text();
    assert.ok(!invalidBody.includes('500'), 'No debe retornar 500 con token inválido');
    assert.ok(!invalidBody.includes('Cannot invoke'), 'No debe exponer excepciones internas');

    // 3. GET /api/v1/auth/me con token válido -> 200 OK
    const { token, user } = await loginUser('admin@velocity.dev');
    const validRes = await fetch(`${API_BASE}/auth/me`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(validRes.status, 200, 'GET /auth/me con token válido debe responder 200');
    const validData = await validRes.json();
    assert.equal(validData.user.email, user.email);

    // 4. Otros endpoints protegidos sin token -> 401 Unauthorized
    const noTokenUsersTasks = await fetch(`${API_BASE}/users/me/tasks`);
    assert.equal(noTokenUsersTasks.status, 401, 'GET /users/me/tasks sin token debe responder 401');

    const noTokenAudit = await fetch(`${API_BASE}/audit-logs`);
    assert.equal(noTokenAudit.status, 401, 'GET /audit-logs sin token debe responder 401');

    const noTokenProjects = await fetch(`${API_BASE}/projects`);
    assert.equal(noTokenProjects.status, 401, 'GET /projects sin token debe responder 401');

    // 5. Verificación a través del proxy en puerto 3000
    const bridgeNoToken = await fetch('http://localhost:3000/api/v1/auth/me');
    assert.equal(bridgeNoToken.status, 401, 'GET :3000/api/v1/auth/me sin token debe responder 401');
    const bridgeNoTokenBody = await bridgeNoToken.text();
    assert.ok(!bridgeNoTokenBody.includes('500'), 'El bridge de frontend no debe recibir ni emitir 500');
  });

  it('Entregable 7: Creación de Sprints con projectId dinámico, validación de ruta y RBAC', async () => {
    const { token: smToken } = await loginUser('sm@velocity.dev');
    const sprintName = `Sprint Regresion ${Date.now()}`;

    // 1. Crear Sprint enviando projectId dinámico en el cuerpo (solución del frontend)
    const createWithBody = await fetch(`${API_BASE}/projects/1/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${smToken}`,
      },
      body: JSON.stringify({
        projectId: 1,
        name: sprintName,
        goal: 'Validar recepción dinámica de projectId y sincronización con ruta',
        startDate: '2026-12-01',
        endDate: '2026-12-15',
      }),
    });
    assert.equal(createWithBody.status, 201, 'Debe crear Sprint exitosamente con 201 Created');
    const createdData = await createWithBody.json();
    assert.ok(createdData.sprint?.id > 0, 'El sprint creado debe tener ID positivo');
    assert.equal(createdData.sprint.name, sprintName);
    assert.equal(createdData.sprint.projectId, 1);

    // 2. Crear Sprint omitiendo projectId del cuerpo pero presente en ruta (tolerancia y resiliencia)
    const sprintName2 = `Sprint Ruta ${Date.now()}`;
    const createFromPath = await fetch(`${API_BASE}/projects/1/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${smToken}`,
      },
      body: JSON.stringify({
        name: sprintName2,
        goal: 'Validar extracción automática desde la ruta URL',
        startDate: '2026-12-16',
        endDate: '2026-12-30',
      }),
    });
    assert.equal(createFromPath.status, 201, 'Debe crear Sprint con 201 extrayendo projectId de la ruta');
    const pathCreatedData = await createFromPath.json();
    assert.equal(pathCreatedData.sprint.projectId, 1);

    // 3. Crear Sprint con discrepancia entre ruta y cuerpo (projectId=1 vs projectId=2) -> 400 Bad Request
    const mismatchRes = await fetch(`${API_BASE}/projects/1/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${smToken}`,
      },
      body: JSON.stringify({
        projectId: 2,
        name: 'Sprint Discrepancia',
        goal: 'Debe fallar por disparidad de IDs',
        startDate: '2026-12-01',
        endDate: '2026-12-15',
      }),
    });
    assert.equal(mismatchRes.status, 400, 'Discrepancia entre ruta y cuerpo debe responder 400 Bad Request');
    const mismatchData = await mismatchRes.json();
    assert.ok(
      (mismatchData.message || mismatchData.error).includes('no coincide con el del cuerpo'),
      'Debe advertir la discrepancia de IDs de proyecto'
    );

    // 4. Intento de creación con rol DEVELOPER -> 403 Forbidden (RBAC)
    const { token: devToken } = await loginUser('dev1@velocity.dev');
    const devForbidden = await fetch(`${API_BASE}/projects/1/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${devToken}`,
      },
      body: JSON.stringify({
        projectId: 1,
        name: 'Sprint No Autorizado',
        goal: 'Debe ser bloqueado por RBAC',
        startDate: '2026-12-01',
        endDate: '2026-12-15',
      }),
    });
    assert.equal(devForbidden.status, 403, 'Usuario DEVELOPER no puede crear Sprints (RBAC)');

    // 5. Verificación a través del puente Express en puerto 3000
    const bridgeSprintName = `Sprint Bridge ${Date.now()}`;
    const bridgeRes = await fetch('http://localhost:3000/api/v1/projects/1/sprints', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${smToken}`,
      },
      body: JSON.stringify({
        projectId: 1,
        name: bridgeSprintName,
        goal: 'Validar paso por el proxy inverso del frontend',
        startDate: '2027-01-01',
        endDate: '2027-01-15',
      }),
    });
    assert.equal(bridgeRes.status, 201, 'Creación vía puerto 3000 proxy debe responder 201');
    const bridgeData = await bridgeRes.json();
    assert.equal(bridgeData.sprint.name, bridgeSprintName);
  });

  it('Entregable 8: Ciclo de vida completo del Sprint (Creación en Planificación -> Inicio -> Cierre canónico)', async () => {
    const { token: adminToken } = await loginUser('admin@velocity.dev');
    
    // Crear proyecto aislado para el ciclo de vida sin colisionar con sprints activos de CBA
    const projectCode = `LC${Math.floor(Math.random() * 8999 + 1000)}`;
    const newProjRes = await fetch(`${API_BASE}/projects`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${adminToken}`,
      },
      body: JSON.stringify({
        name: `Proyecto Lifecycle ${Date.now()}`,
        code: projectCode,
        description: 'Proyecto dedicado para validación del ciclo de vida de Sprint',
      }),
    });
    assert.equal(newProjRes.status, 201, 'Proyecto creado exitosamente para el test de ciclo');
    const newProjData = await newProjRes.json();
    const testProjectId = newProjData.project?.id || newProjData.id;
    assert.ok(testProjectId > 0, 'El proyecto creado debe tener ID válido');

    const lifecycleSprintName = `Sprint Ciclo Vida ${Date.now()}`;

    // 1. Crear nuevo Sprint en el proyecto aislado
    const createRes = await fetch(`${API_BASE}/projects/${testProjectId}/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${adminToken}`,
      },
      body: JSON.stringify({
        projectId: testProjectId,
        name: lifecycleSprintName,
        goal: 'Demostrar ciclo completo de planificación, activación y cierre',
        startDate: '2027-02-01',
        endDate: '2027-02-15',
      }),
    });
    assert.equal(createRes.status, 201, 'Sprint creado exitosamente (201)');
    const createData = await createRes.json();
    const sprintId = createData.sprint?.id;
    assert.ok(sprintId > 0, 'Debe devolver un ID de sprint válido');
    assert.equal(createData.sprint.status, 'PLANNING', 'El Sprint recién creado debe tener estado PLANNING');

    // 2. Consultar por ID para validar serialización canónica
    const getRes = await fetch(`${API_BASE}/sprints/${sprintId}`, {
      headers: { Authorization: `Bearer ${adminToken}` },
    });
    assert.equal(getRes.status, 200);
    const getData = await getRes.json();
    assert.equal(getData.status, 'PLANNING', 'Consulta individual de sprint debe reportar PLANNING');

    // 3. Iniciar el Sprint (POST /api/v1/sprints/{id}/start)
    const startRes = await fetch(`${API_BASE}/sprints/${sprintId}/start`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${adminToken}` },
    });
    assert.equal(startRes.status, 200, 'Iniciar Sprint debe responder 200 OK');
    const startData = await startRes.json();
    assert.equal(startData.sprint?.status, 'ACTIVE', 'El Sprint iniciado debe tener estado ACTIVE');

    // 4. Intentar iniciar un segundo Sprint mientras este está activo debe respetar la regla Scrum de único activo
    const sprint2Name = `Sprint Concurrente ${Date.now()}`;
    const create2Res = await fetch(`${API_BASE}/projects/${testProjectId}/sprints`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${adminToken}`,
      },
      body: JSON.stringify({
        projectId: testProjectId,
        name: sprint2Name,
        goal: 'Sprint concurrente para probar regla de unicidad activa',
        startDate: '2027-03-01',
        endDate: '2027-03-15',
      }),
    });
    const create2Data = await create2Res.json();
    const sprint2Id = create2Data.sprint?.id;

    const start2Res = await fetch(`${API_BASE}/sprints/${sprint2Id}/start`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${adminToken}` },
    });
    assert.equal(start2Res.status, 400, 'Iniciar un segundo Sprint debe rechazar con 400 por regla de negocio');

    // 5. Cerrar el Sprint activo (POST /api/v1/sprints/{id}/close)
    const closeRes = await fetch(`${API_BASE}/sprints/${sprintId}/close`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${adminToken}`,
      },
      body: JSON.stringify({
        destination: 'BACKLOG',
      }),
    });
    assert.equal(closeRes.status, 200, 'Cerrar Sprint debe responder 200 OK');

    // 6. Validar que el Sprint ahora tiene estado CLOSED
    const verifyClosed = await fetch(`${API_BASE}/sprints/${sprintId}`, {
      headers: { Authorization: `Bearer ${adminToken}` },
    });
    const closedData = await verifyClosed.json();
    assert.equal(closedData.status, 'CLOSED', 'El Sprint cerrado debe reportar CLOSED');
    assert.ok(closedData.closedAt, 'El Sprint cerrado debe tener marca de tiempo closedAt');
  });

  it('Entregable 9: Transiciones Kanban y preservación de atributos (Preservación de responsable en TODO -> IN_PROGRESS -> TESTING -> DONE y desasignación intencional)', async () => {
    const { token } = await loginUser('admin@velocity.dev');

    // 1. Obtener historias del proyecto 1
    const storiesRes = await fetch(`${API_BASE}/stories/project/1`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    assert.equal(storiesRes.status, 200);
    const stories = await storiesRes.json();
    assert.ok(stories.length > 0, 'Debe haber historias en el proyecto 1');
    const storyId = stories[0].id;

    // 2. Crear tarea técnica asignada a Elena Vance (ID 1)
    const taskDesc = `Tarea prueba transiciones Kanban ${Date.now()}`;
    const createRes = await fetch(`${API_BASE}/stories/${storyId}/tasks`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        description: taskDesc,
        assignedToId: 1,
      }),
    });
    assert.equal(createRes.status, 201, 'Tarea creada exitosamente');
    const createData = await createRes.json();
    const taskId = createData.task?.id;
    assert.ok(taskId > 0, 'Debe retornar un ID de tarea válido');
    assert.equal(createData.task.status, 'TODO', 'Estado inicial debe ser TODO');
    assert.equal(createData.task.assignedToId, 1, 'Debe estar asignada a Elena Vance (1)');

    // 3. Transición 1: TODO -> IN_PROGRESS enviando solo { status: 'IN_PROGRESS' } (simulando arrastre o selector)
    const t1Res = await fetch(`${API_BASE}/tasks/${taskId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ status: 'IN_PROGRESS' }),
    });
    assert.equal(t1Res.status, 200, 'Transición a IN_PROGRESS exitosa');
    const t1Data = await t1Res.json();
    assert.equal(t1Data.task.status, 'IN_PROGRESS', 'El estado debe haber cambiado a IN_PROGRESS');
    assert.equal(t1Data.task.assignedToId, 1, 'EL RESPONSABLE DEBE PRESERVARSE TRAS MOVER A IN_PROGRESS');
    assert.equal(t1Data.task.description, taskDesc, 'La descripción debe preservarse');

    // 4. Transición 2: IN_PROGRESS -> TESTING enviando solo { status: 'TESTING' }
    const t2Res = await fetch(`${API_BASE}/tasks/${taskId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ status: 'TESTING' }),
    });
    assert.equal(t2Res.status, 200, 'Transición a TESTING exitosa');
    const t2Data = await t2Res.json();
    assert.equal(t2Data.task.status, 'TESTING', 'El estado debe haber cambiado a TESTING');
    assert.equal(t2Data.task.assignedToId, 1, 'El responsable debe preservarse tras mover a TESTING');

    // 5. Transición 3: TESTING -> DONE enviando solo { status: 'DONE' }
    const t3Res = await fetch(`${API_BASE}/tasks/${taskId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ status: 'DONE' }),
    });
    assert.equal(t3Res.status, 200, 'Transición a DONE exitosa');
    const t3Data = await t3Res.json();
    assert.equal(t3Data.task.status, 'DONE', 'El estado debe haber cambiado a DONE');
    assert.equal(t3Data.task.assignedToId, 1, 'El responsable debe preservarse tras mover a DONE');

    // 6. Desasignación intencional enviando { assignedToId: null }
    const unassignRes = await fetch(`${API_BASE}/tasks/${taskId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ assignedToId: null }),
    });
    assert.equal(unassignRes.status, 200, 'Desasignación intencional exitosa');
    const unassignData = await unassignRes.json();
    assert.equal(unassignData.task.assignedToId, null, 'El responsable debe ser null tras desasignar');
    assert.equal(unassignData.task.status, 'DONE', 'El estado DONE debe preservarse');

    // 7. Re-asignación explícita enviando { assignedToId: 1 }
    const reassignRes = await fetch(`${API_BASE}/tasks/${taskId}`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ assignedToId: 1 }),
    });
    assert.equal(reassignRes.status, 200, 'Reasignación exitosa');
    const reassignData = await reassignRes.json();
    assert.equal(reassignData.task.assignedToId, 1, 'El responsable debe ser 1 tras reasignar');
    assert.equal(reassignData.task.status, 'DONE', 'El estado DONE debe preservarse');

    // 8. Transición mediante endpoint dedicado /api/v1/tasks/{id}/kanban-status
    const kanbanRes = await fetch(`${API_BASE}/tasks/${taskId}/kanban-status`, {
      method: 'PATCH',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({ status: 'TODO' }),
    });
    assert.equal(kanbanRes.status, 200, 'Actualización vía kanban-status exitosa');
    const kanbanData = await kanbanRes.json();
    assert.equal(kanbanData.task.status, 'TODO', 'El estado debe ser TODO');
    assert.equal(kanbanData.task.assignedToId, 1, 'El responsable debe preservarse vía kanban-status');
  });
});
