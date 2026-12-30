import { defineStore } from 'pinia';
import { login, apiClient } from '../services/api';

const TOKEN_KEY = 'ticketing-token';

function readTokenPayload(token: string): { roles: string[]; organizerName: string; exp: number | null } {
  if (!token) {
    return { roles: [], organizerName: '', exp: null };
  }
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown; organizerName?: unknown; exp?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    const organizerName = typeof data.organizerName === 'string' ? data.organizerName : '';
    const exp = typeof data.exp === 'number' ? data.exp : null;
    return { roles, organizerName, exp };
  } catch {
    return { roles: [], organizerName: '', exp: null };
  }
}

export function isAdminTokenExpired(token: string | null | undefined) {
  if (!token) return true;
  const { exp } = readTokenPayload(token);
  return exp == null || exp * 1000 <= Date.now();
}

function readStoredToken() {
  const stored = localStorage.getItem(TOKEN_KEY) || '';
  if (!stored || isAdminTokenExpired(stored)) {
    if (stored) localStorage.removeItem(TOKEN_KEY);
    return '';
  }
  return stored;
}

const initialToken = readStoredToken();
if (initialToken) {
  apiClient.defaults.headers.common.Authorization = `Bearer ${initialToken}`;
}

const initialSession = readTokenPayload(initialToken);

let expiryTimer: number | null = null;

function clearExpiryTimer() {
  if (expiryTimer !== null) {
    window.clearTimeout(expiryTimer);
    expiryTimer = null;
  }
}

function redirectToAdminLogin() {
  if (window.location.pathname.startsWith('/admin') && window.location.pathname !== '/admin') {
    window.location.href = '/admin';
  }
}

export const useAdminStore = defineStore('admin', {
  state: () => ({
    token: initialToken,
    roles: initialSession.roles,
    organizerName: initialSession.organizerName,
    error: '' as string | null,
    loading: false
  }),
  getters: {
    isPlatformAdmin: (state) => state.roles.includes('ROLE_ADMIN'),
    isOrganizer: (state) => state.roles.includes('ROLE_ORGANIZER') && !state.roles.includes('ROLE_ADMIN')
  },
  actions: {
    scheduleExpiryCheck() {
      clearExpiryTimer();
      if (!this.token) return;
      const { exp } = readTokenPayload(this.token);
      if (exp == null) {
        this.expireSession();
        return;
      }
      const delay = Math.max(0, exp * 1000 - Date.now());
      expiryTimer = window.setTimeout(() => {
        this.expireSession();
      }, delay);
    },
    expireSession() {
      if (!this.token && !localStorage.getItem(TOKEN_KEY)) return;
      this.signOut();
      redirectToAdminLogin();
    },
    ensureSession() {
      if (this.token && isAdminTokenExpired(this.token)) {
        this.expireSession();
        return false;
      }
      this.scheduleExpiryCheck();
      return !!this.token;
    },
    setToken(token: string) {
      this.token = token;
      localStorage.setItem(TOKEN_KEY, token);
      const session = readTokenPayload(token);
      this.roles = session.roles;
      this.organizerName = session.organizerName;
      apiClient.defaults.headers.common.Authorization = `Bearer ${token}`;
      this.scheduleExpiryCheck();
    },
    async signIn(username: string, password: string) {
      this.loading = true;
      this.error = null;
      try {
        const response = await login({ username: username.trim(), password });
        if (response.accessToken) {
          this.setToken(response.accessToken);
          return { done: true as const };
        }
        return { done: false as const, challenge: response };
      } catch (error: unknown) {
        this.error = 'Неверный логин или пароль';
        throw error;
      } finally {
        this.loading = false;
      }
    },
    completeLogin(accessToken: string) {
      this.setToken(accessToken);
    },
    signOut() {
      clearExpiryTimer();
      this.token = '';
      this.roles = [];
      this.organizerName = '';
      localStorage.removeItem(TOKEN_KEY);
      delete apiClient.defaults.headers.common.Authorization;
    }
  }
});
