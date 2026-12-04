import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { apiFetch, getStoredToken, setOnUnauthorized, setStoredToken } from '../lib/api';
import { useToast } from './ToastContext';
import type { User } from '../types/scrum';

interface AuthContextValue {
  user: User | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

const USER_CACHE_KEY = 'agile_velocity_user';

function safeGetCachedUser(): User | null {
  try {
    if (typeof localStorage !== 'undefined') {
      const cached = localStorage.getItem(USER_CACHE_KEY);
      return cached ? JSON.parse(cached) : null;
    }
  } catch {}
  return null;
}

function safeSetCachedUser(user: User | null) {
  try {
    if (typeof localStorage !== 'undefined') {
      if (user) {
        localStorage.setItem(USER_CACHE_KEY, JSON.stringify(user));
      } else {
        localStorage.removeItem(USER_CACHE_KEY);
      }
    }
  } catch {}
}

export function AuthProvider({
  children,
  initialUser,
}: {
  children?: React.ReactNode;
  initialUser?: User | null;
}) {
  const [user, setUser] = useState<User | null>(() => {
    if (initialUser) return initialUser;
    return getStoredToken() ? safeGetCachedUser() : null;
  });
  const [loading, setLoading] = useState<boolean>(() => {
    const token = getStoredToken();
    if (!token) return false;
    return !safeGetCachedUser();
  });
  const { showToast } = useToast();

  useEffect(() => {
    setOnUnauthorized((message) => {
      safeSetCachedUser(null);
      setUser(null);
      if (message) showToast(message, 'warning');
    });
  }, [showToast]);

  useEffect(() => {
    const token = getStoredToken();
    if (!token) {
      setLoading(false);
      return;
    }
    apiFetch<{ user: User }>('/api/v1/auth/me', { skipAuthRedirect: true })
      .then((res) => {
        if (getStoredToken() !== token) return;
        setUser(res.user);
        safeSetCachedUser(res.user);
      })
      .catch(() => {
        if (getStoredToken() !== token) return;
        setStoredToken(null);
        safeSetCachedUser(null);
        setUser(null);
      })
      .finally(() => setLoading(false));
  }, []);

  const login = useCallback(
    async (email: string, password: string) => {
      const res = await apiFetch<{ token: string; user: User }>('/api/v1/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
        skipAuthRedirect: true,
      });
      setStoredToken(res.token);
      safeSetCachedUser(res.user);
      setUser(res.user);
      showToast('Bienvenido al sistema', 'success');
    },
    [showToast]
  );

  const logout = useCallback(async () => {
    try {
      if (getStoredToken()) {
        await apiFetch('/api/v1/auth/logout', { method: 'POST', skipAuthRedirect: true });
      }
    } catch {
      showToast('La sesión local se cerró, pero no se pudo confirmar la revocación en el servidor.', 'warning');
    } finally {
      setStoredToken(null);
      safeSetCachedUser(null);
      setUser(null);
    }
  }, [showToast]);

  useEffect(() => {
    const token = getStoredToken();
    if (!token) return;
    try {
      const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      const { exp } = JSON.parse(atob(payload));
      if (typeof exp !== 'number') throw new Error('Invalid session');
      const expire = () => {
        if (getStoredToken() !== token) return;
        setStoredToken(null);
        safeSetCachedUser(null);
        setUser(null);
        showToast('Tu sesión ha expirado. Por favor, ingresa nuevamente.', 'warning');
      };
      const remaining = exp * 1000 - Date.now();
      if (remaining <= 0) { expire(); return; }
      const timer = window.setTimeout(expire, Math.min(remaining, 2147483647));
      return () => window.clearTimeout(timer);
    } catch {
      setStoredToken(null);
      safeSetCachedUser(null);
      setUser(null);
    }
  }, [user, showToast]);

  return (
    <AuthContext.Provider value={{ user, loading, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth debe usarse dentro de AuthProvider');
  return ctx;
}
