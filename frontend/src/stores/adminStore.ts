import { defineStore } from 'pinia';
import { login, apiClient } from '../services/api';

const TOKEN_KEY = 'ticketing-token';
const initialToken = localStorage.getItem(TOKEN_KEY) || '';
if (initialToken) {
  apiClient.defaults.headers.common.Authorization = `Bearer ${initialToken}`;
}

function decodeToken(token: string): { roles: string[]; organizerName: string } {
  if (!token) {
    return { roles: [], organizerName: '' };
  }
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown; organizerName?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    const organizerName = typeof data.organizerName === 'string' ? data.organizerName : '';
    return { roles, organizerName };
  } catch {
    return { roles: [], organizerName: '' };
  }
}

const initialSession = decodeToken(initialToken);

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
    setToken(token: string) {
      this.token = token;
      localStorage.setItem(TOKEN_KEY, token);
      const session = decodeToken(token);
      this.roles = session.roles;
      this.organizerName = session.organizerName;
      apiClient.defaults.headers.common.Authorization = `Bearer ${token}`;
    },
    async signIn(username: string, password: string) {
      this.loading = true;
      this.error = null;
      try {
        const response = await login({ username, password });
        this.setToken(response.accessToken);
      } catch (error: unknown) {
        this.error = 'Неверный логин или пароль';
        throw error;
      } finally {
        this.loading = false;
      }
    },
    signOut() {
      this.token = '';
      this.roles = [];
      this.organizerName = '';
      localStorage.removeItem(TOKEN_KEY);
      delete apiClient.defaults.headers.common.Authorization;
    }
  }
});

