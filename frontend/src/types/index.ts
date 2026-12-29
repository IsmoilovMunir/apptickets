export type SeatStatus = 'AVAILABLE' | 'HELD' | 'SOLD' | 'BLOCKED';

export interface Seat {
  id: number;
  tableNumber: number;
  chairNumber: number;
  categoryName: string;
  categoryColorHex?: string | null;
  priceCents: number;
  priceOverrideCents?: number | null;
  status: SeatStatus;
  blockedReason?: string | null;
  holdExpiresAt?: string | null;
  categoryId?: number | null;
  zoneName?: string | null;
  displayRowNumber?: number | null;
}

export type TicketStatus = 'RESERVED' | 'SOLD' | 'USED' | 'CANCELLED';

export interface Ticket {
  id: string;
  reservationId: string;
  status: TicketStatus;
  seat: Seat | null;  // null если место удалено (например, после возврата)
  buyerName: string;
  buyerPhone: string;
  qrCodeUrl?: string | null;
  issuedAt: string;
  checkedInAt?: string | null;
  concertId?: number | null;
  concertTitle?: string | null;
  buyerEmail?: string | null;
  paymentStatus?: 'AWAITING' | 'PAID' | 'REFUNDED' | 'CANCELLED' | null;
  paymentMethod?: 'ONLINE' | 'MANUAL' | 'CASH' | null;
  paymentAmountCents?: number | null;
  paidAt?: string | null;
  receiptSubmitted?: boolean;
  bankMatched?: boolean;
  confirmAllowed?: boolean;
}

export interface Concert {
  id: number;
  title: string;
  slug: string;
  description: string;
  concertDate: string;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  venue: string;
  city?: string | null;
  venueLat?: number | null;
  venueLon?: number | null;
  currency?: string | null;
  ageRestriction?: string | null;
  eventType?: string | null;
  posterUrl?: string | null;
  salesSchemeUrl?: string | null;
  minTicketPriceCents?: number | null;
  simpleMode?: boolean;
  telegramManagerChatIds?: string | null;
  published?: boolean;
  schemeId?: number | null;
  schemeVersion?: number | null;
  venueId?: number | null;
}

export interface ConcertSession {
  id: number;
  concertId: number;
  startsAt: string;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  published: boolean;
  salesOpen: boolean;
  seatCount: number;
  availableCount: number;
  soldCount: number;
  live?: boolean;
}

export interface Venue {
  id: number;
  name: string;
  city?: string | null;
  address?: string | null;
  lat?: number | null;
  lon?: number | null;
  description?: string | null;
  eventsCount: number;
  schemesCount: number;
  createdAt?: string;
  updatedAt?: string;
}

export interface VenueDetail extends Venue {
  events: Array<{
    id: number;
    title: string;
    concertDate?: string | null;
    published: boolean;
  }>;
  schemes: Array<{
    id: number;
    name: string;
    status: string;
    seatsCount: number;
  }>;
}

export interface VenuePayload {
  name: string;
  city?: string | null;
  address?: string | null;
  lat?: number | null;
  lon?: number | null;
  description?: string | null;
}

export interface SeatCategoryWithAvailability {
  id: number;
  name: string;
  priceCents: number;
  description?: string | null;
  colorHex?: string | null;
  availableCount: number;
}

export interface CreateConcertRequest {
  title: string;
  slug: string;
  description?: string | null;
  concertDate: string;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  venue?: string | null;
  city?: string | null;
  venueLat?: number | null;
  venueLon?: number | null;
  currency?: string | null;
  ageRestriction?: string | null;
  eventType?: string | null;
  posterUrl?: string | null;
  salesSchemeUrl?: string | null;
  simpleMode?: boolean;
  telegramManagerChatIds?: string | null;
  published?: boolean;
  venueId?: number | null;
  organizerId?: number | null;
}

export interface UpdateConcertRequest {
  title?: string | null;
  slug?: string | null;
  description?: string | null;
  concertDate?: string | null;
  eventStartTime?: string | null;
  guestStartTime?: string | null;
  venue?: string | null;
  city?: string | null;
  venueLat?: number | null;
  venueLon?: number | null;
  currency?: string | null;
  ageRestriction?: string | null;
  eventType?: string | null;
  posterUrl?: string | null;
  salesSchemeUrl?: string | null;
  simpleMode?: boolean;
  telegramManagerChatIds?: string | null;
  published?: boolean;
  venueId?: number | null;
}

export interface ReservationResponse {
  reservationId: string;
  status: 'HELD' | 'PARTIALLY_CONFIRMED' | 'PARTIALLY_CANCELLED' | 'CONFIRMED' | 'CANCELLED' | 'EXPIRED';
  expiresAt: string;
  seats: Seat[];
  paymentStatus?: string | null;
  paymentAmountCents?: number | null;
  paymentUrl?: string | null;
}

export type PaymentStatus = 'AWAITING' | 'PAID' | 'REFUNDED' | 'CANCELLED';
export type PaymentMethod = 'ONLINE' | 'MANUAL' | 'CASH';

export interface PaymentInfo {
  reservationId: string;
  orderNumber?: string | null;
  concertTitle: string;
  concertDate?: string | null;
  amountCents: number;
  paymentStatus: PaymentStatus;
  paymentMethod?: PaymentMethod | null;
  paidAt?: string | null;
  expiresAt?: string | null;
  onlineAvailable: boolean;
  message: string;
  cardPaymentAvailable?: boolean;
  payoutCardHolder?: string | null;
  payoutCardBank?: string | null;
  payoutCardNumber?: string | null;
  receiptUploadAvailable?: boolean;
  receiptSubmitted?: boolean;
  receiptUploadedAt?: string | null;
  bankMatched?: boolean;
  bankMatchedAt?: string | null;
  confirmAllowed?: boolean;
  receiptCheckStatus?: string | null;
  receiptAmountCents?: number | null;
  receiptPaidAt?: string | null;
  receiptAmountMatches?: boolean | null;
  receiptCheckNote?: string | null;
  tipsLink?: string | null;
  concertSlug?: string | null;
}

export interface PaymentReview {
  reservationId: string;
  orderNumber: string;
  concertId?: number | null;
  concertTitle: string;
  buyerName?: string | null;
  amountCents: number;
  createdAt?: string | null;
  expiresAt?: string | null;
  receiptSubmitted: boolean;
  receiptUploadedAt?: string | null;
  bankMatched: boolean;
  bankMatchedAt?: string | null;
  receiptCheckStatus?: string | null;
  receiptAmountCents?: number | null;
  receiptPaidAt?: string | null;
  receiptAmountMatches?: boolean | null;
  receiptCheckNote?: string | null;
}

export interface PayoutCard {
  holder?: string | null;
  bank?: string | null;
  number?: string | null;
  maskedNumber?: string | null;
  configured: boolean;
  cardEnabled?: boolean;
  tipsLinkEnabled?: boolean;
  tipsLink?: string | null;
}

export interface PayoutOrganizerRow {
  organizerId: number;
  organizerName: string;
  feePercent: number;
  sold: number;
  grossCents: number;
  refunds: number;
  refundCents: number;
  feeCents: number;
  dueCents: number;
  paidCents: number;
  balanceCents: number;
}

export interface PayoutRecord {
  id: number;
  organizerId: number;
  organizerName: string;
  periodFrom: string;
  periodTo: string;
  grossCents: number;
  refundCents: number;
  feeCents: number;
  amountCents: number;
  status: 'DRAFT' | 'PAID';
  note?: string | null;
  paidAt?: string | null;
  createdAt?: string | null;
}

export type MailingKind = 'DATE_CHANGE' | 'CANCELLATION' | 'REMINDER' | 'CUSTOM';
export type MailingAudience = 'TICKET_HOLDERS' | 'WITH_HOLDS';

export interface MailingRecipient {
  reservationId?: string | null;
  buyerName?: string | null;
  email: string;
  sessionStartsAt?: string | null;
}

export interface MailingPreview {
  concertId: number;
  concertTitle: string;
  kind: MailingKind;
  audience: MailingAudience;
  subject: string;
  body: string;
  recipientCount: number;
  recipients: MailingRecipient[];
  live: boolean;
}

export interface MailingRecord {
  id: number;
  concertId: number | null;
  concertTitle: string | null;
  kind: MailingKind;
  audience: MailingAudience;
  subject: string;
  recipientCount: number;
  sentCount: number;
  failedCount: number;
  status: 'SENT' | 'PARTIAL' | 'FAILED';
  createdBy?: string | null;
  createdAt?: string | null;
  sentAt?: string | null;
}

export type ActionKind = 'PRICE_CHANGE' | 'ORDER_CONFIRM' | 'REFUND';

export interface ActionLogEntry {
  id: number;
  actor: string;
  action: ActionKind;
  concertId: number | null;
  concertTitle: string | null;
  targetType?: string | null;
  targetId?: string | null;
  details?: string | null;
  createdAt: string;
}

export interface PayoutReport {
  from: string;
  to: string;
  grossCents: number;
  refundCents: number;
  feeCents: number;
  dueCents: number;
  paidCents: number;
  organizers: PayoutOrganizerRow[];
  payouts: PayoutRecord[];
  live: boolean;
}

export interface SeatCategorySummary {
  id: number;
  name: string;
  priceCents: number;
  description?: string | null;
  colorHex?: string | null;
}

export interface SeatTableAssignment {
  tableNumber: number;
  seatCategoryId: number;
  seatCategoryName: string;
  basePriceCents: number;
  hasOverrides: boolean;
  overridePriceCents?: number | null;
  seatCategoryColorHex?: string | null;
}

export interface BulkCreateSeatsRequest {
  concertId: number;
  categoryId: number;
  tables: Array<{
    tableNumber: number;
    chairsCount: number;
  }>;
  danceFloor?: {
    capacity: number;
  };
  sessionId?: number | null;
}

export interface SeatStatusEvent {
  seatId: number;
  oldStatus: SeatStatus;
  newStatus: SeatStatus;
  expiresAt?: string | null;
}

export interface ReservationCreatedEvent {
  reservationId: string;
  seatIds: number[];
  expiresAt: string;
}

export type AdminRole = 'ADMIN' | 'MANAGER' | 'CHECKIN' | 'ORGANIZER';

export interface OrganizerEvent {
  id: number;
  title: string;
  slug: string;
  concertDate?: string | null;
  venue?: string | null;
  ticketsSold: number;
  revenueCents: number;
}

export interface OrganizerStaff {
  id: string;
  username: string;
  roles: AdminRole[];
  enabled: boolean;
  createdAt?: string | null;
}

export interface OrganizerSummary {
  id: number;
  name: string;
  username?: string | null;
  contactName?: string | null;
  phone?: string | null;
  email?: string | null;
  enabled: boolean;
  createdAt?: string | null;
  eventsCount: number;
  ticketsSold: number;
  revenueCents: number;
  events: OrganizerEvent[];
  staff?: OrganizerStaff[];
  payoutCardHolder?: string | null;
  payoutCardBank?: string | null;
  payoutCardNumber?: string | null;
  payoutCardMasked?: string | null;
  payoutCardEnabled?: boolean;
  tipsLinkEnabled?: boolean;
  tipsLink?: string | null;
}

export interface AdminUser {
  id: string;
  username: string;
  roles: AdminRole[];
  enabled: boolean;
  createdAt: string;
  organizerId?: number | null;
  organizerName?: string | null;
  telegramLinked?: boolean;
}

