import { computed, ref } from 'vue';
import { apiClient } from '../services/api';

export interface CheckinSession {
  sessionId: number | null;
  startsAt: string | null;
  guestStartTime: string | null;
}

export interface CheckinEvent {
  concertId: number;
  title: string;
  organizerName?: string | null;
  sessions: CheckinSession[];
}

const events = ref<CheckinEvent[]>([]);
const eventsLoading = ref(false);
const eventsError = ref('');
const selectedConcertId = ref('');
const selectedSessionKey = ref('');

const moscowDay = (value: string | null) => {
  if (!value) return '';
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Moscow',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(new Date(value));
};

export const sessionKey = (concertId: number, session: CheckinSession) =>
  `${concertId}:${session.sessionId ?? 'none'}:${session.startsAt ?? ''}`;

export const formatCheckinDate = (value: string | null | undefined) => {
  if (!value) return 'дата не указана';
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
};

export const eventLabel = (event: CheckinEvent) =>
  event.organizerName ? `${event.title} · ${event.organizerName}` : event.title;

const selectedEvent = computed(() => events.value.find((event) => String(event.concertId) === selectedConcertId.value) || null);

const sessionOptions = computed(() => {
  if (!selectedEvent.value) return [];
  return selectedEvent.value.sessions.map((session) => ({
    ...session,
    key: sessionKey(selectedEvent.value!.concertId, session)
  }));
});

const selectedSession = computed(() => sessionOptions.value.find((session) => session.key === selectedSessionKey.value) || null);
const canScan = computed(() => !!selectedEvent.value && !!selectedSession.value);

const persistSelection = () => {
  if (!selectedConcertId.value || !selectedSessionKey.value) return;
  sessionStorage.setItem('checkin-concert', selectedConcertId.value);
  sessionStorage.setItem('checkin-session', selectedSessionKey.value);
};

const onConcertChange = () => {
  selectedSessionKey.value = sessionOptions.value.length === 1 ? sessionOptions.value[0].key : '';
  persistSelection();
};

const applyDefaultSelection = () => {
  const savedConcert = sessionStorage.getItem('checkin-concert') || '';
  const savedSession = sessionStorage.getItem('checkin-session') || '';
  if (savedConcert && events.value.some((event) => String(event.concertId) === savedConcert)) {
    selectedConcertId.value = savedConcert;
    const keys = sessionOptions.value.map((session) => session.key);
    if (savedSession && keys.includes(savedSession)) {
      selectedSessionKey.value = savedSession;
      return;
    }
  }

  const today = moscowDay(new Date().toISOString());
  const todays = events.value.flatMap((event) =>
    event.sessions
      .filter((session) => moscowDay(session.startsAt) === today)
      .map((session) => ({ concertId: String(event.concertId), key: sessionKey(event.concertId, session) }))
  );
  if (todays.length === 1) {
    selectedConcertId.value = todays[0].concertId;
    selectedSessionKey.value = todays[0].key;
    persistSelection();
    return;
  }
  if (events.value.length === 1 && events.value[0].sessions.length === 1) {
    selectedConcertId.value = String(events.value[0].concertId);
    selectedSessionKey.value = sessionKey(events.value[0].concertId, events.value[0].sessions[0]);
    persistSelection();
  }
};

const loadEvents = async () => {
  eventsLoading.value = true;
  eventsError.value = '';
  try {
    const { data } = await apiClient.get<CheckinEvent[]>('/checkin/events');
    events.value = Array.isArray(data) ? data : [];
    applyDefaultSelection();
  } catch (err: unknown) {
    const data = (err as { response?: { data?: { message?: string } } })?.response?.data;
    eventsError.value = data?.message || 'Не удалось загрузить мероприятия';
  } finally {
    eventsLoading.value = false;
  }
};

export function useCheckinSelection() {
  return {
    events,
    eventsLoading,
    eventsError,
    selectedConcertId,
    selectedSessionKey,
    selectedEvent,
    sessionOptions,
    selectedSession,
    canScan,
    persistSelection,
    onConcertChange,
    loadEvents
  };
}
