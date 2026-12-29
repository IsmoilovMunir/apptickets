<template>
  <div class="admin-layout" :class="{ 'admin-layout--guest': guestShell, 'admin-layout--menu-open': menuOpen }">
    <template v-if="isAuthenticated">
      <aside class="admin-sidebar" aria-label="Меню админки">
        <div class="admin-sidebar__brand">
          <RouterLink to="/admin" class="admin-sidebar__logo" @click="menuOpen = false">
            <img :src="logoImg" alt="App Ticket" />
          </RouterLink>
          <button type="button" class="admin-sidebar__close" aria-label="Закрыть меню" @click="menuOpen = false">
            <i class="bi bi-x-lg"></i>
          </button>
        </div>

        <nav class="admin-sidebar__nav">
          <div v-for="group in navigation" :key="group.title" class="admin-nav-group">
            <div class="admin-nav-group__title">{{ group.title }}</div>
            <RouterLink
              v-for="entry in group.items"
              :key="entry.key"
              :to="entry.to"
              class="admin-nav-link"
              :class="{ 'is-active': isActive(entry.path) }"
              @click="menuOpen = false"
            >
              <i :class="entry.icon"></i>
              <span class="admin-nav-link__label">{{ entry.title }}</span>
              <span v-if="entry.badge === 'scheme-requests' && newRequests > 0" class="admin-nav-link__badge">
                {{ newRequests }}
              </span>
              <span v-if="entry.badge === 'payment-reviews' && pendingReviews > 0" class="admin-nav-link__badge">
                {{ pendingReviews }}
              </span>
            </RouterLink>
          </div>
        </nav>

        <div class="admin-sidebar__footer">
          <div class="admin-user">
            <span class="admin-user__avatar">{{ userInitial }}</span>
            <span class="admin-user__text">
              <span class="admin-user__name">{{ displayName }}</span>
              <span class="admin-user__role">{{ currentRole }}</span>
            </span>
          </div>
          <div class="admin-sidebar__actions">
            <RouterLink to="/" class="admin-sidebar__action">
              <i class="bi bi-box-arrow-up-right"></i>
              На сайт
            </RouterLink>
            <button type="button" class="admin-sidebar__action" @click="handleSignOut">
              <i class="bi bi-box-arrow-right"></i>
              Выйти
            </button>
          </div>
        </div>
      </aside>

      <div v-if="menuOpen" class="admin-sidebar-backdrop" @click="menuOpen = false"></div>
    </template>

    <div class="admin-workspace">
      <header v-if="isAuthenticated" class="admin-topbar">
        <button type="button" class="admin-topbar__menu" aria-label="Открыть меню" @click="menuOpen = true">
          <i class="bi bi-list"></i>
        </button>

        <nav class="admin-breadcrumbs" aria-label="Путь">
          <RouterLink to="/admin" class="admin-breadcrumbs__home">
            <i class="bi bi-house-door"></i>
            <span>Админка</span>
          </RouterLink>
          <template v-for="crumb in breadcrumbs" :key="crumb.label">
            <i class="bi bi-chevron-right admin-breadcrumbs__sep"></i>
            <RouterLink v-if="crumb.to" :to="crumb.to" class="admin-breadcrumbs__link">{{ crumb.label }}</RouterLink>
            <span v-else class="admin-breadcrumbs__current">{{ crumb.label }}</span>
          </template>
        </nav>

        <div v-if="canSearch" ref="searchRoot" class="admin-search">
          <i class="bi bi-search admin-search__icon"></i>
          <input
            ref="searchInput"
            v-model="searchQuery"
            type="search"
            class="admin-search__input"
            placeholder="Мероприятие, покупатель, телефон, номер билета"
            aria-label="Поиск по админке"
            autocomplete="off"
            @focus="openSearch"
            @keydown.down.prevent="moveHighlight(1)"
            @keydown.up.prevent="moveHighlight(-1)"
            @keydown.enter.prevent="openHighlighted"
            @keydown.esc="closeSearch"
          />
          <kbd class="admin-search__hint">⌘K</kbd>
          <button v-if="searchQuery" type="button" class="admin-search__clear" aria-label="Очистить поиск" @click="clearSearch">
            <i class="bi bi-x"></i>
          </button>

          <div v-if="searchOpen && searchQuery.trim()" class="admin-search__results">
            <div v-if="searchLoading && !searchResults.length" class="admin-search__empty">Поиск…</div>
            <template v-else-if="searchResults.length">
              <template v-for="group in groupedResults" :key="group.title">
                <div class="admin-search__group">{{ group.title }}</div>
                <button
                  v-for="result in group.items"
                  :key="result.id"
                  type="button"
                  class="admin-search__result"
                  :class="{ 'is-highlighted': flatResults[highlightIndex]?.id === result.id }"
                  @mouseenter="highlightIndex = flatResults.findIndex((entry) => entry.id === result.id)"
                  @click="goToResult(result)"
                >
                  <span class="admin-search__result-icon"><i :class="result.icon"></i></span>
                  <span class="admin-search__result-text">
                    <span class="admin-search__result-title">{{ result.title }}</span>
                    <span v-if="result.subtitle" class="admin-search__result-subtitle">{{ result.subtitle }}</span>
                  </span>
                  <i class="bi bi-arrow-return-left admin-search__result-enter"></i>
                </button>
              </template>
            </template>
            <div v-else class="admin-search__empty">
              Ничего не найдено по запросу «{{ searchQuery.trim() }}»
            </div>
          </div>
        </div>

        <div class="admin-topbar__user">
          <span class="admin-user__avatar admin-user__avatar--light">{{ userInitial }}</span>
          <span class="admin-topbar__user-text">
            <span class="admin-topbar__user-name">{{ displayName }}</span>
            <span class="admin-topbar__user-role">{{ currentRole }}</span>
          </span>
        </div>
      </header>

      <header v-else class="admin-guest-header">
        <RouterLink to="/" class="admin-guest-header__logo">
          <img :src="logoImg" alt="App Ticket" />
        </RouterLink>
        <RouterLink to="/" class="admin-guest-header__site">
          <i class="bi bi-arrow-left"></i>
          На сайт
        </RouterLink>
      </header>

      <div v-if="organizerPreview" class="admin-preview">
        <div>
          <strong>Просмотр кабинета организатора «{{ organizerPreview.name }}»</strong>
          <span>Показаны мероприятия, заказы и билеты этого организатора. Вы остаётесь администратором и можете помочь с настройкой.</span>
        </div>
        <button type="button" @click="leavePreview">Выйти из просмотра</button>
      </div>

      <main class="admin-main">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { RouterLink, RouterView, useRoute, useRouter, type RouteLocationRaw } from 'vue-router';
import { useAdminStore } from '../stores/adminStore';
import { fetchAllConcerts, fetchNewSchemeRequestCount, fetchPaymentReviewCount, fetchPayoutAccess, fetchTickets } from '../services/api';
import { loadVenueCatalog } from '../services/venues';
import type { Venue } from '../types';
import type { Concert, Ticket } from '../types';
import {
  accessFromRoles,
  buildAdminNavigation,
  roleLabel,
  sectionTitles
} from '../utils/adminNavigation';
import { organizerPreview, previewHasEvent, stopOrganizerPreview } from '../utils/organizerPreview';
import { orderNumberMatches, publicOrderNumber } from '../utils/orderNumber';
import logoImg from '@/assets/logo.svg';

interface SearchResult {
  id: string;
  group: string;
  title: string;
  subtitle?: string;
  icon: string;
  to: RouteLocationRaw;
}

const adminStore = useAdminStore();
const router = useRouter();
const route = useRoute();

const isAuthenticated = computed(() => !!adminStore.token);
const guestShell = computed(() => !isAuthenticated.value);
const access = computed(() => accessFromRoles(adminStore.roles));
const hasPaymentSettings = ref(false);
const navigation = computed(() => buildAdminNavigation({ ...access.value, hasPaymentSettings: hasPaymentSettings.value }));
const isStaff = computed(() => access.value.isAdmin || access.value.isManager);
const canSearch = computed(() => access.value.isAdmin || access.value.isManager || access.value.isOrganizer);
const currentRole = computed(() => roleLabel(adminStore.roles));

const tokenUsername = computed(() => {
  if (!adminStore.token) return '';
  try {
    const payload = adminStore.token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { sub?: unknown };
    return typeof data.sub === 'string' ? data.sub : '';
  } catch {
    return '';
  }
});

const displayName = computed(() => adminStore.organizerName || tokenUsername.value || currentRole.value);
const userInitial = computed(() => displayName.value.trim().charAt(0).toUpperCase() || 'A');

const menuOpen = ref(false);
const eventCrumbTitle = ref('');

const onEventTitle = (event: Event) => {
  const detail = (event as CustomEvent<{ title?: string }>).detail;
  eventCrumbTitle.value = detail?.title || '';
};

const isActive = (path: string) => {
  if (path === '/admin') return route.path === '/admin' && !route.query.section;
  if (path === '/admin/schemes') return route.path === '/admin/schemes' || route.path.startsWith('/admin/schemes/');
  if (path === '/admin/concerts') return route.path === '/admin/concerts' || route.path.startsWith('/admin/concerts/');
  if (path === '/admin/organizers') return route.path === '/admin/organizers' || route.path.startsWith('/admin/organizers/');
  if (path === '/admin/venues') return route.path === '/admin/venues' || route.path.startsWith('/admin/venues/');
  return route.path === path;
};

const breadcrumbs = computed(() => {
  const crumbs: Array<{ label: string; to?: RouteLocationRaw }> = [];
  const path = route.path;
  const sectionFromQuery = typeof route.query.section === 'string' ? route.query.section : '';
  const sectionFromMeta = typeof route.meta.section === 'string' ? route.meta.section : '';

  if (path === '/admin') {
    if (sectionFromQuery && sectionTitles[sectionFromQuery]) {
      crumbs.push({ label: 'Обзор', to: '/admin' });
      crumbs.push({ label: sectionTitles[sectionFromQuery] });
    } else {
      crumbs.push({ label: 'Обзор' });
    }
    return crumbs;
  }
  if (path === '/admin/promo-codes') {
    crumbs.push({ label: 'Продажи' }, { label: 'Промокоды' });
    return crumbs;
  }
  if (path === '/admin/used-tickets') {
    crumbs.push({ label: 'Работа' }, { label: 'Использованные билеты' });
    return crumbs;
  }
  if (path === '/admin/users') {
    crumbs.push({ label: access.value.isAdmin ? 'Пользователи и роли' : 'Мой профиль' });
    return crumbs;
  }
  if (sectionFromMeta && sectionTitles[sectionFromMeta]) {
    crumbs.push({ label: sectionTitles[sectionFromMeta] });
    return crumbs;
  }
  if (path === '/admin/concerts') crumbs.push({ label: access.value.isOrganizer && !isStaff.value ? 'Мои мероприятия' : 'Мероприятия' });
  else if (path === '/admin/concerts/new') {
    crumbs.push({ label: access.value.isOrganizer && !isStaff.value ? 'Мои мероприятия' : 'Мероприятия', to: '/admin/concerts' }, { label: 'Новое мероприятие' });
  } else if (/^\/admin\/concerts\/\d+$/.test(path)) {
    const tab = typeof route.query.tab === 'string' ? route.query.tab : 'overview';
    const tabLabel: Record<string, string> = {
      overview: 'Обзор',
      description: 'Описание',
      seats: 'Схема и цены',
      sessions: 'Сеансы',
      widget: 'Виджет',
      orders: 'Заказы',
      tickets: 'Билеты',
      settings: 'Настройки'
    };
    crumbs.push(
      { label: access.value.isOrganizer && !isStaff.value ? 'Мои мероприятия' : 'Мероприятия', to: '/admin/concerts' },
      { label: eventCrumbTitle.value || 'Мероприятие', to: tab === 'overview' ? undefined : path },
      { label: tabLabel[tab] || 'Обзор' }
    );
  }
  else if (path === '/admin/organizers') crumbs.push({ label: 'Организаторы' });
  else if (/^\/admin\/organizers\/\d+$/.test(path)) {
    crumbs.push({ label: 'Организаторы', to: '/admin/organizers' }, { label: 'Карточка организатора' });
  }
  else if (path === '/admin/venues') crumbs.push({ label: 'Зал' }, { label: 'Площадки' });
  else if (/^\/admin\/venues\/-?\d+$/.test(path)) {
    crumbs.push({ label: 'Зал' }, { label: 'Площадки', to: '/admin/venues' }, { label: 'Карточка площадки' });
  }
  else if (path === '/admin/schemes') crumbs.push({ label: 'Зал' }, { label: 'Библиотека схем' });
  else if (path.startsWith('/admin/schemes/') && path.endsWith('/edit')) {
    crumbs.push({ label: 'Зал' }, { label: 'Библиотека схем', to: '/admin/schemes' }, { label: 'Редактор схемы' });
  } else if (path === '/admin/scheme-requests') crumbs.push({ label: 'Зал' }, { label: 'Заявки на схемы' });
  else if (path === '/admin/my-scheme-requests') crumbs.push({ label: 'Зал' }, { label: 'Мои заявки на схемы' });
  else if (path === '/admin/reports') crumbs.push({ label: 'Продажи' }, { label: 'Отчёты' });
  else if (path === '/admin/payouts') crumbs.push({ label: 'Продажи' }, { label: 'Выплаты' });
  else if (path === '/admin/payout-card') crumbs.push({ label: 'Аккаунт' }, { label: 'Способы оплаты' });
  else if (path === '/admin/payment-reviews') crumbs.push({ label: 'Работа' }, { label: 'Проверка оплат' });
  else if (path === '/admin/mailings') crumbs.push({ label: 'Продажи' }, { label: 'Рассылки' });
  else if (path === '/admin/action-log') crumbs.push({ label: 'Продажи' }, { label: 'Журнал' });
  else if (path === '/checkin') crumbs.push({ label: 'Проверка билетов' });
  return crumbs;
});

const newRequests = ref(0);
const pendingReviews = ref(0);
let countTimer: number | null = null;

const loadNewRequests = async () => {
  if (!isAuthenticated.value || !isStaff.value) {
    newRequests.value = 0;
    return;
  }
  try {
    newRequests.value = await fetchNewSchemeRequestCount();
  } catch {
    newRequests.value = 0;
  }
};

const loadPendingReviews = async () => {
  if (!isAuthenticated.value || !(access.value.isAdmin || access.value.isManager || access.value.isOrganizer)) {
    pendingReviews.value = 0;
    return;
  }
  try {
    pendingReviews.value = await fetchPaymentReviewCount();
  } catch {
    pendingReviews.value = 0;
  }
};

const loadPaymentAccess = async () => {
  if (!isAuthenticated.value || !access.value.isOrganizer || isStaff.value) {
    hasPaymentSettings.value = false;
    return;
  }
  try {
    const settings = await fetchPayoutAccess();
    hasPaymentSettings.value = !!settings.cardEnabled || !!settings.tipsLinkEnabled;
  } catch {
    hasPaymentSettings.value = false;
  }
};

const searchQuery = ref('');
const searchOpen = ref(false);
const searchLoading = ref(false);
const searchRoot = ref<HTMLElement | null>(null);
const searchInput = ref<HTMLInputElement | null>(null);
const highlightIndex = ref(0);
const searchConcerts = ref<Concert[]>([]);
const searchTicketsList = ref<Ticket[]>([]);
const searchVenues = ref<Venue[]>([]);
let searchLoadedAt = 0;
let searchRequest = 0;

const normalize = (value: string) => value.toLocaleLowerCase('ru-RU').replace(/ё/g, 'е').trim();
const digits = (value: string) => value.replace(/\D/g, '');

const loadSearchData = async () => {
  if (Date.now() - searchLoadedAt < 30000 && (searchConcerts.value.length || searchTicketsList.value.length)) return;
  const requestId = ++searchRequest;
  searchLoading.value = true;
  const [concerts, tickets, venues] = await Promise.allSettled([fetchAllConcerts(), fetchTickets(), loadVenueCatalog()]);
  if (requestId !== searchRequest) return;
  searchConcerts.value = concerts.status === 'fulfilled' && Array.isArray(concerts.value) ? concerts.value : [];
  searchTicketsList.value = tickets.status === 'fulfilled' && Array.isArray(tickets.value) ? tickets.value : [];
  searchVenues.value = venues.status === 'fulfilled' ? venues.value.venues : [];
  searchLoadedAt = Date.now();
  searchLoading.value = false;
};

const ticketStatusLabel: Record<string, string> = {
  RESERVED: 'Ожидает подтверждения',
  SOLD: 'Продан',
  CANCELLED: 'Отменён',
  USED: 'Использован',
  REFUNDED: 'Возвращён'
};

const searchResults = computed<SearchResult[]>(() => {
  const query = normalize(searchQuery.value);
  if (!query) return [];
  const queryDigits = digits(query);
  const results: SearchResult[] = [];

  navigation.value.forEach((group) => {
    group.items.forEach((entry) => {
      if (normalize(entry.title).includes(query) || normalize(group.title).includes(query)) {
        results.push({
          id: `section-${entry.key}`,
          group: 'Разделы',
          title: entry.title,
          subtitle: group.title,
          icon: entry.icon,
          to: entry.to
        });
      }
    });
  });

  searchConcerts.value
    .filter((concert) =>
      previewHasEvent(concert.id) &&
      [concert.title, concert.venue, concert.city || '', concert.slug].some((value) => normalize(value || '').includes(query))
    )
    .slice(0, 5)
    .forEach((concert) => {
      const date = concert.concertDate
        ? new Date(concert.concertDate).toLocaleDateString('ru-RU', { day: 'numeric', month: 'long', year: 'numeric' })
        : '';
      results.push({
        id: `concert-${concert.id}`,
        group: 'Мероприятия',
        title: concert.title,
        subtitle: [date, concert.venue].filter(Boolean).join(' · '),
        icon: 'bi bi-calendar-event',
        to: `/admin/concerts/${concert.id}`
      });
    });

  searchVenues.value
    .filter((venue) =>
      [venue.name, venue.city || '', venue.address || ''].some((value) => normalize(value).includes(query))
    )
    .slice(0, 4)
    .forEach((venue) => {
      results.push({
        id: `venue-${venue.id}`,
        group: 'Площадки',
        title: venue.name,
        subtitle: [venue.city, venue.address].filter(Boolean).join(', ') || 'Адрес не указан',
        icon: 'bi bi-geo-alt',
        to: `/admin/venues/${venue.id}`
      });
    });

  const matchingTickets = searchTicketsList.value.filter((ticket) => {
    if (!previewHasEvent(ticket.concertId)) return false;
    const phoneDigits = digits(ticket.buyerPhone || '');
    return (
      normalize(ticket.buyerName || '').includes(query) ||
      normalize(ticket.id).includes(query) ||
      normalize(ticket.reservationId || '').includes(query) ||
      orderNumberMatches(ticket.reservationId, query) ||
      (queryDigits.length >= 3 && phoneDigits.includes(queryDigits))
    );
  });

  const seenOrders = new Set<string>();
  matchingTickets.forEach((ticket) => {
    if (!ticket.reservationId || seenOrders.has(ticket.reservationId) || seenOrders.size >= 4) return;
    if (!normalize(ticket.reservationId).includes(query) && !orderNumberMatches(ticket.reservationId, query) && !normalize(ticket.buyerName || '').includes(query) && !(queryDigits.length >= 3 && digits(ticket.buyerPhone || '').includes(queryDigits))) {
      return;
    }
    seenOrders.add(ticket.reservationId);
    results.push({
      id: `order-${ticket.reservationId}`,
      group: 'Заказы',
      title: ticket.buyerName || 'Заказ',
      subtitle: `Заказ ${publicOrderNumber(ticket.reservationId)}${ticket.buyerPhone ? ` · ${ticket.buyerPhone}` : ''}`,
      icon: 'bi bi-receipt',
      to: { path: '/admin/orders', query: { q: ticket.reservationId, order: ticket.reservationId } }
    });
  });

  matchingTickets.slice(0, 6).forEach((ticket) => {
    results.push({
      id: `ticket-${ticket.id}`,
      group: 'Билеты',
      title: `${ticket.buyerName || 'Покупатель'}${ticket.buyerPhone ? ` · ${ticket.buyerPhone}` : ''}`,
      subtitle: `Билет ${ticket.id} · ${ticketStatusLabel[ticket.status] || ticket.status}`,
      icon: 'bi bi-ticket-perforated',
      to: { path: '/admin/tickets', query: { q: ticket.id } }
    });
  });

  return results;
});

const groupOrder = ['Разделы', 'Мероприятия', 'Площадки', 'Заказы', 'Билеты'];

const groupedResults = computed(() =>
  groupOrder
    .map((title) => ({ title, items: searchResults.value.filter((result) => result.group === title) }))
    .filter((group) => group.items.length)
);

const flatResults = computed(() => groupedResults.value.flatMap((group) => group.items));

watch(searchQuery, () => {
  highlightIndex.value = 0;
  if (searchQuery.value.trim()) {
    searchOpen.value = true;
    void loadSearchData();
  }
});

watch(searchResults, () => {
  if (highlightIndex.value >= flatResults.value.length) highlightIndex.value = 0;
});

const openSearch = () => {
  searchOpen.value = true;
  void loadSearchData();
};

const closeSearch = () => {
  searchOpen.value = false;
  searchInput.value?.blur();
};

const clearSearch = () => {
  searchQuery.value = '';
  searchInput.value?.focus();
};

const moveHighlight = (step: number) => {
  const count = flatResults.value.length;
  if (!count) return;
  highlightIndex.value = (highlightIndex.value + step + count) % count;
};

const goToResult = (result: SearchResult) => {
  searchOpen.value = false;
  searchQuery.value = '';
  searchInput.value?.blur();
  void router.push(result.to);
};

const openHighlighted = () => {
  const result = flatResults.value[highlightIndex.value];
  if (result) goToResult(result);
};

const onDocumentClick = (event: MouseEvent) => {
  if (searchRoot.value && !searchRoot.value.contains(event.target as Node)) {
    searchOpen.value = false;
  }
};

const onKeydown = (event: KeyboardEvent) => {
  if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k' && canSearch.value && isAuthenticated.value) {
    event.preventDefault();
    searchInput.value?.focus();
    openSearch();
  }
  if (event.key === 'Escape') menuOpen.value = false;
};

watch(() => route.path, (path, previous) => {
  if (path !== previous) eventCrumbTitle.value = '';
});

watch(() => route.fullPath, () => {
  menuOpen.value = false;
  searchOpen.value = false;
  void loadNewRequests();
  void loadPendingReviews();
  void loadPaymentAccess();
});
watch(isAuthenticated, () => {
  searchLoadedAt = 0;
  searchConcerts.value = [];
  searchTicketsList.value = [];
  void loadNewRequests();
  void loadPendingReviews();
});

watch(() => adminStore.token, () => {
  void loadPaymentAccess();
});

const checkAdminSession = () => {
  adminStore.ensureSession();
};

onMounted(() => {
  checkAdminSession();
  void loadNewRequests();
  void loadPendingReviews();
  void loadPaymentAccess();
  window.addEventListener('scheme-requests-changed', loadNewRequests);
  window.addEventListener('payment-reviews-changed', loadPendingReviews);
  window.addEventListener('admin-event-title', onEventTitle);
  window.addEventListener('focus', checkAdminSession);
  document.addEventListener('visibilitychange', checkAdminSession);
  document.addEventListener('mousedown', onDocumentClick);
  document.addEventListener('keydown', onKeydown);
  countTimer = window.setInterval(() => {
    void loadNewRequests();
    void loadPendingReviews();
  }, 60000);
});

onBeforeUnmount(() => {
  window.removeEventListener('scheme-requests-changed', loadNewRequests);
  window.removeEventListener('payment-reviews-changed', loadPendingReviews);
  window.removeEventListener('admin-event-title', onEventTitle);
  window.removeEventListener('focus', checkAdminSession);
  document.removeEventListener('visibilitychange', checkAdminSession);
  document.removeEventListener('mousedown', onDocumentClick);
  document.removeEventListener('keydown', onKeydown);
  if (countTimer) window.clearInterval(countTimer);
});

const leavePreview = () => {
  stopOrganizerPreview();
};

const handleSignOut = () => {
  stopOrganizerPreview();
  adminStore.signOut();
  menuOpen.value = false;
  router.push('/admin');
};
</script>

<style scoped>
.admin-layout {
  --admin-lime: #dbff06;
  --admin-black: #0b0b0b;
  --admin-sidebar-width: 264px;
  min-height: 100vh;
  display: flex;
  background: #f4f5f2;
  color: #141414;
}

.admin-sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 1040;
  width: var(--admin-sidebar-width);
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(circle at 0% 0%, rgba(219, 255, 6, 0.08), transparent 38%),
    var(--admin-black);
  color: #fff;
  border-right: 1px solid rgba(255, 255, 255, 0.06);
}

.admin-sidebar__brand {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 22px 22px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
}

.admin-sidebar__logo img {
  height: 44px;
  width: auto;
}

.admin-sidebar__close {
  display: none;
  width: 36px;
  height: 36px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 10px;
  background: transparent;
  color: #fff;
}

.admin-sidebar__nav {
  flex: 1;
  overflow-y: auto;
  padding: 14px 12px 18px;
  scrollbar-width: thin;
  scrollbar-color: rgba(255, 255, 255, 0.18) transparent;
}

.admin-nav-group + .admin-nav-group {
  margin-top: 18px;
}

.admin-nav-group__title {
  padding: 0 12px 8px;
  font-size: 0.68rem;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: rgba(255, 255, 255, 0.38);
}

.admin-nav-link {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 42px;
  padding: 9px 12px;
  margin-bottom: 2px;
  border-radius: 12px;
  color: rgba(255, 255, 255, 0.72);
  text-decoration: none;
  font-size: 0.92rem;
  font-weight: 500;
  transition: background-color 0.16s ease, color 0.16s ease;
}

.admin-nav-link i {
  width: 20px;
  font-size: 1.05rem;
  text-align: center;
  color: rgba(255, 255, 255, 0.55);
  transition: color 0.16s ease;
}

.admin-nav-link__label {
  flex: 1;
  min-width: 0;
}

.admin-nav-link:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}

.admin-nav-link:hover i {
  color: #fff;
}

.admin-nav-link.is-active {
  background: rgba(219, 255, 6, 0.12);
  color: var(--admin-lime);
}

.admin-nav-link.is-active::before {
  content: '';
  position: absolute;
  left: -12px;
  top: 9px;
  bottom: 9px;
  width: 3px;
  border-radius: 0 4px 4px 0;
  background: var(--admin-lime);
}

.admin-nav-link.is-active i {
  color: var(--admin-lime);
}

.admin-nav-link__badge {
  min-width: 22px;
  height: 22px;
  padding: 0 7px;
  border-radius: 999px;
  background: var(--admin-lime);
  color: #000;
  font-size: 0.72rem;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.admin-sidebar__footer {
  padding: 14px 14px 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
}

.admin-user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 6px 12px;
}

.admin-user__avatar {
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--admin-lime);
  color: #000;
  font-weight: 700;
}

.admin-user__avatar--light {
  width: 34px;
  height: 34px;
  background: #0b0b0b;
  color: var(--admin-lime);
}

.admin-user__text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.admin-user__name {
  font-size: 0.88rem;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-user__role {
  font-size: 0.75rem;
  color: rgba(255, 255, 255, 0.48);
}

.admin-sidebar__actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.admin-sidebar__action {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 36px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 10px;
  background: transparent;
  color: rgba(255, 255, 255, 0.78);
  font-size: 0.82rem;
  text-decoration: none;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.admin-sidebar__action:hover {
  background: var(--admin-lime);
  border-color: var(--admin-lime);
  color: #000;
}

.admin-preview {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin: 16px 24px 0;
  padding: 12px 16px;
  border: 1px solid #e4e7b0;
  border-radius: 14px;
  background: #f7fbd9;
}

.admin-preview strong,
.admin-preview span {
  display: block;
}

.admin-preview span {
  margin-top: 2px;
  color: #4d5344;
  font-size: 0.86rem;
}

.admin-preview button {
  min-height: 36px;
  padding: 0 14px;
  border: 0;
  border-radius: 10px;
  background: #0b0b0b;
  color: #fff;
  font-weight: 600;
}

.admin-preview button:hover {
  background: #dbff06;
  color: #000;
}

.admin-workspace {
  flex: 1;
  min-width: 0;
  margin-left: var(--admin-sidebar-width);
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.admin-layout--guest .admin-workspace {
  margin-left: 0;
  background:
    radial-gradient(circle at 15% 10%, rgba(219, 255, 6, 0.16), transparent 32%),
    #0b0b0b;
}

.admin-topbar {
  position: sticky;
  top: 0;
  z-index: 1020;
  display: flex;
  align-items: center;
  gap: 18px;
  min-height: 68px;
  padding: 10px 28px;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid #e6e7e2;
}

.admin-topbar__menu {
  display: none;
  width: 40px;
  height: 40px;
  border: 1px solid #dedfd9;
  border-radius: 11px;
  background: #fff;
  font-size: 1.35rem;
  line-height: 1;
}

.admin-breadcrumbs {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  font-size: 0.9rem;
  white-space: nowrap;
}

.admin-breadcrumbs__home,
.admin-breadcrumbs__link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #6b6f68;
  text-decoration: none;
}

.admin-breadcrumbs__home:hover,
.admin-breadcrumbs__link:hover {
  color: #0b0b0b;
}

.admin-breadcrumbs__sep {
  font-size: 0.65rem;
  color: #b3b6ae;
}

.admin-breadcrumbs__current {
  font-weight: 600;
  color: #0b0b0b;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-search {
  position: relative;
  flex: 1;
  max-width: 520px;
  margin-left: auto;
}

.admin-search__icon {
  position: absolute;
  left: 14px;
  top: 50%;
  transform: translateY(-50%);
  color: #8a8e86;
  pointer-events: none;
}

.admin-search__input {
  width: 100%;
  height: 42px;
  padding: 0 78px 0 40px;
  border: 1px solid #e1e2dc;
  border-radius: 12px;
  background: #f6f7f3;
  color: #141414;
  font-size: 0.9rem;
  outline: none;
  transition: border-color 0.16s ease, background-color 0.16s ease, box-shadow 0.16s ease;
}

.admin-search__input::-webkit-search-cancel-button {
  display: none;
}

.admin-search__input::placeholder {
  color: #969a92;
}

.admin-search__input:focus {
  background: #fff;
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.admin-search__hint {
  position: absolute;
  right: 12px;
  top: 50%;
  transform: translateY(-50%);
  padding: 2px 7px;
  border: 1px solid #dcded7;
  border-radius: 6px;
  background: #fff;
  color: #7c8078;
  font-size: 0.72rem;
  font-family: inherit;
}

.admin-search__clear {
  position: absolute;
  right: 52px;
  top: 50%;
  transform: translateY(-50%);
  width: 24px;
  height: 24px;
  border: 0;
  border-radius: 50%;
  background: #e6e7e2;
  color: #333;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.admin-search__results {
  position: absolute;
  top: calc(100% + 8px);
  left: 0;
  right: 0;
  max-height: min(70vh, 520px);
  overflow-y: auto;
  padding: 8px;
  border: 1px solid #e4e5df;
  border-radius: 16px;
  background: #fff;
  box-shadow: 0 18px 40px rgba(0, 0, 0, 0.14);
}

.admin-search__group {
  padding: 10px 10px 6px;
  font-size: 0.68rem;
  font-weight: 700;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: #8a8e86;
}

.admin-search__result {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 9px 10px;
  border: 0;
  border-radius: 11px;
  background: transparent;
  text-align: left;
  color: #141414;
}

.admin-search__result.is-highlighted {
  background: #f3f7d8;
}

.admin-search__result-icon {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #0b0b0b;
  color: var(--admin-lime);
}

.admin-search__result-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.admin-search__result-title {
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-search__result-subtitle {
  font-size: 0.78rem;
  color: #767a72;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-search__result-enter {
  color: #a2a69e;
  opacity: 0;
}

.admin-search__result.is-highlighted .admin-search__result-enter {
  opacity: 1;
}

.admin-search__empty {
  padding: 22px 12px;
  text-align: center;
  color: #767a72;
  font-size: 0.9rem;
}

.admin-topbar__user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding-left: 16px;
  border-left: 1px solid #e6e7e2;
}

.admin-topbar__user-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
  max-width: 180px;
}

.admin-topbar__user-name {
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.admin-topbar__user-role {
  font-size: 0.74rem;
  color: #7a7e76;
}

.admin-guest-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 28px;
}

.admin-guest-header__logo img {
  height: 48px;
}

.admin-guest-header__site {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 8px 14px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-radius: 10px;
  color: #fff;
  text-decoration: none;
}

.admin-guest-header__site:hover {
  background: var(--admin-lime);
  border-color: var(--admin-lime);
  color: #000;
}

.admin-main {
  flex: 1;
  min-width: 0;
}

.admin-sidebar-backdrop {
  display: none;
}

@media (max-width: 1199.98px) {
  .admin-topbar__user-text {
    display: none;
  }
}

@media (max-width: 991.98px) {
  .admin-sidebar {
    transform: translateX(-100%);
    transition: transform 0.22s ease;
    box-shadow: 18px 0 40px rgba(0, 0, 0, 0.28);
  }

  .admin-layout--menu-open .admin-sidebar {
    transform: translateX(0);
  }

  .admin-sidebar__close {
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }

  .admin-sidebar-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 1035;
    background: rgba(0, 0, 0, 0.48);
  }

  .admin-preview {
    margin: 12px 14px 0;
  }

  .admin-workspace {
    margin-left: 0;
  }

  .admin-topbar {
    gap: 10px;
    padding: 10px 14px;
    flex-wrap: wrap;
  }

  .admin-topbar__menu {
    display: inline-flex;
    align-items: center;
    justify-content: center;
  }

  .admin-breadcrumbs {
    flex: 1;
  }

  .admin-search {
    order: 5;
    flex-basis: 100%;
    max-width: none;
    margin-left: 0;
  }

  .admin-topbar__user {
    border-left: 0;
    padding-left: 0;
  }

  .admin-search__hint {
    display: none;
  }

  .admin-search__clear {
    right: 12px;
  }
}

@media (max-width: 575.98px) {
  .admin-breadcrumbs__home span {
    display: none;
  }

  .admin-breadcrumbs {
    font-size: 0.84rem;
    overflow: hidden;
  }
}
</style>
