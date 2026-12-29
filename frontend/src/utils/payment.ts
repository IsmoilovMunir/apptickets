import type { PaymentMethod, PaymentStatus, Ticket } from '../types';

export const paymentStatusLabel = (status?: PaymentStatus | string | null) => ({
  AWAITING: 'Ожидает оплаты',
  PAID: 'Оплачен',
  REFUNDED: 'Возврат',
  CANCELLED: 'Без оплаты'
}[status || ''] || 'Ожидает оплаты');

export const paymentMethodLabel = (method?: PaymentMethod | string | null) => ({
  ONLINE: 'Онлайн',
  MANUAL: 'Вручную',
  CASH: 'Наличные'
}[method || ''] || '');

export const inferPaymentStatus = (tickets: Ticket[]): PaymentStatus => {
  const stored = tickets.find((ticket) => ticket.paymentStatus)?.paymentStatus;
  if (stored) return stored;
  const sold = tickets.some((ticket) => ticket.status === 'SOLD' || ticket.status === 'USED');
  const reserved = tickets.some((ticket) => ticket.status === 'RESERVED');
  if (sold) return 'PAID';
  if (reserved) return 'AWAITING';
  if (tickets.some((ticket) => ticket.paidAt)) return 'REFUNDED';
  return 'CANCELLED';
};

export const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

export const receiptCheckTitle = (status?: string | null) => ({
  RECOGNIZED: 'Похоже на чек',
  PARTIAL: 'Чек прочитан частично',
  NOT_RECEIPT: 'Файл не похож на чек',
  UNREADABLE: 'Чек не удалось прочитать',
  UNAVAILABLE: 'Автопроверка недоступна'
}[status || ''] || '');

export const receiptCheckTone = (status?: string | null, amountMatches?: boolean | null) => {
  if (status === 'RECOGNIZED' && amountMatches === true) return 'ok';
  if (status === 'RECOGNIZED' && amountMatches === false) return 'warn';
  if (status === 'NOT_RECEIPT' || status === 'UNREADABLE' || status === 'UNAVAILABLE' || status === 'PARTIAL') return 'warn';
  return 'muted';
};
