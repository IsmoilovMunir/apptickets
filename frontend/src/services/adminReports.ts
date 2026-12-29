import { apiClient, fetchAllConcerts, fetchOrganizer, fetchOrganizers, fetchTickets } from './api';
import type { Concert, OrganizerSummary, Ticket } from '../types';
import { organizerPreview, previewHasEvent } from '../utils/organizerPreview';

export interface ReportFilters {
  from: string;
  to: string;
  concertId: number | null;
  organizerId: number | null;
  zone: string;
}

export interface AdminReport {
  summary: {
    sold: number;
    revenueCents: number;
    used: number;
    refunds: number;
    refundCents: number;
  };
  byDay: Array<{ date: string; sold: number; revenueCents: number; refunds: number }>;
  byEvent: Array<{
    id: number;
    title: string;
    organizerName: string | null;
    sold: number;
    revenueCents: number;
    refunds: number;
    refundCents: number;
  }>;
  byOrganizer: Array<{
    id: number;
    name: string;
    events: number;
    sold: number;
    revenueCents: number;
    refunds: number;
    refundCents: number;
  }>;
  byZone: Array<{
    name: string;
    sold: number;
    revenueCents: number;
    refunds: number;
    refundCents: number;
  }>;
  refunds: Array<{
    ticketId: string;
    buyerName: string;
    buyerPhone: string;
    concertId: number | null;
    concertTitle: string | null;
    zoneName: string;
    priceCents: number;
    issuedAt: string | null;
  }>;
  events: Array<{ id: number; name: string }>;
  organizers: Array<{ id: number; name: string }>;
  zones: string[];
}

const moscowDay = (value: string | Date) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(new Date(value));

const ticketPrice = (ticket: Ticket) => ticket.seat?.priceCents || 0;

const zoneOf = (ticket: Ticket) => {
  const zone = ticket.seat?.zoneName?.trim();
  if (zone) return zone;
  const category = ticket.seat?.categoryName?.trim();
  return category || 'Без зоны';
};

const inPeriod = (ticket: Ticket, from: string, to: string) => {
  if (!from && !to) return true;
  if (!ticket.issuedAt) return false;
  const day = moscowDay(ticket.issuedAt);
  if (from && day < from) return false;
  if (to && day > to) return false;
  return true;
};

const isSold = (ticket: Ticket) => ticket.status === 'SOLD' || ticket.status === 'USED';

const loadOrganizerMap = async (isAdmin: boolean) => {
  const organizerByEvent = new Map<number, { id: number; name: string }>();
  if (!isAdmin) return { organizers: [] as OrganizerSummary[], organizerByEvent };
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

const buildFallback = async (filters: ReportFilters, isAdmin: boolean): Promise<AdminReport> => {
  const [tickets, concerts, organizerData] = await Promise.all([
    fetchTickets(),
    fetchAllConcerts(),
    loadOrganizerMap(isAdmin)
  ]);
  const concertsById = new Map(concerts.map((concert) => [concert.id, concert]));
  const scoped = tickets.filter((ticket) => {
    if (ticket.status === 'RESERVED') return false;
    if (!previewHasEvent(ticket.concertId)) return false;
    return true;
  });

  const periodTickets = scoped.filter((ticket) => inPeriod(ticket, filters.from, filters.to));
  const events = concerts
    .filter((concert) => previewHasEvent(concert.id))
    .map((concert) => ({ id: concert.id, name: concert.title }))
    .sort((a, b) => a.name.localeCompare(b.name, 'ru'));
  const organizers = organizerData.organizers
    .map((organizer) => ({ id: organizer.id, name: organizer.name }))
    .sort((a, b) => a.name.localeCompare(b.name, 'ru'));
  const zones = [...new Set(periodTickets.map(zoneOf))].sort((a, b) => a.localeCompare(b, 'ru'));

  const filtered = periodTickets.filter((ticket) => {
    if (filters.concertId && ticket.concertId !== filters.concertId) return false;
    if (filters.organizerId) {
      const organizer = ticket.concertId ? organizerData.organizerByEvent.get(ticket.concertId) : undefined;
      if (!organizer || organizer.id !== filters.organizerId) return false;
    }
    if (filters.zone && zoneOf(ticket) !== filters.zone) return false;
    return true;
  });

  let sold = 0;
  let revenueCents = 0;
  let used = 0;
  let refunds = 0;
  let refundCents = 0;
  const dayMap = new Map<string, { sold: number; revenueCents: number; refunds: number }>();
  const eventMap = new Map<number, AdminReport['byEvent'][number]>();
  const organizerMap = new Map<number, AdminReport['byOrganizer'][number] & { eventIds: Set<number> }>();
  const zoneMap = new Map<string, AdminReport['byZone'][number]>();
  const refundRows: AdminReport['refunds'] = [];

  const ensureDay = (day: string) => {
    if (!dayMap.has(day)) dayMap.set(day, { sold: 0, revenueCents: 0, refunds: 0 });
    return dayMap.get(day)!;
  };

  if (filters.from && filters.to) {
    const cursor = new Date(`${filters.from}T12:00:00+03:00`);
    const end = new Date(`${filters.to}T12:00:00+03:00`);
    if (end.getTime() - cursor.getTime() <= 62 * 24 * 60 * 60 * 1000) {
      while (cursor <= end) {
        ensureDay(moscowDay(cursor));
        cursor.setDate(cursor.getDate() + 1);
      }
    }
  }

  filtered.forEach((ticket) => {
    const price = ticketPrice(ticket);
    const zone = zoneOf(ticket);
    const day = ticket.issuedAt ? moscowDay(ticket.issuedAt) : '';
    const concert: Concert | undefined = ticket.concertId ? concertsById.get(ticket.concertId) : undefined;
    const organizer = ticket.concertId ? organizerData.organizerByEvent.get(ticket.concertId) : undefined;
    if (day) ensureDay(day);

    if (ticket.concertId && concert) {
      if (!eventMap.has(ticket.concertId)) {
        eventMap.set(ticket.concertId, {
          id: ticket.concertId,
          title: concert.title,
          organizerName: organizer?.name || null,
          sold: 0,
          revenueCents: 0,
          refunds: 0,
          refundCents: 0
        });
      }
    }
    if (organizer) {
      if (!organizerMap.has(organizer.id)) {
        organizerMap.set(organizer.id, {
          id: organizer.id,
          name: organizer.name,
          events: 0,
          sold: 0,
          revenueCents: 0,
          refunds: 0,
          refundCents: 0,
          eventIds: new Set()
        });
      }
      if (ticket.concertId) organizerMap.get(organizer.id)!.eventIds.add(ticket.concertId);
    }
    if (!zoneMap.has(zone)) {
      zoneMap.set(zone, { name: zone, sold: 0, revenueCents: 0, refunds: 0, refundCents: 0 });
    }

    if (isSold(ticket)) {
      sold += 1;
      revenueCents += price;
      if (ticket.status === 'USED') used += 1;
      if (day) {
        const row = ensureDay(day);
        row.sold += 1;
        row.revenueCents += price;
      }
      const event = ticket.concertId ? eventMap.get(ticket.concertId) : undefined;
      if (event) {
        event.sold += 1;
        event.revenueCents += price;
      }
      const org = organizer ? organizerMap.get(organizer.id) : undefined;
      if (org) {
        org.sold += 1;
        org.revenueCents += price;
      }
      const zoneRow = zoneMap.get(zone)!;
      zoneRow.sold += 1;
      zoneRow.revenueCents += price;
    } else if (ticket.status === 'CANCELLED' && (ticket.paymentStatus === 'PAID' || ticket.paymentStatus === 'REFUNDED' || ticket.paidAt)) {
      refunds += 1;
      refundCents += price;
      if (day) ensureDay(day).refunds += 1;
      const event = ticket.concertId ? eventMap.get(ticket.concertId) : undefined;
      if (event) {
        event.refunds += 1;
        event.refundCents += price;
      }
      const org = organizer ? organizerMap.get(organizer.id) : undefined;
      if (org) {
        org.refunds += 1;
        org.refundCents += price;
      }
      const zoneRow = zoneMap.get(zone)!;
      zoneRow.refunds += 1;
      zoneRow.refundCents += price;
      refundRows.push({
        ticketId: ticket.id,
        buyerName: ticket.buyerName,
        buyerPhone: ticket.buyerPhone,
        concertId: ticket.concertId || null,
        concertTitle: ticket.concertTitle || concert?.title || null,
        zoneName: zone,
        priceCents: price,
        issuedAt: ticket.issuedAt || null
      });
    }
  });

  return {
    summary: { sold, revenueCents, used, refunds, refundCents },
    byDay: [...dayMap.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([date, row]) => ({ date, ...row })),
    byEvent: [...eventMap.values()].sort((a, b) => b.revenueCents - a.revenueCents),
    byOrganizer: [...organizerMap.values()]
      .map(({ eventIds, ...row }) => ({ ...row, events: eventIds.size }))
      .sort((a, b) => b.revenueCents - a.revenueCents),
    byZone: [...zoneMap.values()].sort((a, b) => b.revenueCents - a.revenueCents),
    refunds: refundRows.slice(0, 50),
    events,
    organizers,
    zones
  };
};

const applyPreview = (report: AdminReport): AdminReport => {
  if (!organizerPreview.value) return report;
  const eventIds = new Set(organizerPreview.value.eventIds);
  const byEvent = report.byEvent.filter((row) => eventIds.has(row.id));
  const refunds = report.refunds.filter((row) => row.concertId != null && eventIds.has(row.concertId));
  return {
    ...report,
    byEvent,
    refunds,
    events: report.events.filter((event) => eventIds.has(event.id)),
    summary: {
      sold: byEvent.reduce((sum, row) => sum + row.sold, 0),
      revenueCents: byEvent.reduce((sum, row) => sum + row.revenueCents, 0),
      used: report.summary.used,
      refunds: byEvent.reduce((sum, row) => sum + row.refunds, 0),
      refundCents: byEvent.reduce((sum, row) => sum + row.refundCents, 0)
    }
  };
};

export async function fetchAdminReport(filters: ReportFilters, isAdmin: boolean): Promise<AdminReport> {
  if (!organizerPreview.value) {
    try {
      const response = await apiClient.get<AdminReport>('/admin/reports', {
        params: {
          from: filters.from || undefined,
          to: filters.to || undefined,
          concertId: filters.concertId || undefined,
          organizerId: filters.organizerId || undefined,
          zone: filters.zone || undefined
        },
        validateStatus: (status) => status === 200 || status === 401 || status === 404,
        skipAuthRedirect: true
      } as Parameters<typeof apiClient.get>[1]);
      if (response.status === 200 && response.data?.summary && Array.isArray(response.data.byEvent)) {
        return response.data;
      }
    } catch {
      // Отчёт собирается из билетов и мероприятий.
    }
  }
  return applyPreview(await buildFallback(filters, isAdmin));
}

export async function exportAdminReport(filters: ReportFilters, isAdmin: boolean, report: AdminReport) {
  try {
    if (!organizerPreview.value) {
      const response = await apiClient.get<Blob>('/admin/reports/export', {
        params: {
          from: filters.from || undefined,
          to: filters.to || undefined,
          concertId: filters.concertId || undefined,
          organizerId: filters.organizerId || undefined,
          zone: filters.zone || undefined
        },
        responseType: 'blob',
        validateStatus: (status) => status === 200 || status === 401 || status === 404,
        skipAuthRedirect: true
      } as Parameters<typeof apiClient.get>[1]);
      if (response.status === 200) {
        downloadBlob(response.data, 'sales-report.csv');
        return;
      }
    }
  } catch {
    // Выгрузка собирается на стороне браузера.
  }

  const fallback = report.byEvent.length || report.refunds.length ? report : await fetchAdminReport(filters, isAdmin);
  const lines = [
    'Раздел;Название;Продано;Выручка, ₽;Возвраты;Сумма возвратов, ₽',
    ...fallback.byEvent.map((row) =>
      ['Мероприятие', csv(row.title), row.sold, Math.round(row.revenueCents / 100), row.refunds, Math.round(row.refundCents / 100)].join(';')
    ),
    ...fallback.byOrganizer.map((row) =>
      ['Организатор', csv(row.name), row.sold, Math.round(row.revenueCents / 100), row.refunds, Math.round(row.refundCents / 100)].join(';')
    ),
    ...fallback.byZone.map((row) =>
      ['Зона', csv(row.name), row.sold, Math.round(row.revenueCents / 100), row.refunds, Math.round(row.refundCents / 100)].join(';')
    ),
    '',
    'Возврат;Покупатель;Телефон;Мероприятие;Зона;Цена, ₽',
    ...fallback.refunds.map((row) =>
      [csv(row.ticketId), csv(row.buyerName), csv(row.buyerPhone), csv(row.concertTitle || ''), csv(row.zoneName), Math.round(row.priceCents / 100)].join(';')
    )
  ];
  const blob = new Blob(['\uFEFF' + lines.join('\n')], { type: 'text/csv;charset=utf-8' });
  downloadBlob(blob, 'sales-report.csv');
}

const csv = (value: string) => `"${(value || '').replace(/"/g, '""')}"`;

const downloadBlob = (blob: Blob, filename: string) => {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
};
