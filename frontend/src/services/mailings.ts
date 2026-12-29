import { fetchAllConcerts, fetchMailingPreview, fetchMailings, fetchTickets } from './api';
import type { Concert, MailingAudience, MailingKind, MailingPreview, MailingRecipient, MailingRecord, Ticket } from '../types';
import { previewHasEvent } from '../utils/organizerPreview';

const when = (value?: string | null) => {
  if (!value) return 'уточняется';
  return new Intl.DateTimeFormat('ru-RU', {
    timeZone: 'Europe/Moscow',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  }).format(new Date(value));
};

export const defaultAudience = (kind: MailingKind): MailingAudience =>
  kind === 'REMINDER' ? 'TICKET_HOLDERS' : 'WITH_HOLDS';

export const mailingKindLabel = (kind: MailingKind | string) => ({
  DATE_CHANGE: 'Изменение даты',
  CANCELLATION: 'Отмена мероприятия',
  REMINDER: 'Напоминание',
  CUSTOM: 'Своё письмо'
}[kind] || kind);

export const mailingStatusLabel = (status: string) => ({
  SENT: 'Отправлено',
  PARTIAL: 'Частично',
  FAILED: 'Не отправлено'
}[status] || status);

const template = (concert: Concert, kind: MailingKind, dateValue?: string | null, placeholder = false) => {
  const title = concert.title || 'мероприятие';
  const date = placeholder ? '{date}' : when(dateValue || concert.concertDate);
  const venue = concert.venue || 'площадка уточняется';
  if (kind === 'DATE_CHANGE') {
    return {
      subject: `Изменение даты: ${title}`,
      body: `Здравствуйте, {name}!\n\nДата мероприятия «${title}» изменилась.\nНовая дата и время: ${date}\nМесто проведения: ${venue}\n\nВаши билеты остаются действительными. Если новая дата вам не подходит, ответьте на это письмо.\n\nС уважением,\nкоманда App Tickit`
    };
  }
  if (kind === 'CANCELLATION') {
    return {
      subject: `Отмена мероприятия: ${title}`,
      body: `Здравствуйте, {name}!\n\nМероприятие «${title}» отменено.\nДата, которая была указана ранее: ${date}\nМесто проведения: ${venue}\n\nПо вопросам возврата ответьте на это письмо или свяжитесь с организатором.\n\nС уважением,\nкоманда App Tickit`
    };
  }
  if (kind === 'CUSTOM') {
    return {
      subject: title,
      body: `Здравствуйте, {name}!\n\nСообщение по мероприятию «${title}».\nДата и время: ${date}\nМесто проведения: ${venue}\n\nС уважением,\nкоманда App Tickit`
    };
  }
  return {
    subject: `Напоминание: ${title}`,
    body: `Здравствуйте, {name}!\n\nНапоминаем о мероприятии «${title}».\nДата и время: ${date}\nМесто проведения: ${venue}\n\nВозьмите с собой билет: QR-код можно показать с телефона или распечатать заранее.\n\nС уважением,\nкоманда App Tickit`
  };
};

const recipientsFromTickets = (
  tickets: Ticket[],
  concertId: number,
  audience: MailingAudience,
  sessionStartsAt?: string | null
): MailingRecipient[] => {
  const unique = new Map<string, MailingRecipient>();
  tickets.forEach((ticket) => {
    if (ticket.concertId !== concertId || !previewHasEvent(ticket.concertId) || !ticket.buyerEmail) return;
    const sold = ticket.status === 'SOLD' || ticket.status === 'USED';
    const held = audience === 'WITH_HOLDS' && ticket.status === 'RESERVED';
    if (!sold && !held) return;
    const key = ticket.buyerEmail.trim().toLowerCase();
    if (!unique.has(key)) {
      unique.set(key, {
        reservationId: ticket.reservationId,
        buyerName: ticket.buyerName,
        email: ticket.buyerEmail.trim(),
        sessionStartsAt: sessionStartsAt || null
      });
    }
  });
  return [...unique.values()];
};

export async function loadMailingPreview(
  concertId: number,
  kind: MailingKind,
  audience: MailingAudience,
  sessionId?: number | null,
  sessionStartsAt?: string | null,
  manySessions = false
): Promise<MailingPreview> {
  try {
    const preview = await fetchMailingPreview(concertId, kind, audience, sessionId);
    if (preview && Array.isArray(preview.recipients)) {
      return { ...preview, live: true };
    }
  } catch {
    // Список получателей собирается из билетов, пока backend не перезапущен.
  }
  const [concerts, tickets] = await Promise.all([fetchAllConcerts(), fetchTickets()]);
  const concert = concerts.find((item) => item.id === concertId);
  if (!concert) {
    throw new Error('Мероприятие не найдено');
  }
  const recipients = recipientsFromTickets(tickets, concertId, audience, sessionStartsAt);
  const text = template(concert, kind, sessionStartsAt, manySessions && !sessionId);
  return {
    concertId,
    concertTitle: concert.title,
    kind,
    audience,
    subject: text.subject,
    body: text.body,
    recipientCount: recipients.length,
    recipients,
    live: false
  };
}

export async function loadMailingHistory(concertId?: number | null): Promise<{ items: MailingRecord[]; live: boolean }> {
  try {
    const items = await fetchMailings(concertId);
    if (Array.isArray(items)) {
      return { items, live: true };
    }
  } catch {
    // История появится после перезапуска backend.
  }
  return { items: [], live: false };
}
