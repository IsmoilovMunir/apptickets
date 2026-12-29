import { defineStore } from 'pinia';
import {
  fetchSelectionHold,
  releaseSelectionHold,
  syncSelectionHold,
  type SelectionHoldPayload,
  type SelectionHoldResponse
} from '../services/api';

const storageKey = (concertId: number, sessionId?: number | null) =>
  sessionId ? `selection-hold:${concertId}:${sessionId}` : `selection-hold:${concertId}`;

const readToken = (concertId: number, sessionId?: number | null) => {
  try {
    return sessionStorage.getItem(storageKey(concertId, sessionId));
  } catch {
    return null;
  }
};

const writeToken = (concertId: number, token: string | null, sessionId?: number | null) => {
  try {
    if (token) sessionStorage.setItem(storageKey(concertId, sessionId), token);
    else sessionStorage.removeItem(storageKey(concertId, sessionId));
  } catch {
    // Хранилище браузера может быть недоступно.
  }
};

const createToken = () => {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) return crypto.randomUUID();
  return `hold-${Date.now()}-${Math.random().toString(16).slice(2)}`;
};

let queue: Promise<unknown> = Promise.resolve();
let ticker: number | null = null;

export const useSelectionHoldStore = defineStore('selectionHold', {
  state: () => ({
    concertId: null as number | null,
    sessionId: null as number | null,
    holdToken: null as string | null,
    expiresAt: null as number | null,
    seatIds: [] as number[],
    danceFloorSeatIds: [] as number[],
    now: Date.now(),
    syncing: false,
    error: null as string | null,
    expiredMessage: null as string | null,
    requestVersion: 0
  }),
  getters: {
    heldSeatIds(state): Set<number> {
      return new Set([...state.seatIds, ...state.danceFloorSeatIds]);
    },
    active(state): boolean {
      return state.expiresAt != null && state.expiresAt > state.now && state.seatIds.length + state.danceFloorSeatIds.length > 0;
    },
    remainingSeconds(state): number {
      if (state.expiresAt == null) return 0;
      return Math.max(0, Math.ceil((state.expiresAt - state.now) / 1000));
    },
    countdown(): string {
      const total = this.remainingSeconds;
      const minutes = Math.floor(total / 60);
      const seconds = total % 60;
      return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`;
    }
  },
  actions: {
    ensureTicker() {
      if (ticker != null || typeof window === 'undefined') return;
      ticker = window.setInterval(() => {
        this.now = Date.now();
        if (this.expiresAt != null && this.expiresAt <= this.now && this.seatIds.length + this.danceFloorSeatIds.length > 0) {
          this.markExpired();
        }
      }, 1000);
    },
    markExpired() {
      this.seatIds = [];
      this.danceFloorSeatIds = [];
      this.expiresAt = null;
      this.expiredMessage = 'Время удержания 15 минут истекло. Места снова свободны, выберите их заново.';
      if (this.concertId != null) writeToken(this.concertId, null, this.sessionId);
      this.holdToken = null;
    },
    applyResponse(concertId: number, response: SelectionHoldResponse) {
      this.concertId = concertId;
      this.holdToken = response.holdToken;
      this.seatIds = [...(response.seatIds || [])];
      this.danceFloorSeatIds = [...(response.danceFloorSeatIds || [])];
      this.expiresAt = response.expiresAt ? new Date(response.expiresAt).getTime() : null;
      const hasSeats = this.seatIds.length + this.danceFloorSeatIds.length > 0;
      writeToken(concertId, hasSeats ? response.holdToken : null, this.sessionId);
      if (!hasSeats) {
        this.holdToken = null;
        this.expiresAt = null;
      } else {
        this.ensureTicker();
      }
    },
    useSession(sessionId?: number | null) {
      this.sessionId = sessionId || null;
    },
    async restore(concertId: number) {
      this.concertId = concertId;
      const token = readToken(concertId, this.sessionId);
      if (!token) return null;
      try {
        const response = await fetchSelectionHold(concertId, token, this.sessionId);
        this.applyResponse(concertId, response);
        return response;
      } catch {
        writeToken(concertId, null, this.sessionId);
        return null;
      }
    },
    sync(concertId: number, payload: Omit<SelectionHoldPayload, 'holdToken'>) {
      const version = ++this.requestVersion;
      const run = async () => {
        const requested =
          (payload.seatIds?.length || 0) +
          (payload.danceFloorQuantity || 0) +
          (payload.categoryQuantities || []).reduce((sum, item) => sum + item.quantity, 0);
        if (requested === 0 && !this.holdToken && !readToken(concertId, this.sessionId)) {
          return null;
        }
        const token = this.concertId === concertId && this.holdToken ? this.holdToken : readToken(concertId, this.sessionId) || createToken();
        this.syncing = true;
        this.error = null;
        try {
          const response = await syncSelectionHold(concertId, { ...payload, holdToken: token, sessionId: this.sessionId });
          if (version === this.requestVersion) {
            this.applyResponse(concertId, response);
            if (requested > 0) this.expiredMessage = null;
          }
          return response;
        } catch (error: unknown) {
          const axiosError = error as { response?: { data?: { message?: string } } };
          if (version === this.requestVersion) {
            this.error = axiosError.response?.data?.message || 'Не удалось удержать выбранные места. Попробуйте ещё раз.';
          }
          throw error;
        } finally {
          if (version === this.requestVersion) this.syncing = false;
        }
      };
      const next = queue.then(run, run);
      queue = next.catch(() => undefined);
      return next;
    },
    async waitForSync() {
      await queue;
    },
    release(concertId: number) {
      this.requestVersion++;
      const run = async () => {
        const token = this.holdToken || readToken(concertId, this.sessionId);
        this.seatIds = [];
        this.danceFloorSeatIds = [];
        this.expiresAt = null;
        this.holdToken = null;
        this.syncing = false;
        writeToken(concertId, null, this.sessionId);
        if (!token) return;
        try {
          await releaseSelectionHold(concertId, token);
        } catch {
          // Истёкшее удержание сервер освободит сам.
        }
      };
      const next = queue.then(run, run);
      queue = next.catch(() => undefined);
      return next;
    },
    forgetAfterReservation(concertId: number) {
      this.seatIds = [];
      this.danceFloorSeatIds = [];
      this.expiresAt = null;
      this.holdToken = null;
      writeToken(concertId, null, this.sessionId);
    }
  }
});
