import { useEffect, useRef, type RefObject } from 'react';

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(', ');

const dialogStack: symbol[] = [];
let savedBodyOverflow: string | null = null;

function getFocusableElements(container: HTMLElement | null): HTMLElement[] {
  if (!container) return [];
  return Array.from(container.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)).filter(
    (el) => !el.hasAttribute('disabled') && el.getAttribute('aria-hidden') !== 'true'
  );
}

export interface UseDialogA11yOptions {
  open: boolean;
  onClose: () => void;
  dialogRef: RefObject<HTMLElement | null>;
  initialFocusRef?: RefObject<HTMLElement | null>;
  closeOnEscape?: boolean;
}

/**
 * Shared WAI-ARIA dialog accessibility hook:
 * - Stack-aware Escape handling (only topmost dialog closes)
 * - Focus trap (Tab / Shift+Tab + focusin guard)
 * - Initial focus placement and focus restoration on close
 * - Body scroll lock while any dialog is open
 */
export function useDialogA11y({
  open,
  onClose,
  dialogRef,
  initialFocusRef,
  closeOnEscape = true,
}: UseDialogA11yOptions): void {
  const dialogTokenRef = useRef<symbol | null>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  useEffect(() => {
    if (!open || typeof document === 'undefined') return;

    const token = Symbol('dialog');
    dialogTokenRef.current = token;
    previousFocusRef.current = document.activeElement as HTMLElement | null;

    if (dialogStack.length === 0) {
      savedBodyOverflow = document.body.style.overflow;
      document.body.style.overflow = 'hidden';
    }
    dialogStack.push(token);

    const isTopmost = () => dialogStack[dialogStack.length - 1] === token;

    const rafId = window.requestAnimationFrame(() => {
      if (!isTopmost()) return;
      const container = dialogRef.current;
      if (!container) return;

      if (initialFocusRef?.current && container.contains(initialFocusRef.current)) {
        initialFocusRef.current.focus();
        return;
      }
      const focusables = getFocusableElements(container);
      if (focusables.length > 0) {
        focusables[0].focus();
      } else {
        container.focus();
      }
    });

    const handleKeyDown = (e: KeyboardEvent) => {
      if (!isTopmost()) return;
      const container = dialogRef.current;
      if (!container) return;

      if (e.key === 'Escape' && closeOnEscape) {
        e.preventDefault();
        e.stopPropagation();
        onCloseRef.current();
        return;
      }

      if (e.key === 'Tab') {
        const focusables = getFocusableElements(container);
        if (focusables.length === 0) {
          e.preventDefault();
          container.focus();
          return;
        }
        const first = focusables[0];
        const last = focusables[focusables.length - 1];
        const active = document.activeElement as HTMLElement | null;

        if (e.shiftKey) {
          if (!active || active === first || !container.contains(active)) {
            e.preventDefault();
            last.focus();
          }
        } else {
          if (!active || active === last || !container.contains(active)) {
            e.preventDefault();
            first.focus();
          }
        }
      }
    };

    const handleFocusIn = (e: FocusEvent) => {
      if (!isTopmost()) return;
      const container = dialogRef.current;
      if (!container) return;
      const target = e.target as Node | null;
      if (target && !container.contains(target)) {
        const focusables = getFocusableElements(container);
        if (focusables.length > 0) {
          focusables[0].focus();
        } else {
          container.focus();
        }
      }
    };

    window.addEventListener('keydown', handleKeyDown, true);
    document.addEventListener('focusin', handleFocusIn, true);

    return () => {
      window.cancelAnimationFrame(rafId);
      window.removeEventListener('keydown', handleKeyDown, true);
      document.removeEventListener('focusin', handleFocusIn, true);

      const idx = dialogStack.lastIndexOf(token);
      if (idx !== -1) {
        dialogStack.splice(idx, 1);
      }
      if (dialogStack.length === 0 && savedBodyOverflow !== null) {
        document.body.style.overflow = savedBodyOverflow;
        savedBodyOverflow = null;
      }

      const prev = previousFocusRef.current;
      previousFocusRef.current = null;
      if (prev && prev.isConnected && typeof prev.focus === 'function') {
        window.requestAnimationFrame(() => {
          if (dialogStack.length === 0) {
            prev.focus();
          }
        });
      }
    };
  }, [open, dialogRef, initialFocusRef, closeOnEscape]);
}
