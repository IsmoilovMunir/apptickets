import axios from 'axios';
import type { SchemeSource, SchemeSourceResponse } from '../utils/schemeEditor';
import type {
  Concert,
  ConcertSession,
  CreateConcertRequest,
  UpdateConcertRequest,
  Seat,
  ReservationResponse,
  Ticket,
  TicketStatus,
  SeatCategorySummary,
  SeatCategoryWithAvailability,
  SeatTableAssignment,
  AdminUser,
  AdminRole,
  BulkCreateSeatsRequest,
  OrganizerSummary,
  PayoutCard,
  Venue,
  VenueDetail,
  VenuePayload,
  PaymentInfo,
  PaymentReview,
  PayoutReport,
  PayoutRecord,
  MailingPreview,
  MailingRecord,
  MailingKind,
  MailingAudience,
  ActionLogEntry,
  ActionKind
} from '../types';

const api = axios.create({
  baseURL: '/api'
});

// Interceptor для автоматической передачи токена
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('ticketing-token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Interceptor для обработки истекших токенов
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const skipAuthRedirect = Boolean((error.config as { skipAuthRedirect?: boolean } | undefined)?.skipAuthRedirect);
    if (!skipAuthRedirect && error.response?.status === 401 && error.config?.url?.startsWith('/admin')) {
      localStorage.removeItem('ticketing-token');
      window.location.href = '/admin';
    }
    return Promise.reject(error);
  }
);

export const fetchConcertsList = async () => {
  const { data } = await api.get<Concert[]>('/concerts');
  return data;
};

export const fetchConcert = async (concertId: number) => {
  const { data } = await api.get<Concert>(`/concerts/${concertId}`);
  return data;
};

export const fetchConcertBySlug = async (slug: string) => {
  // Добавляем timestamp для предотвращения кеширования
  const { data } = await api.get<Concert>(`/concerts/slug/${slug}`, {
    params: { _t: Date.now() }
  });
  return data;
};

export const fetchConcertCategories = async (concertId: number) => {
  const { data } = await api.get<SeatCategorySummary[]>(`/concerts/${concertId}/categories`);
  return data;
};

export const fetchConcertCategoriesWithAvailability = async (concertId: number) => {
  const { data } = await api.get<SeatCategoryWithAvailability[]>(`/concerts/${concertId}/categories-with-availability`);
  return data;
};

export const fetchConcertCategoriesWithAvailabilityBySlug = async (slug: string, sessionId?: number | null) => {
  const { data } = await api.get<SeatCategoryWithAvailability[]>(`/concerts/slug/${slug}/categories-with-availability`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export const fetchSeats = async (concertId: number, sessionId?: number | null) => {
  const { data } = await api.get<Seat[]>(`/concerts/${concertId}/seats`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export interface PriceColor {
  priceCents: number;
  colorHex: string;
}

export const fetchConcertPriceColors = async (concertId: number) => {
  const { data } = await api.get<PriceColor[]>(`/concerts/${concertId}/price-colors`);
  return data;
};

export const fetchAdminPriceColors = async (concertId: number) => {
  const { data } = await api.get<PriceColor[]>(`/admin/concerts/${concertId}/price-colors`);
  return data;
};

export const saveAdminPriceColors = async (concertId: number, colors: PriceColor[]) => {
  const { data } = await api.post<PriceColor[]>(`/admin/concerts/${concertId}/price-colors`, colors);
  return data;
};

export const fetchConcertSessions = async (concertId: number) => {
  const { data } = await api.get<ConcertSession[]>(`/concerts/${concertId}/sessions`);
  return data;
};

export const fetchConcertSessionsBySlug = async (slug: string) => {
  const { data } = await api.get<ConcertSession[]>(`/concerts/slug/${slug}/sessions`);
  return data;
};

export const fetchAdminConcertSessions = async (concertId: number) => {
  const { data } = await api.get<ConcertSession[]>(`/admin/concerts/${concertId}/sessions`, {
    skipAuthRedirect: true
  } as never);
  return data;
};

export const createConcertSession = async (concertId: number, payload: {
  startsAt: string;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  published?: boolean;
  salesOpen?: boolean;
  copyFromSessionId?: number | null;
}) => {
  const { data } = await api.post<ConcertSession>(`/admin/concerts/${concertId}/sessions`, payload);
  return data;
};

export const updateConcertSession = async (concertId: number, sessionId: number, payload: {
  startsAt: string;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  published?: boolean;
  salesOpen?: boolean;
}) => {
  const { data } = await api.put<ConcertSession>(`/admin/concerts/${concertId}/sessions/${sessionId}`, payload);
  return data;
};

export const deleteConcertSession = async (concertId: number, sessionId: number) => {
  await api.delete(`/admin/concerts/${concertId}/sessions/${sessionId}`);
};

export interface CreateReservationPayload {
  concertId: number;
  sessionId?: number | null;
  seatIds?: number[];
  categoryQuantities?: Array<{ categoryId: number; quantity: number }>;
  buyerName: string;
  buyerPhone: string;
  buyerEmail: string;
  holdToken?: string | null;
  promoCode?: string | null;
}

export interface SelectionHoldResponse {
  holdToken: string;
  expiresAt: string | null;
  seatIds: number[];
  danceFloorSeatIds: number[];
  holdSeconds: number;
}

export interface SelectionHoldPayload {
  holdToken?: string | null;
  sessionId?: number | null;
  seatIds?: number[];
  danceFloorQuantity?: number;
  categoryQuantities?: Array<{ categoryId: number; quantity: number }>;
}

export const syncSelectionHold = async (concertId: number, payload: SelectionHoldPayload) => {
  const { data } = await api.post<SelectionHoldResponse>(`/concerts/${concertId}/selection-holds`, payload);
  return data;
};

export const fetchSelectionHold = async (concertId: number, holdToken: string, sessionId?: number | null) => {
  const { data } = await api.get<SelectionHoldResponse>(`/concerts/${concertId}/selection-holds`, {
    params: { holdToken, sessionId: sessionId || undefined }
  });
  return data;
};

export const releaseSelectionHold = async (concertId: number, holdToken: string) => {
  await api.delete(`/concerts/${concertId}/selection-holds`, { params: { holdToken } });
};

export const createReservation = async (payload: CreateReservationPayload) => {
  const { data } = await api.post<ReservationResponse>('/reservations', payload);
  return data;
};

export interface LoginPayload {
  username: string;
  password: string;
}

export interface LoginChallenge {
  status: 'CODE_REQUIRED' | 'TELEGRAM_LINK_REQUIRED';
  challengeId: string;
  expiresIn: number;
  telegramLinked: boolean;
  codeSent: boolean;
  telegramLink?: string | null;
}

export interface LoginSuccess {
  accessToken: string;
  expiresIn: number;
  roles?: string[];
  organizerId?: number | null;
  organizerName?: string | null;
}

export const login = async (payload: LoginPayload) => {
  const { data } = await api.post<LoginChallenge & Partial<LoginSuccess>>('/auth/login', payload);
  return data;
};

export const fetchLoginChallenge = async (challengeId: string) => {
  const { data } = await api.get<LoginChallenge>(`/auth/login/challenge/${challengeId}`);
  return data;
};

export const resendLoginCode = async (challengeId: string) => {
  const { data } = await api.post<LoginChallenge>('/auth/login/resend', { challengeId });
  return data;
};

export const verifyLoginCode = async (challengeId: string, code: string) => {
  const { data } = await api.post<LoginSuccess>('/auth/login/verify', { challengeId, code });
  return data;
};

export interface CreateOrganizerPayload {
  name: string;
  username: string;
  password: string;
  contactName?: string;
  phone?: string;
  email?: string;
}

export const fetchOrganizers = async () => {
  const { data } = await api.get<OrganizerSummary[]>('/admin/organizers');
  return data;
};

export const fetchOrganizer = async (id: number) => {
  const { data } = await api.get<OrganizerSummary>(`/admin/organizers/${id}`);
  return data;
};

export const createOrganizer = async (payload: CreateOrganizerPayload) => {
  const { data } = await api.post<OrganizerSummary>('/admin/organizers', payload);
  return data;
};

export interface UpdateOrganizerPayload {
  name: string;
  username: string;
  password?: string;
  contactName?: string;
  phone?: string;
  email?: string;
  enabled: boolean;
  payoutCardHolder?: string;
  payoutCardBank?: string;
  payoutCardNumber?: string;
  tipsLink?: string;
}

export const updateOrganizerPaymentAccess = async (
  id: number,
  payload: { payoutCardEnabled?: boolean; tipsLinkEnabled?: boolean }
) => {
  const { data } = await api.put<OrganizerSummary>(`/admin/organizers/${id}/payment-access`, payload);
  return data;
};

export const updateOrganizer = async (id: number, payload: UpdateOrganizerPayload) => {
  const { data } = await api.put<OrganizerSummary>(`/admin/organizers/${id}`, payload);
  return data;
};

export const addOrganizerStaff = async (id: number, payload: { username: string; password: string; role: 'ORGANIZER' | 'CHECKIN' }) => {
  const { data } = await api.post<OrganizerSummary>(`/admin/organizers/${id}/staff`, payload);
  return data;
};

export const fetchPayoutCard = async () => {
  const { data } = await api.get<PayoutCard>('/admin/payout-card');
  return data;
};

export const fetchPayoutAccess = async () => {
  const { data } = await api.get<PayoutCard>('/admin/payout-card', { skipAuthRedirect: true } as never);
  return data;
};

export const updatePayoutCard = async (payload: { holder?: string; bank?: string; number?: string; tipsLink?: string }) => {
  const { data } = await api.put<PayoutCard>('/admin/payout-card', payload);
  return data;
};

export const fetchTickets = async (status?: TicketStatus) => {
  const { data } = await api.get<Ticket[]>('/admin/tickets', {
    params: status ? { status } : undefined
  });
  return data;
};

export const confirmTicket = async (ticketId: string) => {
  const { data } = await api.post<Ticket>(`/admin/tickets/${ticketId}/confirm`);
  return data;
};

export const confirmTicketsBulk = async (ticketIds: string[]) => {
  const { data } = await api.post<Ticket[]>('/admin/tickets/confirm', { ticketIds });
  return data;
};

export const cancelTicket = async (ticketId: string, reason: string) => {
  const { data } = await api.post<Ticket>(`/admin/tickets/${ticketId}/cancel`, {
    operator: 'admin-ui',
    reason
  });
  return data;
};

export const cancelTicketsBulk = async (ticketIds: string[], reason: string) => {
  const { data } = await api.post<Ticket[]>('/admin/tickets/cancel', {
    ticketIds,
    reason
  });
  return data;
};

export const fetchSeatCategories = async () => {
  const { data } = await api.get<SeatCategorySummary[]>('/admin/seat-config/categories');
  return data;
};

export const createSeatCategory = async (
  payload: { name: string; priceCents: number; description?: string | null; colorHex?: string | null }
) => {
  const { data } = await api.post<SeatCategorySummary>('/admin/seat-config/categories', payload);
  return data;
};

export const updateSeatCategory = async (
  categoryId: number,
  payload: { name: string; priceCents: number; description?: string | null; colorHex?: string | null }
) => {
  const { data } = await api.put<SeatCategorySummary>(`/admin/seat-config/categories/${categoryId}`, payload);
  return data;
};

export const fetchSeatTableAssignments = async (concertId?: number) => {
  const { data } = await api.get<SeatTableAssignment[]>('/admin/seat-config/tables', {
    params: concertId ? { concertId } : undefined
  });
  return data;
};

export const assignSeatCategory = async (payload: { seatCategoryId: number; tableNumbers: number[]; concertId?: number }) => {
  await api.post('/admin/seat-config/tables/assign-category', payload);
};

export const overrideSeatPrice = async (payload: {
  tableNumber?: number;
  chairNumber?: number | null;
  priceCents?: number | null;
  concertId?: number;
  sessionId?: number | null;
  seatId?: number;
}) => {
  await api.post('/admin/seat-config/tables/override-price', payload);
};

export const bulkCreateSeats = async (payload: BulkCreateSeatsRequest) => {
  const { data } = await api.post<{ created: number; message: string }>('/admin/seat-config/seats/bulk-create', payload);
  return data;
};

export interface SimpleCreateSeatsPayload {
  concertId: number;
  categories: Array<{ categoryId: number; quantity: number }>;
}

export const simpleCreateSeats = async (payload: SimpleCreateSeatsPayload) => {
  const { data } = await api.post<{ created: number; message: string }>('/admin/seat-config/seats/simple-create', payload);
  return data;
};

export interface AddCategorySeatsPayload {
  concertId: number;
  sessionId?: number | null;
  categoryId: number;
  quantity: number;
}

export const addCategorySeats = async (payload: AddCategorySeatsPayload) => {
  const { data } = await api.post<{ created: number; message: string }>('/admin/seat-config/seats/add-category', payload);
  return data;
};

export interface RestaurantTablesPayload {
  concertId: number;
  sessionId?: number | null;
  categoryId: number;
  tablesCount: number;
  chairsPerTable: number;
}

export const addRestaurantTables = async (payload: RestaurantTablesPayload) => {
  const { data } = await api.post<{
    created: number;
    firstTable: number;
    lastTable: number;
    chairsPerTable: number;
  }>('/admin/seat-config/seats/restaurant-tables', payload);
  return data;
};

export const blockSeat = async (seatId: number) => {
  await api.post(`/admin/seat-config/seats/${seatId}/block`);
};

export const unblockSeat = async (seatId: number) => {
  await api.post(`/admin/seat-config/seats/${seatId}/unblock`);
};

export const deleteSeat = async (seatId: number) => {
  await api.delete(`/admin/seat-config/seats/${seatId}`);
};

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export const changePassword = async (request: ChangePasswordRequest) => {
  await api.post('/admin/users/change-password', request);
};

export interface RegisterManagerRequest {
  username: string;
  password: string;
}

export interface ConfirmRegistrationRequest {
  username: string;
  verificationCode: string;
}

export const requestManagerRegistration = async (request: RegisterManagerRequest) => {
  const { data } = await api.post<{ message: string }>('/admin/registration/request', request);
  return data;
};

export const confirmManagerRegistration = async (request: ConfirmRegistrationRequest) => {
  const { data } = await api.post<{ message: string }>('/admin/registration/confirm', request);
  return data;
};

export const fetchAdminUsers = async () => {
  const { data } = await apiClient.get<AdminUser[]>('/admin/users');
  return data;
};

export const createAdminUser = async (payload: {
  username: string;
  password: string;
  roles: AdminRole[];
  organizerId?: number | null;
}) => {
  const { data } = await apiClient.post<AdminUser>('/admin/users', payload);
  return data;
};

export const updateAdminUser = async (id: string, payload: {
  roles?: AdminRole[];
  enabled?: boolean;
  organizerId?: number | null;
  password?: string;
}) => {
  const { data } = await apiClient.put<AdminUser>(`/admin/users/${id}`, payload);
  return data;
};

export const refundTicket = async (ticketId: string, reason?: string) => {
  const { data } = await apiClient.post<Ticket>(`/admin/tickets/${ticketId}/refund`, reason ? {
    reason: reason
  } : {});
  return data;
};

export const refundTicketsBulk = async (ticketIds: string[], reason?: string) => {
  const { data } = await apiClient.post<Ticket[]>('/admin/tickets/refund', {
    ticketIds,
    reason: reason || 'ticket refund'
  });
  return data;
};

export const searchTickets = async (phone?: string, name?: string, ticketId?: string) => {
  const { data } = await apiClient.get<Ticket[]>('/admin/tickets/search', {
    params: {
      ...(phone && { phone }),
      ...(name && { name }),
      ...(ticketId && { ticketId })
    }
  });
  return data;
};

export const fetchUsedTickets = async () => {
  const { data } = await apiClient.get<Ticket[]>('/admin/tickets/used');
  return data;
};

export const revertTicketStatus = async (ticketId: string) => {
  const { data } = await apiClient.post<Ticket>(`/admin/tickets/${ticketId}/revert`);
  return data;
};

// Partner Request API
export const submitPartnerRequest = async (request: {
  fullName: string;
  company: string;
  phone: string;
  email: string;
}) => {
  const { data } = await apiClient.post<{ message: string }>('/partner-request', request);
  return data;
};

// Promo Code API
export interface PromoCodeDto {
  id: number;
  code: string;
  discountPercent: number;
  applicableCategoryIds: number[] | null;
  active: boolean;
  validFrom: string; // ISO 8601 date string
  validTo: string | null; // ISO 8601 date string
  usageLimit: number | null;
  usedCount: number;
  createdAt: string; // ISO 8601 date string
  updatedAt: string; // ISO 8601 date string
}

export interface CreatePromoCodeRequest {
  code: string;
  discountPercent: number;
  applicableCategoryIds: number[] | null;
  active: boolean;
  validFrom: string | null; // ISO 8601 date string
  validTo: string | null; // ISO 8601 date string
  usageLimit: number | null;
}

export interface UpdatePromoCodeRequest {
  code?: string | null;
  discountPercent?: number | null;
  applicableCategoryIds?: number[] | null;
  active?: boolean | null;
  validFrom?: string | null; // ISO 8601 date string
  validTo?: string | null; // ISO 8601 date string
  usageLimit?: number | null;
}

export const fetchPromoCodes = async () => {
  const { data } = await api.get<PromoCodeDto[]>('/promo-codes/admin', { skipAuthRedirect: true } as never);
  return data;
};

export const previewPromoCode = async (payload: {
  code: string;
  concertId?: number;
  seatIds?: number[];
  categoryQuantities?: Array<{ categoryId: number; quantity: number }>;
}) => {
  const { data } = await api.post<{
    code: string;
    discountPercent: number;
    originalAmountCents: number;
    discountedAmountCents: number;
    message: string;
  }>('/promo-codes/preview', payload);
  return data;
};

export const createPromoCode = async (request: CreatePromoCodeRequest) => {
  const { data } = await api.post<PromoCodeDto>('/promo-codes/admin', request);
  return data;
};

export const updatePromoCode = async (id: number, request: UpdatePromoCodeRequest) => {
  const { data } = await api.put<PromoCodeDto>(`/promo-codes/admin/${id}`, request);
  return data;
};

export const deletePromoCode = async (id: number) => {
  await api.delete(`/promo-codes/admin/${id}`);
};

// Admin Concert API
export const fetchAllConcerts = async () => {
  const { data } = await api.get<Concert[]>('/admin/concerts');
  return data;
};

export const createConcert = async (request: CreateConcertRequest) => {
  const { data } = await api.post<Concert>('/admin/concerts', request);
  return data;
};

export const updateConcert = async (id: number, request: UpdateConcertRequest) => {
  const { data } = await api.put<Concert>(`/admin/concerts/${id}`, request);
  return data;
};

export const deleteConcert = async (id: number) => {
  await api.delete(`/admin/concerts/${id}`);
};

export const uploadPoster = async (file: File) => {
  const formData = new FormData();
  formData.append('file', file);
  const { data } = await api.post<{ url: string }>('/admin/concerts/upload/poster', formData, {
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  });
  return data.url;
};

export const uploadScheme = async (file: File) => {
  const formData = new FormData();
  formData.append('file', file);
  const { data } = await api.post<{ url: string }>('/admin/concerts/upload/scheme', formData, {
    headers: {
      'Content-Type': 'multipart/form-data'
    }
  });
  return data.url;
};

export type HallSchemeStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';

export interface HallSchemeIssue {
  level: string;
  code: string;
  message: string;
  targets?: string[] | null;
}

export interface HallSchemeTable {
  tableNumber: number;
  chairsCount: number;
  chairs: number[];
  hasMarker: boolean;
}

export interface HallSchemeLayout {
  tablesCount: number;
  seatsCount: number;
  hasDanceFloor: boolean;
  danceFloorElements: number;
  danceFloorCapacity?: number | null;
  unmarkedCircles: number;
  tables: HallSchemeTable[];
  errors: HallSchemeIssue[];
  warnings: HallSchemeIssue[];
  publishable: boolean;
}

export interface HallScheme {
  id: number;
  name: string;
  venue?: string | null;
  city?: string | null;
  venueId?: number | null;
  description?: string | null;
  status: HallSchemeStatus;
  sourceType: string;
  version: number;
  createdBy?: string | null;
  createdAt: string;
  updatedAt: string;
  hasSvg: boolean;
  tablesCount: number;
  seatsCount: number;
  hasDanceFloor: boolean;
  danceFloorCapacity?: number | null;
  errorsCount: number;
  warningsCount: number;
  publishable: boolean;
  layout?: HallSchemeLayout | null;
}

export interface HallSchemePayload {
  name: string;
  venue?: string;
  city?: string;
  description?: string;
  venueId?: number | null;
}

export interface ConcertSchemeAssignment {
  concertId: number;
  salesSchemeUrl?: string | null;
  schemeId?: number | null;
  schemeName?: string | null;
  schemeVersion?: number | null;
  libraryVersion?: number | null;
  libraryStatus?: string | null;
  updateAvailable: boolean;
}

export interface SchemeTableDifference {
  tableNumber: number;
  schemeChairs: number[];
  databaseChairs: number[];
  message: string;
}

export interface ConcertSchemeLayout {
  concertId: number;
  hasScheme: boolean;
  salesSchemeUrl?: string | null;
  schemeId?: number | null;
  schemeName?: string | null;
  layout?: HallSchemeLayout | null;
  existingSeats: number;
  hasSoldSeats: boolean;
  differences: SchemeTableDifference[];
}

export interface SchemeSeatPosition {
  tableNumber: number;
  chairNumber: number;
}

export interface ConcertSchemeCheck {
  concertId: number;
  hasScheme: boolean;
  matchedCount: number;
  missingInDatabaseCount: number;
  missingOnSchemeCount: number;
  matched: SchemeSeatPosition[];
  missingInDatabase: SchemeSeatPosition[];
  missingOnScheme: SchemeSeatPosition[];
  schemeDanceFloorCapacity?: number | null;
  databaseDanceFloorSeats: number;
  danceFloorMatches: boolean;
}

export const assignConcertScheme = async (concertId: number, schemeId: number) => {
  const { data } = await api.post<ConcertSchemeAssignment>(`/admin/concerts/${concertId}/scheme/${schemeId}`);
  return data;
};

export const fetchConcertSchemeAssignment = async (concertId: number) => {
  const { data } = await api.get<ConcertSchemeAssignment>(`/admin/concerts/${concertId}/scheme`);
  return data;
};

export const fetchConcertSchemeLayout = async (concertId: number, sessionId?: number | null) => {
  const { data } = await api.get<ConcertSchemeLayout>(`/admin/concerts/${concertId}/scheme-layout`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export const fetchConcertSchemeCheck = async (concertId: number, sessionId?: number | null) => {
  const { data } = await api.get<ConcertSchemeCheck>(`/admin/concerts/${concertId}/scheme-check`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export const createSeatsFromScheme = async (
  concertId: number,
  payload: { categoryId: number; danceFloorCapacity?: number | null; replaceExisting?: boolean; sessionId?: number | null }
) => {
  const { data } = await api.post<{ created: number; check: ConcertSchemeCheck }>(
    `/admin/concerts/${concertId}/scheme-seats`,
    payload
  );
  return data;
};

export interface SeatPriceAssignment {
  tableNumber: number;
  chairNumber: number;
  categoryId: number;
  priceOverrideCents: number | null;
}

export const fetchSchemeSeatsForPricing = async (concertId: number, sessionId?: number | null) => {
  const { data } = await api.get<Seat[]>(`/admin/concerts/${concertId}/scheme-seat-list`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export interface SchemePricingSeat {
  tableNumber: number;
  chairNumber: number;
  zoneName: string | null;
  displayRowNumber: number;
  seatId: number | null;
  categoryId: number | null;
  categoryName: string | null;
  priceCents: number;
  priceOverrideCents: number | null;
  status: string | null;
}

export interface SchemePricingLayout {
  hasZones: boolean;
  hasDanceFloor: boolean;
  danceFloorCapacity: number | null;
  danceFloorPriceCents: number;
  seats: SchemePricingSeat[];
}

export const fetchSchemePricingLayout = async (concertId: number, sessionId?: number | null) => {
  const { data } = await api.get<SchemePricingLayout>(`/admin/concerts/${concertId}/scheme-pricing-layout`, {
    params: sessionId ? { sessionId } : undefined
  });
  return data;
};

export const saveSchemeSeatPricing = async (
  concertId: number,
  payload: {
    seats: SeatPriceAssignment[];
    danceFloorCategoryId?: number | null;
    danceFloorPriceOverrideCents?: number | null;
    danceFloorCapacity?: number | null;
    sessionId?: number | null;
  }
) => {
  const { data } = await api.post<{ created: number; updated: number; skipped: number; check: ConcertSchemeCheck }>(
    `/admin/concerts/${concertId}/scheme-seat-pricing`,
    payload
  );
  return data;
};

export type SchemeRequestStatus = 'NEW' | 'IN_PROGRESS' | 'DONE' | 'REJECTED';

export interface SchemeRequestFile {
  id: number;
  originalName: string;
  contentType: string;
  sizeBytes: number;
}

export interface SchemeRequest {
  id: number;
  organizerId?: number | null;
  organizerName?: string | null;
  organizerPhone?: string | null;
  concertId?: number | null;
  concertTitle?: string | null;
  title: string;
  comment?: string | null;
  contactEmail?: string | null;
  status: SchemeRequestStatus;
  adminComment?: string | null;
  schemeId?: number | null;
  schemeName?: string | null;
  schemeStatus?: HallSchemeStatus | null;
  createdBy?: string | null;
  createdAt: string;
  updatedAt: string;
  files: SchemeRequestFile[];
}

export const createSchemeRequest = async (payload: {
  title: string;
  comment?: string;
  contactEmail?: string;
  concertId?: number | null;
  files: File[];
}) => {
  const formData = new FormData();
  formData.append('title', payload.title);
  if (payload.comment) formData.append('comment', payload.comment);
  if (payload.contactEmail) formData.append('contactEmail', payload.contactEmail);
  if (payload.concertId) formData.append('concertId', String(payload.concertId));
  payload.files.forEach((file) => formData.append('files', file));
  const { data } = await api.post<SchemeRequest>('/admin/scheme-requests', formData);
  return data;
};

export const fetchSchemeRequests = async (status?: string) => {
  const { data } = await api.get<SchemeRequest[]>('/admin/scheme-requests', {
    params: status && status !== 'ALL' ? { status } : undefined
  });
  return data;
};

export const fetchSchemeRequest = async (id: number) => {
  const { data } = await api.get<SchemeRequest>(`/admin/scheme-requests/${id}`);
  return data;
};

export const fetchNewSchemeRequestCount = async () => {
  const { data } = await api.get<{ count: number }>('/admin/scheme-requests/new-count');
  return data.count;
};

export const fetchSchemeRequestContactEmail = async () => {
  const { data } = await api.get<{ email: string }>('/admin/scheme-requests/contact-email');
  return data.email;
};

export const fetchSchemeRequestFile = async (requestId: number, fileId: number, download = false) => {
  const { data } = await api.get<Blob>(`/admin/scheme-requests/${requestId}/files/${fileId}`, {
    params: download ? { download: true } : undefined,
    responseType: 'blob'
  });
  return data;
};

export const updateSchemeRequestStatus = async (id: number, status: SchemeRequestStatus, adminComment?: string) => {
  const { data } = await api.put<SchemeRequest>(`/admin/scheme-requests/${id}/status`, { status, adminComment });
  return data;
};

export const linkSchemeRequestScheme = async (id: number, schemeId: number | null) => {
  const { data } = await api.put<SchemeRequest>(`/admin/scheme-requests/${id}/scheme`, { schemeId });
  return data;
};

export const createSchemeFromRequest = async (id: number, fileId?: number | null) => {
  const { data } = await api.post<HallScheme>(`/admin/scheme-requests/${id}/create-scheme`, null, {
    params: fileId ? { fileId } : undefined
  });
  return data;
};

export const fetchHallSchemes = async (params?: { status?: string; query?: string }) => {
  const { data } = await api.get<HallScheme[]>('/admin/schemes', { params });
  return data;
};

export const fetchHallScheme = async (id: number) => {
  const { data } = await api.get<HallScheme>(`/admin/schemes/${id}`);
  return data;
};

export const fetchHallSchemeSvg = async (id: number, download = false) => {
  const { data } = await api.get<Blob>(`/admin/schemes/${id}/svg`, {
    params: download ? { download: true } : undefined,
    responseType: 'blob'
  });
  return data;
};

export const createHallScheme = async (payload: HallSchemePayload) => {
  const { data } = await api.post<HallScheme>('/admin/schemes', payload);
  return data;
};

export const importHallScheme = async (file: File, payload: HallSchemePayload) => {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('name', payload.name);
  if (payload.venue) formData.append('venue', payload.venue);
  if (payload.city) formData.append('city', payload.city);
  if (payload.description) formData.append('description', payload.description);
  if (payload.venueId) formData.append('venueId', String(payload.venueId));
  const { data } = await api.post<HallScheme>('/admin/schemes/import', formData);
  return data;
};

export const updateHallScheme = async (id: number, payload: HallSchemePayload) => {
  const { data } = await api.put<HallScheme>(`/admin/schemes/${id}`, payload);
  return data;
};

export const replaceHallSchemeSvg = async (id: number, file: File) => {
  const formData = new FormData();
  formData.append('file', file);
  const { data } = await api.post<HallScheme>(`/admin/schemes/${id}/svg`, formData);
  return data;
};

export const duplicateHallScheme = async (id: number) => {
  const { data } = await api.post<HallScheme>(`/admin/schemes/${id}/duplicate`);
  return data;
};

export const changeHallSchemeStatus = async (
  id: number,
  action: 'publish' | 'unpublish' | 'archive' | 'restore'
) => {
  const { data } = await api.post<HallScheme>(`/admin/schemes/${id}/${action}`);
  return data;
};

export const fetchHallSchemeSource = async (id: number) => {
  const { data } = await api.get<SchemeSourceResponse>(`/admin/schemes/${id}/source`);
  return data;
};

export const saveHallSchemeSource = async (id: number, source: SchemeSource) => {
  const { data } = await api.put<SchemeSourceResponse>(`/admin/schemes/${id}/source`, source);
  return data;
};

export const fetchVenues = async () => {
  const { data } = await api.get<Venue[]>('/admin/venues', { skipAuthRedirect: true } as never);
  return data;
};

export const fetchVenue = async (id: number) => {
  const { data } = await api.get<VenueDetail>(`/admin/venues/${id}`, { skipAuthRedirect: true } as never);
  return data;
};

export const createVenue = async (payload: VenuePayload) => {
  const { data } = await api.post<Venue>('/admin/venues', payload);
  return data;
};

export const updateVenue = async (id: number, payload: VenuePayload) => {
  const { data } = await api.put<Venue>(`/admin/venues/${id}`, payload);
  return data;
};

export const deleteVenue = async (id: number) => {
  await api.delete(`/admin/venues/${id}`);
};

export const fetchPublicPayment = async (id: string) => {
  const { data } = await api.get<PaymentInfo>(`/reservations/${id}/payment`);
  return data;
};

export const startPublicPayment = async (id: string) => {
  const { data } = await api.post<PaymentInfo>(`/reservations/${id}/payment`);
  return data;
};

export const uploadPaymentReceipt = async (id: string, file: File) => {
  const formData = new FormData();
  formData.append('file', file);
  const { data } = await api.post<PaymentInfo>(`/reservations/${id}/payment/receipt`, formData);
  return data;
};

export const fetchAdminPayment = async (id: string) => {
  const { data } = await api.get<PaymentInfo>(`/admin/reservations/${id}/payment`, { skipAuthRedirect: true } as never);
  return data;
};

export const markReservationPaid = async (id: string, method = 'MANUAL', reference?: string) => {
  const { data } = await api.post<PaymentInfo>(`/admin/reservations/${id}/payment`, { method, reference });
  return data;
};

export const fetchPaymentReviews = async () => {
  const { data } = await api.get<PaymentReview[]>('/admin/payment-reviews', { skipAuthRedirect: true } as never);
  return data;
};

export const fetchPaymentReviewCount = async () => {
  const { data } = await api.get<{ count: number }>('/admin/payment-reviews/count', { skipAuthRedirect: true } as never);
  return data.count || 0;
};

export const markBankMatched = async (id: string) => {
  const { data } = await api.post<PaymentInfo>(`/admin/reservations/${id}/payment/bank-match`);
  return data;
};

export const fetchAdminPaymentReceipt = async (id: string) => {
  const { data, headers } = await api.get<Blob>(`/admin/reservations/${id}/payment/receipt`, {
    responseType: 'blob',
    skipAuthRedirect: true
  } as never);
  const contentType = String(headers['content-type'] || data.type || 'application/octet-stream');
  return { blob: data, contentType };
};

export const fetchPayouts = async (from: string, to: string) => {
  const { data } = await api.get<Omit<PayoutReport, 'live'>>('/admin/payouts', {
    params: { from, to },
    skipAuthRedirect: true
  } as never);
  return data;
};

export const createPayout = async (payload: { organizerId: number; from: string; to: string; note?: string }) => {
  const { data } = await api.post<PayoutRecord>('/admin/payouts', payload);
  return data;
};

export const markPayoutPaid = async (id: number) => {
  const { data } = await api.post<PayoutRecord>(`/admin/payouts/${id}/pay`);
  return data;
};

export const updateOrganizerFee = async (organizerId: number, feePercent: number) => {
  await api.put('/admin/payouts/fee', { organizerId, feePercent });
};

export const fetchMailings = async (concertId?: number | null) => {
  const { data } = await api.get<MailingRecord[]>('/admin/mailings', {
    params: { concertId: concertId || undefined },
    skipAuthRedirect: true
  } as never);
  return data;
};

export const fetchMailingPreview = async (
  concertId: number,
  kind: MailingKind,
  audience: MailingAudience,
  sessionId?: number | null
) => {
  const { data } = await api.get<Omit<MailingPreview, 'live'>>('/admin/mailings/preview', {
    params: { concertId, kind, audience, sessionId: sessionId || undefined },
    skipAuthRedirect: true
  } as never);
  return data;
};

export const sendMailing = async (payload: {
  concertId: number;
  kind: MailingKind;
  audience: MailingAudience;
  subject: string;
  body: string;
  sessionId?: number | null;
}) => {
  const { data } = await api.post<MailingRecord>('/admin/mailings', payload);
  return data;
};

export const fetchActionLog = async (concertId?: number | null, action?: ActionKind | '') => {
  const { data } = await api.get<ActionLogEntry[]>('/admin/action-log', {
    params: {
      concertId: concertId || undefined,
      action: action || undefined
    },
    skipAuthRedirect: true
  } as never);
  return data;
};

export const apiClient = api;

