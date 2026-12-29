const PRICE_COLOR_FALLBACKS: Record<number, string> = {
  1_000_000: '#d4af37',
  700_000: '#1f9d6c',
  500_000: '#6f42c1'
};

const PRICE_PALETTE = [
  '#C0392B',
  '#D35400',
  '#E67E22',
  '#B7950B',
  '#1F9D6C',
  '#148F77',
  '#2471A3',
  '#6C3483',
  '#1A5276',
  '#117A65',
  '#B9770E',
  '#922B21',
  '#1F618D',
  '#196F3D',
  '#7D3C98',
  '#CA6F1E'
];

export type PriceColorMap = Record<number, string>;

export type PriceColorSeat = {
  priceCents: number;
  categoryId?: number | null;
  categoryColorHex?: string | null;
};

export const STATUS_COLORS: Record<string, string> = {
  AVAILABLE: 'var(--seat-available)',
  HELD: 'var(--seat-held)',
  SOLD: 'var(--seat-sold)',
  BLOCKED: 'var(--seat-blocked)'
};

export const isHexColor = (value?: string | null): value is string =>
  !!value && /^#[0-9A-Fa-f]{6}$/.test(value);

export const normalizeHexColor = (value?: string | null) =>
  isHexColor(value) ? value.toUpperCase() : null;

const localKey = (concertId: number) => `apptickets.priceColors.${concertId}`;

export const readLocalPriceColors = (concertId: number): PriceColorMap => {
  try {
    const raw = localStorage.getItem(localKey(concertId));
    if (!raw) return {};
    const parsed = JSON.parse(raw) as Record<string, string>;
    const colors: PriceColorMap = {};
    Object.entries(parsed).forEach(([price, color]) => {
      const cents = Number(price);
      const hex = normalizeHexColor(color);
      if (Number.isFinite(cents) && hex) colors[cents] = hex;
    });
    return colors;
  } catch {
    return {};
  }
};

export const writeLocalPriceColors = (concertId: number, colors: PriceColorMap) => {
  try {
    localStorage.setItem(localKey(concertId), JSON.stringify(colors));
  } catch {
    // Цвета остаются в текущей сессии, даже если хранилище недоступно.
  }
};

export const resolveCategoryColor = (priceCents: number, categoryColorHex?: string | null) => {
  const hex = normalizeHexColor(categoryColorHex);
  if (hex) return hex;
  return PRICE_COLOR_FALLBACKS[priceCents] ?? 'var(--seat-available)';
};

export const autoPriceColor = (priceCents: number, prices: number[]) => {
  const unique = [...new Set(prices.filter((price) => price > 0))].sort((a, b) => b - a);
  const index = unique.indexOf(priceCents);
  if (index < 0) return PRICE_COLOR_FALLBACKS[priceCents] ?? PRICE_PALETTE[0];
  return PRICE_PALETTE[index % PRICE_PALETTE.length];
};

export const buildPriceColorMap = (seats: PriceColorSeat[], overrides: PriceColorMap = {}): PriceColorMap => {
  const prices = seats.map((seat) => seat.priceCents).filter((price) => price > 0);
  const uniquePrices = [...new Set(prices)];
  const categoryPrices = new Map<number, Set<number>>();
  seats.forEach((seat) => {
    if (seat.categoryId == null || seat.priceCents <= 0) return;
    const group = categoryPrices.get(seat.categoryId) || new Set<number>();
    group.add(seat.priceCents);
    categoryPrices.set(seat.categoryId, group);
  });

  const map: PriceColorMap = {};
  uniquePrices.forEach((price) => {
    const override = normalizeHexColor(overrides[price]);
    if (override) {
      map[price] = override;
      return;
    }
    const seatsWithPrice = seats.filter((seat) => seat.priceCents === price);
    const categoryIds = [...new Set(seatsWithPrice.map((seat) => seat.categoryId).filter((id): id is number => id != null))];
    const singlePriceCategory = categoryIds.length > 0
      && categoryIds.every((id) => (categoryPrices.get(id)?.size || 0) <= 1);
    const categoryHex = normalizeHexColor(seatsWithPrice.find((seat) => isHexColor(seat.categoryColorHex))?.categoryColorHex);
    map[price] = singlePriceCategory && categoryHex
      ? categoryHex
      : autoPriceColor(price, uniquePrices);
  });
  return map;
};

export const resolveAvailableSeatColor = (
  priceCents: number,
  categoryColorHex: string | null | undefined,
  priceColors: PriceColorMap
) => priceColors[priceCents] || resolveCategoryColor(priceCents, categoryColorHex);

export const resolveStatusColor = (status: string) => STATUS_COLORS[status] ?? 'var(--seat-blocked)';

export const getPriceLegendFallback = () =>
  Object.entries(PRICE_COLOR_FALLBACKS).map(([price, color]) => ({
    label: new Intl.NumberFormat('ru-RU', {
      style: 'currency',
      currency: 'RUB',
      maximumFractionDigits: 0
    }).format(Number(price) / 100),
    color
  }));
