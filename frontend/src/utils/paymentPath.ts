export const paymentPath = (reservationId: string, embed = false) =>
  embed ? `/pay/${reservationId}?embed=1` : `/pay/${reservationId}`;

export const isEmbedCheckout = () => {
  if (typeof window === 'undefined') return false;
  return window.location.pathname.startsWith('/widget/') || new URLSearchParams(window.location.search).get('embed') === '1';
};
