import { fetchAdminConcertSessions, fetchConcertSessions, fetchConcertSessionsBySlug, fetchSeats } from './api';
import type { Concert, ConcertSession } from '../types';

const synthetic = async (concert: Concert): Promise<ConcertSession> => {
  const seats = await fetchSeats(concert.id).catch(() => []);
  return {
    id: 0,
    concertId: concert.id,
    startsAt: concert.concertDate,
    eventStartTime: concert.eventStartTime,
    guestStartTime: concert.guestStartTime,
    published: concert.published !== false,
    salesOpen: true,
    seatCount: seats.length,
    availableCount: seats.filter((seat) => seat.status === 'AVAILABLE').length,
    soldCount: seats.filter((seat) => seat.status === 'SOLD').length,
    live: false
  };
};

export const loadPublicSessions = async (concert: Concert): Promise<ConcertSession[]> => {
  try {
    const sessions = concert.slug
      ? await fetchConcertSessionsBySlug(concert.slug)
      : await fetchConcertSessions(concert.id);
    if (sessions.length) {
      return sessions.map((session) => ({ ...session, live: true }));
    }
  } catch {
    // Backend without V17 still serves the event as one session.
  }
  return [await synthetic(concert)];
};

export const loadAdminSessions = async (concert: Concert): Promise<{ sessions: ConcertSession[]; live: boolean }> => {
  try {
    const sessions = await fetchAdminConcertSessions(concert.id);
    return { sessions: sessions.map((session) => ({ ...session, live: true })), live: true };
  } catch {
    return { sessions: [await synthetic(concert)], live: false };
  }
};

export const formatSessionWhen = (value?: string | null) => {
  if (!value) return 'Дата уточняется';
  return new Intl.DateTimeFormat('ru-RU', {
    timeZone: 'Europe/Moscow',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  }).format(new Date(value));
};
