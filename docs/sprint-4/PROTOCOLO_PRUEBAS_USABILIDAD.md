# Protocolo de Pruebas de Usabilidad con Participantes Reales — Agile Velocity (SUS)

Estado: **Pendiente de ejecución con 5 participantes reales.**  
No se simulan participantes, tiempos, errores ni puntuaciones SUS.

## 1. Objetivo de la evaluación

Evaluar la efectividad, eficiencia, prevención de errores, accesibilidad percibida y satisfacción subjetiva (mediante la escala **System Usability Scale — SUS**) de **Agile Velocity** en flujos reales de gestión Scrum, utilizando cuentas y datos de prueba en un entorno aislado.

## 2. Preparación del entorno y cuentas de prueba

- Ejecutar contra entorno local/staging aislado (sin datos reales ni credenciales de producción).
- Cuentas de prueba sugeridas (asignadas temporalmente en entorno aislado):
  - Participante 1: Product Owner (`po@velocity.dev`)
  - Participante 2: Scrum Master (`sm@velocity.dev`)
  - Participante 3: Developer (`dev1@velocity.dev`)
  - Participante 4: Scrum Master / Evaluador móvil (resolución ~`360×800` o `390×844`)
  - Participante 5: Product Owner / Evaluador con navegación por teclado y modo claro

## 3. Instrucciones para los participantes

1. Esta evaluación prueba la aplicación, **no** tus habilidades personales.
2. Realiza cada tarea de forma natural; si algo resulta confuso o difícil, dilo en voz alta (*think-aloud*).
3. No recibirás ayuda paso a paso durante la tarea salvo bloqueo técnico del entorno.
4. Al finalizar las tareas, responde el cuestionario SUS de 10 afirmaciones según tu experiencia inmediata.

## 4. Tareas representativas del sistema

| ID | Tarea | Rol / Contexto | Criterio de éxito |
|---|---|---|---|
| T1 | Iniciar sesión, consultar el Dashboard y cambiar entre modo oscuro y claro | Todos | Accede al Dashboard y cambia el tema con `ThemeModal` sin asistencia |
| T2 | Crear una nueva Historia de Usuario con criterios de aceptación en el Backlog | PO | Historia creada y visible en el Backlog con puntos y prioridad |
| T3 | Iniciar o revisar el Sprint activo y mover una tarea en el Tablero Kanban | SM / DEV | Transición de estado completada o bloqueo por impedimento comprendido |
| T4 | Intentar eliminar una tarea en Kanban y cancelar la acción en el diálogo de confirmación | SM / DEV | Abre confirmación, cancela con `Cancelar` o `Escape` sin eliminar la tarea |
| T5 | Consultar Métricas de Sprint, seleccionar un sprint y abrir el Copiloto IA (cerrar con `Escape`) | Todos | Visualiza distribución/tendencia y abre/cierra el copiloto sin perder contexto |

## 5. Formato de registro de ejecución (por participante)

| Participante | Rol / Dispositivo | Tarea | Tiempo (s) | Éxito (Sí/No) | Errores observados | Dificultad (1–5) | Observaciones |
|---|---|---|---|---|---|---|---|
| P1 | | T1–T5 | | | | | |
| P2 | | T1–T5 | | | | | |
| P3 | | T1–T5 | | | | | |
| P4 | | T1–T5 | | | | | |
| P5 | | T1–T5 | | | | | |

## 6. Cuestionario SUS (System Usability Scale — 10 preguntas)

Escala de 1 (*Totalmente en desacuerdo*) a 5 (*Totalmente de acuerdo*):

1. Creo que me gustaría utilizar este sistema con frecuencia.
2. Encontré el sistema innecesariamente complejo.
3. Pensé que el sistema era fácil de usar.
4. Creo que necesitaría el apoyo de un técnico para poder utilizar este sistema.
5. Encontré que las diversas funciones de este sistema estaban bien integradas.
6. Pensé que había demasiada inconsistencia en este sistema.
7. Imagino que la mayoría de las personas aprenderían a usar este sistema muy rápidamente.
8. Encontré el sistema muy incómodo de usar.
9. Me sentí muy seguro utilizando el sistema.
10. Necesité aprender muchas cosas antes de poder empezar a usar este sistema.

## 7. Fórmula de cálculo de la puntuación SUS

Para cada participante, con respuestas $Q_1 \dots Q_{10} \in \{1, 2, 3, 4, 5\}$:

- **Ítems impares** ($1, 3, 5, 7, 9$): contribución $= Q_i - 1$
- **Ítems pares** ($2, 4, 6, 8, 10$): contribución $= 5 - Q_i$
- **Puntuación SUS individual**:

$$\text{SUS} = 2.5 \times \left(\sum_{i \in \{1,3,5,7,9\}} (Q_i - 1) + \sum_{i \in \{2,4,6,8,10\}} (5 - Q_i)\right)$$

- **Puntuación SUS global**: promedio aritmético de los 5 participantes ($\text{SUS}_{\text{promedio}} \in [0, 100]$).

## 8. Espacios para observaciones y evidencias

- **Resumen de hallazgos transversales**: *(pendiente de ejecución humana)*
- **Evidencias adjuntas (notas, grabaciones o capturas de sesión)**: *(pendiente de ejecución humana)*
