export const cardDigits = (value?: string | null) => (value || '').replace(/\D/g, '');

export const formatCardNumber = (value?: string | null) => {
  const digits = cardDigits(value);
  return digits.replace(/(\d{4})(?=\d)/g, '$1 ').trim();
};
