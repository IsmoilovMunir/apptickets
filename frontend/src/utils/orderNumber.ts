const ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';

const compact = (value: string) => value.toLowerCase().replace(/[^a-z0-9]/g, '');

export const publicOrderNumber = (id: string | null | undefined): string => {
  if (!id) return '—';
  const hex = id.replace(/-/g, '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(hex)) {
    return id.slice(0, 8).toUpperCase();
  }
  let value = 0n;
  for (const char of hex.slice(0, 10)) {
    value = (value << 4n) + BigInt(Number.parseInt(char, 16));
  }
  let raw = '';
  for (let i = 0; i < 8; i += 1) {
    raw = ALPHABET[Number(value % 32n)] + raw;
    value /= 32n;
  }
  return `AT-${raw.slice(0, 4)}-${raw.slice(4)}`;
};

export const orderNumberMatches = (id: string | null | undefined, query: string): boolean => {
  if (!id || !query.trim()) return false;
  const needle = compact(query);
  if (!needle) return false;
  if (compact(id).includes(needle)) return true;
  return compact(publicOrderNumber(id)).includes(needle);
};
