import {
  fetchAllConcerts,
  fetchOrganizer,
  fetchOrganizers,
  fetchPayouts,
  fetchTickets
} from './api';
import type { Concert, OrganizerSummary, PayoutOrganizerRow, PayoutReport, Ticket } from '../types';
import { organizerPreview, previewHasEvent } from '../utils/organizerPreview';

const moscowDay = (value: string) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(new Date(value));

const ticketPrice = (ticket: Ticket) => ticket.seat?.priceCents || 0;

const inPeriod = (ticket: Ticket, from: string, to: string) => {
  if (!ticket.issuedAt) return false;
  const day = moscowDay(ticket.issuedAt);
  return (!from || day >= from) && (!to || day <= to);
};

const loadOrganizerMap = async () => {
  const organizerByEvent = new Map<number, { id: number; name: string }>();
  try {
    const list = await fetchOrganizers();
    const organizers = await Promise.all(
      list.map(async (organizer) => {
        if (organizer.events?.length) return organizer;
        try {
          return await fetchOrganizer(organizer.id);
        } catch {
          return organizer;
        }
      })
    );
    organizers.forEach((organizer) => {
      organizer.events?.forEach((event) => organizerByEvent.set(event.id, { id: organizer.id, name: organizer.name }));
    });
    return { organizers, organizerByEvent };
  } catch {
    return { organizers: [] as OrganizerSummary[], organizerByEvent };
  }
};

export async function loadPayoutReport(from: string, to: string): Promise<PayoutReport> {
  if (!organizerPreview.value) {
    try {
      const report = await fetchPayouts(from, to);
      if (report && Array.isArray(report.organizers)) {
        return { ...report, live: true };
      }
    } catch {
      // Отчёт собирается из билетов, пока backend не перезапущен.
    }
  }
  return buildFallback(from, to);
}

async function buildFallback(from: string, to: string): Promise<PayoutReport> {
  const [tickets, concerts, organizerData] = await Promise.all([
    fetchTickets(),
    fetchAllConcerts(),
    loadOrganizerMap()
  ]);
  const concertsById = new Map(concerts.map((concert) => [concert.id, concert]));
  const rows = new Map<number, PayoutOrganizerRow>();
  const ensure = (id: number, name: string) => {
    if (!rows.has(id)) {
      rows.set(id, {
        organizerId: id,
        organizerName: name,
        feePercent: 0,
        sold: 0,
        grossCents: 0,
        refunds: 0,
        refundCents: 0,
        feeCents: 0,
        dueCents: 0,
        paidCents: 0,
        balanceCents: 0
      });
    }
    return rows.get(id)!;
  };
  organizerData.organizers.forEach((organizer) => ensure(organizer.id, organizer.name));

  tickets.forEach((ticket) => {
    if (ticket.status === 'RESERVED' || !previewHasEvent(ticket.concertId) || !inPeriod(ticket, from, to)) return;
    const concert = ticket.concertId ? concertsById.get(ticket.concertId) as Concert | undefined : undefined;
    const mapped = ticket.concertId ? organizerData.organizerByEvent.get(ticket.concertId) : undefined;
    const organizerId = mapped?.id ?? 0;
    const organizerName = mapped?.name || (concert ? 'Организатор не указан' : 'Организатор не указан');
    const row = ensure(organizerId, organizerName);
    const price = ticketPrice(ticket);
    if (ticket.status === 'SOLD' || ticket.status === 'USED') {
      row.sold += 1;
      row.grossCents += price;
    } else if (ticket.status === 'CANCELLED' && (ticket.paymentStatus === 'PAID' || ticket.paymentStatus === 'REFUNDED' || ticket.paidAt)) {
      row.refunds += 1;
      row.refundCents += price;
    }
  });

  const organizers = [...rows.values()]
    .map((row) => {
      const dueCents = Math.max(0, row.grossCents - row.refundCents - row.feeCents);
      return { ...row, dueCents, balanceCents: dueCents - row.paidCents };
    })
    .sort((a, b) => a.organizerName.localeCompare(b.organizerName, 'ru'));

  return {
    from,
    to,
    grossCents: organizers.reduce((sum, row) => sum + row.grossCents, 0),
    refundCents: organizers.reduce((sum, row) => sum + row.refundCents, 0),
    feeCents: organizers.reduce((sum, row) => sum + row.feeCents, 0),
    dueCents: organizers.reduce((sum, row) => sum + row.dueCents, 0),
    paidCents: 0,
    organizers,
    payouts: [],
    live: false
  };
}
