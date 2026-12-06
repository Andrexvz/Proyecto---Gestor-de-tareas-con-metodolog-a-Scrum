import React from 'react';
import {
  Sparkles,
  LayoutGrid,
  ListTodo,
  BookOpen,
  CalendarRange,
  Kanban,
  BarChart3,
  Brain,
  ChevronRight,
  ShieldCheck,
} from 'lucide-react';
import { Modal, Button } from './ui';
import { formatRoleLabel } from './UIHelpers';
import type { ActiveRoute } from './AppShell';
import type { ProjectSummary } from '../types/scrum';

interface ExploreModalProps {
  open: boolean;
  onClose: () => void;
  userRole?: string;
  projects: ProjectSummary[];
  currentProject: ProjectSummary | null;
  onNavigate: (route: ActiveRoute, projectId?: number) => void;
  onOpenAiCopilot: () => void;
  onOpenStoryModal: () => void;
}

interface CapabilityItem {
  id: string;
  title: string;
  description: string;
  badge: string;
  icon: React.ComponentType<{ className?: string }>;
  disabled?: boolean;
  disabledReason?: string;
  onSelect: () => void;
}

export function ExploreModal({
  open,
  onClose,
  userRole,
  projects,
  currentProject,
  onNavigate,
  onOpenAiCopilot,
  onOpenStoryModal,
}: ExploreModalProps) {
  const targetProject = currentProject ?? projects[0] ?? null;
  const hasProject = targetProject !== null;
  const isDeveloper = userRole === 'ROLE_DEVELOPER' || userRole === 'ROLE_USER';
  const canManageStories =
    userRole === 'ADMIN' ||
    userRole === 'ROLE_ADMINISTRADOR' ||
    userRole === 'ROLE_PRODUCT_OWNER' ||
    userRole === 'ROLE_SCRUM_MASTER';

  const capabilities: CapabilityItem[] = [
    {
      id: 'ai-copilot',
      title: 'Copiloto IA con Gemini',
      description: 'Asistencia Scrum en tiempo real con streaming SSE y modos AUTO, FAST, DEEP, AGENT y TUTOR.',
      badge: 'IA',
      icon: Sparkles,
      onSelect: () => {
        onClose();
        onOpenAiCopilot();
      },
    },
    {
      id: 'projects',
      title: 'Gestión de proyectos Scrum',
      description: 'Explora el portafolio de proyectos, membresías y estado general del equipo.',
      badge: 'Core',
      icon: LayoutGrid,
      onSelect: () => {
        onClose();
        onNavigate('dashboard');
      },
    },
    {
      id: 'backlog',
      title: 'Product Backlog',
      description: 'Prioriza épicas e historias de usuario con estimación de puntos y criterios de aceptación.',
      badge: hasProject ? targetProject.code : 'Sin proyecto',
      icon: ListTodo,
      disabled: !hasProject,
      disabledReason: 'Crea o selecciona un proyecto en el Dashboard primero.',
      onSelect: () => {
        if (!targetProject) return;
        onClose();
        onNavigate('backlog', targetProject.id);
      },
    },
    {
      id: 'stories',
      title: 'Historias de usuario',
      description: canManageStories
        ? 'Crea y edita historias de usuario directamente con validaciones Scrum.'
        : 'Consulta las historias de usuario del proyecto y sus criterios de aceptación.',
      badge: canManageStories ? 'Crear / Editar' : 'Lectura',
      icon: BookOpen,
      disabled: !hasProject,
      disabledReason: 'Requiere un proyecto activo.',
      onSelect: () => {
        if (!targetProject) return;
        onClose();
        if (canManageStories && currentProject) {
          onOpenStoryModal();
        } else {
          onNavigate('backlog', targetProject.id);
        }
      },
    },
    {
      id: 'sprints',
      title: 'Planificación de Sprints',
      description: isDeveloper
        ? 'Consulta el Sprint activo, objetivos y progreso del equipo.'
        : 'Planifica, inicia y cierra Sprints con seguimiento de objetivos.',
      badge: isDeveloper ? 'Consulta' : 'Gestión',
      icon: CalendarRange,
      disabled: !hasProject,
      disabledReason: 'Requiere un proyecto activo.',
      onSelect: () => {
        if (!targetProject) return;
        onClose();
        onNavigate('sprints', targetProject.id);
      },
    },
    {
      id: 'kanban',
      title: 'Tablero Kanban',
      description: 'Gestiona tareas por columna (Por hacer, En progreso, Pruebas, Hecho) en tiempo real.',
      badge: 'Flujo',
      icon: Kanban,
      disabled: !hasProject,
      disabledReason: 'Requiere un proyecto activo.',
      onSelect: () => {
        if (!targetProject) return;
        onClose();
        onNavigate('kanban', targetProject.id);
      },
    },
    {
      id: 'metrics',
      title: 'Métricas de rendimiento',
      description: 'Visualiza velocidad del equipo, burndown del Sprint y métricas reales calculadas.',
      badge: 'Analítica',
      icon: BarChart3,
      disabled: !hasProject,
      disabledReason: 'Requiere un proyecto activo.',
      onSelect: () => {
        if (!targetProject) return;
        onClose();
        onNavigate('metrics', targetProject.id);
      },
    },
    {
      id: 'ai-memory',
      title: 'Memoria y cuota de IA',
      description: 'Revisa preferencias persistentes, historial de conversaciones y estado del proveedor.',
      badge: 'Gemini',
      icon: Brain,
      onSelect: () => {
        onClose();
        onOpenAiCopilot();
      },
    },
  ];

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Explorar Agile Velocity"
      size="lg"
      footer={
        <div className="flex w-full items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-xs text-fog">
            <ShieldCheck className="w-4 h-4 text-iris-violet shrink-0" />
            <span>
              Rol activo:{' '}
              <strong className="text-bone">
                {formatRoleLabel((userRole ?? 'ROLE_USER') as Parameters<typeof formatRoleLabel>[0])}
              </strong>
            </span>
          </div>
          <Button variant="secondary" onClick={onClose}>
            Cerrar
          </Button>
        </div>
      }
    >
      <p className="text-xs text-fog mb-4">
        Accede directamente a los módulos y capacidades disponibles según tu rol.
      </p>
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3" data-testid="explore-capabilities-grid">
        {capabilities.map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.id}
              type="button"
              disabled={item.disabled}
              onClick={item.onSelect}
              data-testid={`explore-item-${item.id}`}
              className={`group text-left p-3.5 rounded-xl border transition-all flex items-start gap-3 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-iris-violet ${
                item.disabled
                  ? 'bg-obsidian/40 border-graphite/60 opacity-60 cursor-not-allowed'
                  : 'bg-obsidian/80 border-graphite hover:border-iris-violet/60 hover:bg-iris-violet/10 cursor-pointer'
              }`}
            >
              <div className="w-9 h-9 rounded-lg bg-iris-violet/15 border border-iris-violet/30 text-iris-violet flex items-center justify-center shrink-0 mt-0.5">
                <Icon className="w-4 h-4" />
              </div>
              <div className="min-w-0 flex-1">
                <div className="flex items-center justify-between gap-2 mb-1">
                  <span className="text-[13px] font-semibold text-bone truncate">{item.title}</span>
                  <span className="text-[10px] font-medium px-2 py-0.5 rounded-full bg-graphite/80 text-fog shrink-0">
                    {item.badge}
                  </span>
                </div>
                <p className="text-[12px] text-fog leading-relaxed">
                  {item.disabled && item.disabledReason ? item.disabledReason : item.description}
                </p>
              </div>
              {!item.disabled && (
                <ChevronRight className="w-4 h-4 text-fog group-hover:text-iris-violet group-hover:translate-x-0.5 transition-all shrink-0 mt-1" />
              )}
            </button>
          );
        })}
      </div>
    </Modal>
  );
}
