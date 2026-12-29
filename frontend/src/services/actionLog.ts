import { fetchActionLog } from './api';
import type { ActionKind, ActionLogEntry } from '../types';

export const actionKindLabel = (action: ActionKind | string) => ({
  PRICE_CHANGE: 'Изменение цены',
  ORDER_CONFIRM: 'Подтверждение заказа',
  REFUND: 'Возврат'
}[action] || action);

export async function loadActionLog(
  concertId?: number | null,
  action?: ActionKind | ''
): Promise<{ items: ActionLogEntry[]; live: boolean }> {
  try {
    const items = await fetchActionLog(concertId, action);
    if (Array.isArray(items)) {
      return { items, live: true };
    }
  } catch {
    // Журнал появится после перезапуска backend.
  }
  return { items: [], live: false };
}
