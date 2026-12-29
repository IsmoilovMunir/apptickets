import type { RouteLocationRaw } from 'vue-router';

export interface AdminNavItem {
  key: string;
  title: string;
  icon: string;
  to: RouteLocationRaw;
  path: string;
  section?: string;
  badge?: 'scheme-requests' | 'payment-reviews';
}

export interface AdminNavGroup {
  title: string;
  items: AdminNavItem[];
}

export interface AdminAccess {
  isAdmin: boolean;
  isManager: boolean;
  isOrganizer: boolean;
  isCheckin: boolean;
  hasPaymentSettings?: boolean;
}

export const sectionPaths: Record<string, string> = {
  tickets: '/admin/tickets',
  refunds: '/admin/refunds',
  reservations: '/admin/orders',
  'seat-config': '/admin/seat-config',
  users: '/admin/users',
  'promo-codes': '/admin/promo-codes',
  'used-tickets': '/admin/used-tickets'
};

export const sectionTitles: Record<string, string> = {
  tickets: 'Билеты',
  refunds: 'Возвраты',
  reservations: 'Заказы',
  'seat-config': 'Конфигурация зала',
  users: 'Пользователи и роли',
  'promo-codes': 'Промокоды',
  'used-tickets': 'Использованные билеты'
};

const item = (
  key: string,
  title: string,
  icon: string,
  path: string,
  extra: Partial<AdminNavItem> = {}
): AdminNavItem => ({ key, title, icon, path, to: path, ...extra });

export function buildAdminNavigation(access: AdminAccess): AdminNavGroup[] {
  const staff = access.isAdmin || access.isManager;
  const management = staff || access.isOrganizer;

  if (!management) {
    return access.isCheckin
      ? [{ title: 'Вход', items: [item('checkin', 'Проверка билетов', 'bi bi-qr-code-scan', '/checkin')] }]
      : [];
  }

  const work: AdminNavItem[] = [
    item('overview', 'Обзор', 'bi bi-grid-1x2', '/admin'),
    item('events', access.isOrganizer && !staff ? 'Мои мероприятия' : 'Мероприятия', 'bi bi-calendar-event', '/admin/concerts'),
    item('orders', 'Заказы', 'bi bi-receipt', '/admin/orders', { section: 'reservations' }),
    item('payment-reviews', 'Проверка оплат', 'bi bi-bank', '/admin/payment-reviews', { badge: 'payment-reviews' }),
    item('tickets', 'Билеты', 'bi bi-ticket-perforated', '/admin/tickets', { section: 'tickets' }),
    item('refunds', 'Возвраты', 'bi bi-arrow-counterclockwise', '/admin/refunds', { section: 'refunds' })
  ];
  if (access.isAdmin) {
    work.push(item('used-tickets', 'Использованные билеты', 'bi bi-check2-circle', '/admin/used-tickets', { section: 'used-tickets' }));
  }

  const hall: AdminNavItem[] = [
    item('schemes', 'Библиотека схем', 'bi bi-collection', '/admin/schemes'),
    item('venues', 'Площадки', 'bi bi-geo-alt', '/admin/venues')
  ];
  if (staff) {
    hall.push(item('scheme-requests', 'Заявки на схемы', 'bi bi-inbox', '/admin/scheme-requests', { badge: 'scheme-requests' }));
  } else {
    hall.push(item('my-scheme-requests', 'Мои заявки на схемы', 'bi bi-inbox', '/admin/my-scheme-requests'));
  }

  const sales: AdminNavItem[] = [
    item('reports', 'Отчёты', 'bi bi-bar-chart', '/admin/reports'),
    item('payouts', 'Выплаты', 'bi bi-cash-stack', '/admin/payouts'),
    item('mailings', 'Рассылки', 'bi bi-envelope', '/admin/mailings'),
    item('action-log', 'Журнал', 'bi bi-journal-text', '/admin/action-log')
  ];
  if (staff) {
    sales.push(item('promo-codes', 'Промокоды', 'bi bi-tag', '/admin/promo-codes', { section: 'promo-codes' }));
  }

  const groups: AdminNavGroup[] = [
    { title: 'Работа', items: work },
    { title: 'Зал', items: hall },
    { title: 'Продажи', items: sales },
    { title: 'Вход', items: [item('checkin', 'Проверка билетов', 'bi bi-qr-code-scan', '/checkin')] }
  ];

  const platform: AdminNavItem[] = [];
  if (access.isAdmin) {
    platform.push(item('organizers', 'Организаторы', 'bi bi-buildings', '/admin/organizers'));
    platform.push(item('users', 'Пользователи и роли', 'bi bi-people', '/admin/users', { section: 'users' }));
  } else if (access.isManager || access.isOrganizer) {
    platform.push(item('users', 'Мой профиль', 'bi bi-person', '/admin/users', { section: 'users' }));
  }
  if (access.isOrganizer && !staff && access.hasPaymentSettings) {
    platform.push(item('payout-card', 'Способы оплаты', 'bi bi-credit-card', '/admin/payout-card'));
  }
  if (platform.length) {
    groups.push({ title: access.isAdmin ? 'Платформа' : 'Аккаунт', items: platform });
  }

  return groups;
}

export function accessFromRoles(roles: string[]): AdminAccess {
  return {
    isAdmin: roles.includes('ROLE_ADMIN'),
    isManager: roles.includes('ROLE_MANAGER'),
    isOrganizer: roles.includes('ROLE_ORGANIZER'),
    isCheckin: roles.includes('ROLE_CHECKIN')
  };
}

export function roleLabel(roles: string[]): string {
  if (roles.includes('ROLE_ADMIN')) return 'Администратор';
  if (roles.includes('ROLE_MANAGER')) return 'Менеджер';
  if (roles.includes('ROLE_ORGANIZER')) return 'Организатор';
  if (roles.includes('ROLE_CHECKIN')) return 'Проверка билетов';
  return 'Пользователь';
}
