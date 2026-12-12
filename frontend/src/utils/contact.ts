const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export function formatRussianPhone(raw: string): string {
  let digits = raw.replace(/\D/g, '');
  if (digits.startsWith('8')) {
    digits = `7${digits.slice(1)}`;
  }
  if (digits.startsWith('7')) {
    digits = digits.slice(1);
  }
  digits = digits.slice(0, 10);
  if (digits.length === 0) {
    return raw.trim() === '' ? '' : '+7';
  }
  let out = `+7 (${digits.slice(0, Math.min(3, digits.length))}`;
  if (digits.length >= 3) {
    out += ')';
  }
  if (digits.length > 3) {
    out += ` ${digits.slice(3, Math.min(6, digits.length))}`;
  }
  if (digits.length > 6) {
    out += `-${digits.slice(6, Math.min(8, digits.length))}`;
  }
  if (digits.length > 8) {
    out += `-${digits.slice(8, 10)}`;
  }
  return out;
}

export function isCompleteRussianPhone(value: string): boolean {
  let digits = value.replace(/\D/g, '');
  if (digits.startsWith('8') && digits.length === 11) {
    digits = `7${digits.slice(1)}`;
  }
  if (digits.length === 10) {
    digits = `7${digits}`;
  }
  return /^7\d{10}$/.test(digits);
}

export function normalizeRussianPhone(value: string): string {
  if (!isCompleteRussianPhone(value)) {
    return '';
  }
  let digits = value.replace(/\D/g, '');
  if (digits.startsWith('8')) {
    digits = `7${digits.slice(1)}`;
  }
  if (digits.length === 10) {
    digits = `7${digits}`;
  }
  return `+${digits}`;
}

export function isEmail(value: string): boolean {
  return EMAIL_PATTERN.test(value.trim());
}
