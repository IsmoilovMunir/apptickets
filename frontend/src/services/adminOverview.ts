import { apiClient } from './api';
import {
  fetchAllConcerts,
  fetchOrganizers,
  fetchSchemeRequests,
  fetchSchemeSeatsForPricing,
  fetchTickets
} from './api';
import type { Concert, OrganizerSummary, Ticket } from '../types';
import type { SchemeRequest } from './api';
import { organizerPreview, previewHasEvent } from '../utils/organizerPreview';

export interface OverviewSummary {
  soldToday: number;
  revenueTodayCents: number;
  soldTotal: number;
  revenueTotalCents: number;
  pendingOrders: number;
  pendingTickets: number;
  upcomingEvents: number;
  newSchemeRequests: number;
  organizers: number;
}

export interface OverviewEvent {
  id: number;
  title: string;
  slug: string;
  date: string | null;
  venue: string | null;
  posterUrl: string | null;
  published: boolean;
  organizerName: string | null;
  capacity: number;
  sold: number;
  held: number;
  revenueCents: number;
}

export interface OverviewOrder {
  id: string;
  buyerName: string | null;
  buyerPhone: string | null;
  concertId: number | null;
  concertTitle: string | null;
  ticketCount: number;
  amountCents: number;
  createdAt: string | null;
  expiresAt: string | null;
  status: string;
}

export interface OverviewRequest {
  id: number;
  title: string;
  status: string;
  organizerName: string | null;
  adminComment: string | null;
  schemeName: string | null;
  updatedAt: string | null;
}

export interface OverviewOrganizer {
  id: number;
  name: string;
  enabled: boolean;
  createdAt: string | null;
  eventsCount: number;
  sold: number;
  revenueCents: number;
}

export interface OverviewDaySales {
  date: string;
  sold: number;
  revenueCents: number;
}

export interface AdminOverview {
  platformStaff: boolean;
  platformAdmin: boolean;
  summary: OverviewSummary;
  upcomingEvents: OverviewEvent[];
  pendingOrders: OverviewOrder[];
  schemeRequests: OverviewRequest[];
  organizerSales: OverviewOrganizer[];
  recentOrganizers: OverviewOrganizer[];
  salesByDay: OverviewDaySales[];
}

const moscowDay = (value: Date | string) =>
  new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Moscow',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(typeof value === 'string' ? new Date(value) : value);

const ticketPrice = (ticket: Ticket) => ticket.seat?.priceCents ?? 0;
const isSold = (ticket: Ticket) => ticket.status === 'SOLD' || ticket.status === 'USED';

const requestOrder = (status: string) => (status === 'NEW' ? 0 : status === 'IN_PROGRESS' ? 1 : 2);

async function loadFallback(roles: string[], organizerName: string): Promise<AdminOverview> {
  const platformAdmin = roles.includes('ROLE_ADMIN');
  const platformStaff = platformAdmin || roles.includes('ROLE_MANAGER');

  const [concertsResult, ticketsResult, requestsResult, organizersResult] = await Promise.allSettled([
    fetchAllConcerts(),
    fetchTickets(),
    fetchSchemeRequests(),
    platformAdmin ? fetchOrganizers() : Promise.resolve([] as OrganizerSummary[])
  ]);

  const concerts: Concert[] = (concertsResult.status === 'fulfilled' ? concertsResult.value : [])
    .filter((concert) => previewHasEvent(concert.id));
  const tickets: Ticket[] = (ticketsResult.status === 'fulfilled' ? ticketsResult.value : [])
    .filter((ticket) => previewHasEvent(ticket.concertId));
  const requests: SchemeRequest[] = (requestsResult.status === 'fulfilled' ? requestsResult.value : [])
    .filter((request) => !organizerPreview.value || previewHasEvent(request.concertId));
  const organizers: OrganizerSummary[] = organizersResult.status === 'fulfilled' ? organizersResult.value : [];

  if (concertsResult.status === 'rejected' && ticketsResult.status === 'rejected') {
    throw concertsResult.reason;
  }

  const seatLists = await Promise.all(
    concerts.map(async (concert) => {
      try {
        return await fetchSchemeSeatsForPricing(concert.id);
      } catch {
        return [];
      }
    })
  );

  const organizerByEvent = new Map<number, string>();
  organizers.forEach((organizer) => {
    organizer.events?.forEach((event) => organizerByEvent.set(event.id, organizer.name));
  });

  const today = moscowDay(new Date());
  const startOfToday = new Date(`${today}T00:00:00+03:00`).getTime();

  const soldTickets = tickets.filter(isSold);
  const soldTodayTickets = soldTickets.filter((ticket) => ticket.issuedAt && moscowDay(ticket.issuedAt) === today);
  const pending = tickets.filter((ticket) => ticket.status === 'RESERVED');

  const orders = new Map<string, Ticket[]>();
  pending.forEach((ticket) => {
    const key = ticket.reservationId || ticket.id;
    orders.set(key, [...(orders.get(key) ?? []), ticket]);
  });

  const pendingOrders: OverviewOrder[] = Array.from(orders.entries())
    .map(([id, list]) => ({
      id,
      buyerName: list[0]?.buyerName || null,
      buyerPhone: list[0]?.buyerPhone || null,
      concertId: null,
      concertTitle: null,
      ticketCount: list.length,
      amountCents: list.reduce((sum, ticket) => sum + ticketPrice(ticket), 0),
      createdAt: list.map((ticket) => ticket.issuedAt).filter(Boolean).sort()[0] ?? null,
      expiresAt: null,
      status: 'HELD'
    }))
    .sort((a, b) => (b.createdAt || '').localeCompare(a.createdAt || ''))
    .slice(0, 6);

  const upcoming = concerts
    .filter((concert) => !concert.concertDate || new Date(concert.concertDate).getTime() >= startOfToday)
    .sort((a, b) => (a.concertDate || '9999').localeCompare(b.concertDate || '9999'));

  const upcomingEvents: OverviewEvent[] = upcoming.slice(0, 6).map((concert) => {
    const index = concerts.findIndex((item) => item.id === concert.id);
    const seats = seatLists[index] ?? [];
    const soldSeats = seats.filter((seat) => seat.status === 'SOLD');
    return {
      id: concert.id,
      title: concert.title,
      slug: concert.slug,
      date: concert.concertDate || null,
      venue: concert.venue || null,
      posterUrl: concert.posterUrl || null,
      published: concert.published !== false,
      organizerName: organizerByEvent.get(concert.id) ?? (platformStaff ? null : organizerName || null),
      capacity: seats.filter((seat) => seat.status !== 'BLOCKED').length,
      sold: soldSeats.length,
      held: seats.filter((seat) => seat.status === 'HELD').length,
      revenueCents: soldSeats.reduce((sum, seat) => sum + (seat.priceCents || 0), 0)
    };
  });

  const salesByDay: OverviewDaySales[] = [];
  for (let offset = 6; offset >= 0; offset--) {
    const date = new Date(`${today}T12:00:00+03:00`);
    date.setDate(date.getDate() - offset);
    const key = moscowDay(date);
    const dayTickets = soldTickets.filter((ticket) => ticket.issuedAt && moscowDay(ticket.issuedAt) === key);
    salesByDay.push({
      date: key,
      sold: dayTickets.length,
      revenueCents: dayTickets.reduce((sum, ticket) => sum + ticketPrice(ticket), 0)
    });
  }

  const organizerItems: OverviewOrganizer[] = organizers.map((organizer) => ({
    id: organizer.id,
    name: organizer.name,
    enabled: organizer.enabled,
    createdAt: organizer.createdAt || null,
    eventsCount: organizer.eventsCount,
    sold: organizer.ticketsSold,
    revenueCents: organizer.revenueCents
  }));

  return {
    platformStaff,
    platformAdmin,
    summary: {
      soldToday: soldTodayTickets.length,
      revenueTodayCents: soldTodayTickets.reduce((sum, ticket) => sum + ticketPrice(ticket), 0),
      soldTotal: soldTickets.length,
      revenueTotalCents: soldTickets.reduce((sum, ticket) => sum + ticketPrice(ticket), 0),
      pendingOrders: orders.size,
      pendingTickets: pending.length,
      upcomingEvents: upcoming.length,
      newSchemeRequests: requests.filter((request) => request.status === 'NEW').length,
      organizers: organizers.length
    },
    upcomingEvents,
    pendingOrders,
    schemeRequests: [...requests]
      .sort((a, b) => requestOrder(a.status) - requestOrder(b.status) || (b.updatedAt || '').localeCompare(a.updatedAt || ''))
      .slice(0, 5)
      .map((request) => ({
        id: request.id,
        title: request.title,
        status: request.status,
        organizerName: request.organizerName || request.createdBy || null,
        adminComment: request.adminComment || null,
        schemeName: request.schemeName || null,
        updatedAt: request.updatedAt || null
      })),
    organizerSales: [...organizerItems].sort((a, b) => b.revenueCents - a.revenueCents).slice(0, 6),
    recentOrganizers: [...organizerItems]
      .sort((a, b) => (b.createdAt || '').localeCompare(a.createdAt || ''))
      .slice(0, 5),
    salesByDay
  };
}

export async function fetchAdminOverview(roles: string[], organizerName: string): Promise<AdminOverview> {
  if (organizerPreview.value) {
    return loadFallback(roles, organizerName);
  }
  try {
    const response = await apiClient.get<AdminOverview>('/admin/overview', {
      validateStatus: (status) => status === 200 || status === 401 || status === 404,
      skipAuthRedirect: true
    } as Parameters<typeof apiClient.get>[1]);
    if (response.status === 200 && response.data && response.data.summary && Array.isArray(response.data.upcomingEvents)) {
      return response.data;
    }
  } catch {
    // Данные обзора собираются из существующих запросов.
  }
  return loadFallback(roles, organizerName);
}
