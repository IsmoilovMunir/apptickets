import { fetchPublicPayment } from '../services/api';
import type { PaymentInfo } from '../types';

export const paymentPath = (reservationId: string, embed = false) =>
  embed ? `/pay/${reservationId}?embed=1` : `/pay/${reservationId}`;

export const isEmbedCheckout = () => {
  if (typeof window === 'undefined') return false;
  return window.location.pathname.startsWith('/widget/') || new URLSearchParams(window.location.search).get('embed') === '1';
};

export const buyerOpensPaymentPage = (payment: Pick<PaymentInfo, 'onlineAvailable' | 'cardPaymentAvailable' | 'tipsLink'> | null | undefined) =>
  !!payment && (!!payment.onlineAvailable || !!payment.cardPaymentAvailable || !!payment.tipsLink);

export const shouldOpenPaymentPage = async (reservationId: string) => {
  try {
    return buyerOpensPaymentPage(await fetchPublicPayment(reservationId));
  } catch {
    return false;
  }
};
