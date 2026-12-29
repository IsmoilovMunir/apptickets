import { createRouter, createWebHistory } from 'vue-router';
import HomePage from '../views/HomePage.vue';
import AdminHome from '../views/AdminHome.vue';
import CheckinDashboard from '../views/CheckinDashboard.vue';
import CheckinHome from '../views/CheckinHome.vue';
import AdminLayout from '../layouts/AdminLayout.vue';
import CheckinLayout from '../layouts/CheckinLayout.vue';
import ConcertPage from '../views/ConcertPage.vue';
import ConcertsManagement from '../views/ConcertsManagement.vue';
import EventsListPage from '../views/EventsListPage.vue';
import EventCreateWizard from '../views/EventCreateWizard.vue';
import SalesRecords from '../components/SalesRecords.vue';
import SchemeLibraryPage from '../views/SchemeLibraryPage.vue';
import SchemeEditorPage from '../views/SchemeEditorPage.vue';
import SchemeRequestsPage from '../views/SchemeRequestsPage.vue';
import OrganizersPage from '../views/OrganizersPage.vue';
import OrganizerDetailPage from '../views/OrganizerDetailPage.vue';
import UsersPage from '../views/UsersPage.vue';
import ReportsPage from '../views/ReportsPage.vue';
import PromoCodesPage from '../views/PromoCodesPage.vue';
import UsedTicketsPage from '../views/UsedTicketsPage.vue';
import VenuesPage from '../views/VenuesPage.vue';
import VenueDetailPage from '../views/VenueDetailPage.vue';
import PayoutsPage from '../views/PayoutsPage.vue';
import PayoutCardPage from '../views/PayoutCardPage.vue';
import PaymentReviewsPage from '../views/PaymentReviewsPage.vue';
import PaymentPage from '../views/PaymentPage.vue';
import MailingsPage from '../views/MailingsPage.vue';
import ActionLogPage from '../views/ActionLogPage.vue';
import { sectionPaths } from '../utils/adminNavigation';
import { isAdminTokenExpired } from '../stores/adminStore';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'home',
      component: HomePage
    },
    {
      path: '/admin',
      component: AdminLayout,
      meta: { requiresAuth: true, adminShell: true },
      children: [
        {
          path: '',
          name: 'admin',
          component: AdminHome,
          beforeEnter: (to) => {
            const section = typeof to.query.section === 'string' ? to.query.section : '';
            const target = sectionPaths[section];
            if (!target) return true;
            const query = { ...to.query };
            delete query.section;
            return { path: target, query };
          }
        },
        {
          path: 'concerts',
          name: 'admin-concerts',
          component: EventsListPage
        },
        {
          path: 'concerts/new',
          name: 'admin-concert-new',
          component: EventCreateWizard,
          meta: { eventPage: 'new' }
        },
        {
          path: 'concerts/:id(\\d+)',
          name: 'admin-concert',
          component: ConcertsManagement,
          meta: { eventPage: 'detail' }
        },
        {
          path: 'organizers',
          name: 'admin-organizers',
          component: OrganizersPage,
          meta: { adminOnly: true }
        },
        {
          path: 'organizers/:id(\\d+)',
          name: 'admin-organizer',
          component: OrganizerDetailPage,
          meta: { adminOnly: true }
        },
        {
          path: 'tickets',
          name: 'admin-tickets',
          component: SalesRecords,
          props: { mode: 'tickets' },
          meta: { section: 'tickets' }
        },
        {
          path: 'orders',
          name: 'admin-orders',
          component: SalesRecords,
          props: { mode: 'orders' },
          meta: { section: 'reservations' }
        },
        {
          path: 'payment-reviews',
          name: 'admin-payment-reviews',
          component: PaymentReviewsPage
        },
        {
          path: 'refunds',
          name: 'admin-refunds',
          component: SalesRecords,
          props: { mode: 'refunds' },
          meta: { section: 'refunds' }
        },
        {
          path: 'seat-config',
          redirect: '/admin/concerts'
        },
        {
          path: 'users',
          name: 'admin-users',
          component: UsersPage,
          meta: { section: 'users' }
        },
        {
          path: 'reports',
          name: 'admin-reports',
          component: ReportsPage
        },
        {
          path: 'payouts',
          name: 'admin-payouts',
          component: PayoutsPage
        },
        {
          path: 'payout-card',
          name: 'admin-payout-card',
          component: PayoutCardPage,
          meta: { organizerOnly: true }
        },
        {
          path: 'mailings',
          name: 'admin-mailings',
          component: MailingsPage
        },
        {
          path: 'action-log',
          name: 'admin-action-log',
          component: ActionLogPage
        },
        {
          path: 'promo-codes',
          name: 'admin-promo-codes',
          component: PromoCodesPage,
          meta: { section: 'promo-codes', staffOnly: true }
        },
        {
          path: 'used-tickets',
          name: 'admin-used-tickets',
          component: UsedTicketsPage,
          meta: { section: 'used-tickets', adminOnly: true }
        },
        {
          path: 'schemes',
          name: 'admin-schemes',
          component: SchemeLibraryPage
        },
        {
          path: 'venues',
          name: 'admin-venues',
          component: VenuesPage
        },
        {
          path: 'venues/:id(-?\\d+)',
          name: 'admin-venue',
          component: VenueDetailPage
        },
        {
          path: 'scheme-requests',
          name: 'admin-scheme-requests',
          component: SchemeRequestsPage
        },
        {
          path: 'my-scheme-requests',
          name: 'my-scheme-requests',
          component: SchemeRequestsPage
        }
      ]
    },
    {
      path: '/admin/schemes/:id/edit',
      name: 'admin-scheme-editor',
      component: SchemeEditorPage,
      meta: { requiresAuth: true, fullscreen: true, staffOnly: true }
    },
    {
      path: '/checkin',
      component: CheckinLayout,
      meta: { requiresAuth: false, checkinShell: true },
      children: [
        {
          path: '',
          name: 'checkin',
          component: CheckinHome
        },
        {
          path: 'scan',
          name: 'checkin-scan',
          component: CheckinDashboard
        }
      ]
    },
    {
      path: '/pay/:id',
      name: 'payment',
      component: PaymentPage
    },
    {
      path: '/widget/:slug',
      name: 'concert-widget',
      component: ConcertPage,
      props: true,
      meta: { embed: true, widget: true }
    },
    // Важно: этот маршрут должен быть последним, чтобы не перехватывать другие маршруты
    {
      path: '/:slug',
      name: 'concert',
      component: ConcertPage,
      props: true,
      meta: {
        key: (route: any) => route.params.slug // Уникальный ключ для каждого slug
      }
    }
  ]
});

function hasAdminRole(token: string): boolean {
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    return roles.includes('ROLE_ADMIN');
  } catch {
    return false;
  }
}

function hasOrganizerRole(token: string): boolean {
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    return roles.includes('ROLE_ORGANIZER') && !roles.includes('ROLE_ADMIN') && !roles.includes('ROLE_MANAGER');
  } catch {
    return false;
  }
}

function isCheckinOnly(token: string): boolean {
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    return roles.includes('ROLE_CHECKIN')
      && !roles.includes('ROLE_ADMIN')
      && !roles.includes('ROLE_MANAGER')
      && !roles.includes('ROLE_ORGANIZER');
  } catch {
    return false;
  }
}

function hasStaffRole(token: string): boolean {
  try {
    const payload = token.split('.')[1];
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/'));
    const data = JSON.parse(json) as { roles?: unknown };
    const roles = Array.isArray(data.roles) ? data.roles.map(String) : [];
    return roles.includes('ROLE_ADMIN') || roles.includes('ROLE_MANAGER');
  } catch {
    return false;
  }
}

// Navigation guard для защиты админских маршрутов
router.beforeEach((to, from, next) => {
  // Получаем токен из localStorage напрямую, так как store может быть не инициализирован
  let token = localStorage.getItem('ticketing-token');
  if (token && isAdminTokenExpired(token)) {
    localStorage.removeItem('ticketing-token');
    token = null;
  }
  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth);

  if (token && isCheckinOnly(token) && (to.path === '/admin' || to.path.startsWith('/admin/'))) {
    next('/checkin');
    return;
  }

  if (to.matched.some((record) => record.meta.staffOnly) && token && !hasStaffRole(token)) {
    next('/admin/schemes');
    return;
  }

  if (to.matched.some((record) => record.meta.adminOnly) && token && !hasAdminRole(token)) {
    next('/admin');
    return;
  }

  if (to.matched.some((record) => record.meta.organizerOnly) && token && !hasOrganizerRole(token)) {
    next('/admin');
    return;
  }

  if (requiresAuth && !token) {
    // Если требуется авторизация, но токена нет - разрешаем доступ к /admin
    // (там будет форма входа)
    if (to.path === '/admin' || to.path.startsWith('/admin/')) {
      next();
    } else if (to.path === '/checkin' || to.path.startsWith('/checkin/')) {
      next();
    } else {
      // Перенаправляем на страницу входа в админку
      next('/admin');
    }
  } else {
    next();
  }
});

export default router;
