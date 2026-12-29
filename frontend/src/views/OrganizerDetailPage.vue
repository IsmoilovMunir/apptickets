<template>
  <section class="org">
    <div v-if="error" class="org-alert org-alert--error">{{ error }}</div>
    <div v-else-if="loading && !organizer" class="org-empty">Загружаем карточку организатора…</div>

    <template v-else-if="organizer">
      <header class="org__header">
        <div class="org__title">
          <span class="org-avatar">{{ initial(organizer.name) }}</span>
          <div>
            <p>Организатор</p>
            <h1>{{ organizer.name }}</h1>
            <span class="org-status" :class="organizer.enabled ? 'org-status--on' : 'org-status--off'">
              {{ organizer.enabled ? 'Вход разрешён' : 'Вход отключён' }}
            </span>
          </div>
        </div>
        <div class="org__actions">
          <button type="button" class="org-btn org-btn--ghost" :disabled="loading" @click="load">
            <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
            Обновить
          </button>
          <button type="button" class="org-btn org-btn--primary" @click="openCabinet">
            <i class="bi bi-box-arrow-up-right"></i>
            Открыть кабинет
          </button>
        </div>
      </header>

      <p class="org-lead">Кабинет открывается в режиме просмотра: вы остаётесь администратором и видите мероприятия, заказы и билеты этого организатора, чтобы помочь с настройкой.</p>

      <dl class="org-stats">
        <div>
          <dt>Мероприятия</dt>
          <dd>{{ organizer.eventsCount }}</dd>
        </div>
        <div>
          <dt>Билеты проданы</dt>
          <dd>{{ organizer.ticketsSold }}</dd>
        </div>
        <div>
          <dt>Выручка</dt>
          <dd>{{ money(organizer.revenueCents) }}</dd>
        </div>
        <div>
          <dt>Сотрудники</dt>
          <dd>{{ staff.length }}</dd>
        </div>
      </dl>

      <section class="org-card org-pay">
        <div class="org-card__head">
          <h2>Доступ к способам оплаты</h2>
        </div>
        <p class="org-muted">Включённые способы организатор настраивает в своём кабинете. Если включены оба, покупатель сначала видит tips.tips.</p>
        <div class="org-pay__list">
          <label class="org-pay__item">
            <span>
              <strong>Оплата через tips.tips</strong>
              <small>{{ organizer.tipsLinkEnabled ? (organizer.tipsLink || 'Ссылка пока не указана') : 'Доступ закрыт' }}</small>
            </span>
            <input
              type="checkbox"
              role="switch"
              :checked="!!organizer.tipsLinkEnabled"
              :disabled="accessSaving"
              @change="toggleAccess('tipsLinkEnabled', $event)"
            />
          </label>
          <label class="org-pay__item">
            <span>
              <strong>Оплата по номеру карты</strong>
              <small>{{ organizer.payoutCardEnabled ? (organizer.payoutCardMasked || 'Карта пока не указана') : 'Доступ закрыт' }}</small>
            </span>
            <input
              type="checkbox"
              role="switch"
              :checked="!!organizer.payoutCardEnabled"
              :disabled="accessSaving"
              @change="toggleAccess('payoutCardEnabled', $event)"
            />
          </label>
        </div>
        <p v-if="accessError" class="org-alert org-alert--error">{{ accessError }}</p>
      </section>

      <div class="org-layout">
        <section class="org-card">
          <div class="org-card__head">
            <h2>Контакты и доступ</h2>
            <button type="button" class="org-btn org-btn--ghost org-btn--small" @click="editing = !editing">
              {{ editing ? 'Закрыть' : 'Изменить' }}
            </button>
          </div>

          <dl v-if="!editing" class="org-facts">
            <div>
              <dt>Логин</dt>
              <dd>{{ organizer.username || '—' }}</dd>
            </div>
            <div>
              <dt>Контакт</dt>
              <dd>{{ organizer.contactName || '—' }}</dd>
            </div>
            <div>
              <dt>Телефон</dt>
              <dd>{{ organizer.phone || '—' }}</dd>
            </div>
            <div>
              <dt>Email</dt>
              <dd>{{ organizer.email || '—' }}</dd>
            </div>
            <div v-if="organizer.payoutCardEnabled">
              <dt>Карта для оплаты</dt>
              <dd>{{ organizer.payoutCardMasked || 'Не указана' }}</dd>
            </div>
            <div v-if="organizer.payoutCardEnabled && organizer.payoutCardHolder">
              <dt>Получатель</dt>
              <dd>{{ organizer.payoutCardHolder }}</dd>
            </div>
            <div v-if="organizer.payoutCardEnabled && organizer.payoutCardBank">
              <dt>Банк</dt>
              <dd>{{ organizer.payoutCardBank }}</dd>
            </div>
            <div>
              <dt>Доступ</dt>
              <dd>{{ organizer.enabled ? 'Организатор может войти в кабинет' : 'Вход в кабинет закрыт' }}</dd>
            </div>
            <div v-if="organizer.createdAt">
              <dt>Зарегистрирован</dt>
              <dd>{{ formatDate(organizer.createdAt) }}</dd>
            </div>
          </dl>

          <form v-else class="org-form" @submit.prevent="saveEdit">
            <label>Название *<input v-model="editForm.name" required maxlength="255" /></label>
            <label>Логин *<input v-model="editForm.username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" /></label>
            <label>Новый пароль<input v-model="editForm.password" maxlength="72" placeholder="Пусто — не менять" autocomplete="new-password" /></label>
            <label>Контакт<input v-model="editForm.contactName" maxlength="255" /></label>
            <label>Телефон<input v-model="editForm.phone" maxlength="64" /></label>
            <label>Email<input v-model="editForm.email" type="email" maxlength="255" /></label>
            <label v-if="organizer.tipsLinkEnabled">Ссылка tips.tips<input v-model="editForm.tipsLink" maxlength="500" inputmode="url" autocomplete="off" placeholder="https://tips.tips/…" /></label>
            <template v-if="organizer.payoutCardEnabled">
              <label>ФИО получателя<input v-model="editForm.payoutCardHolder" maxlength="255" /></label>
              <label>Банк<input v-model="editForm.payoutCardBank" maxlength="128" /></label>
              <label>Номер карты<input :value="editForm.payoutCardNumber" maxlength="23" inputmode="numeric" autocomplete="off" @input="onCardInput" /></label>
            </template>
            <label class="org-check">
              <input v-model="editForm.enabled" type="checkbox" />
              Вход разрешён
            </label>
            <div class="org-form__actions">
              <button class="org-btn org-btn--primary org-btn--small" :disabled="saving">Сохранить</button>
              <button type="button" class="org-btn org-btn--ghost org-btn--small" @click="editing = false">Отмена</button>
            </div>
            <p v-if="editError" class="org-alert org-alert--error">{{ editError }}</p>
            <p v-if="editSuccess" class="org-alert org-alert--success">{{ editSuccess }}</p>
          </form>
        </section>

        <section class="org-card">
          <div class="org-card__head">
            <h2>Сотрудники</h2>
          </div>
          <p v-if="staff.length === 0" class="org-muted">У организатора пока нет учётных записей.</p>
          <ul v-else class="org-staff">
            <li v-for="person in staff" :key="person.id">
              <div>
                <strong>{{ person.username }}</strong>
                <span>{{ roleNames(person.roles) }}</span>
              </div>
              <span class="org-status" :class="person.enabled ? 'org-status--on' : 'org-status--off'">
                {{ person.enabled ? 'Активен' : 'Отключён' }}
              </span>
            </li>
          </ul>
          <form class="org-form org-form--staff" @submit.prevent="addStaff">
            <h3>Добавить сотрудника</h3>
            <label>Логин *<input v-model="staffForm.username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" /></label>
            <label>Пароль *<input v-model="staffForm.password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
            <label>
              Роль
              <select v-model="staffForm.role">
                <option value="ORGANIZER">Организатор</option>
                <option value="CHECKIN">Сотрудник на входе</option>
              </select>
            </label>
            <button class="org-btn org-btn--primary org-btn--small" :disabled="staffSaving">Добавить</button>
            <p v-if="staffError" class="org-alert org-alert--error">{{ staffError }}</p>
            <p v-if="staffSuccess" class="org-alert org-alert--success">{{ staffSuccess }}</p>
          </form>
        </section>
      </div>

      <section class="org-card">
        <div class="org-card__head">
          <h2>Мероприятия и продажи</h2>
          <RouterLink class="org-btn org-btn--ghost org-btn--small" :to="{ path: '/admin/concerts', query: { organizer: organizer.name } }">
            Все мероприятия
          </RouterLink>
        </div>
        <p v-if="!organizer.events?.length" class="org-muted">Мероприятий ещё нет. Организатор создаёт их сам после входа, либо вы можете открыть кабинет и помочь с настройкой.</p>
        <div v-else>
          <div class="org-table-wrap">
            <table class="org-table">
              <thead>
                <tr>
                  <th>Мероприятие</th>
                  <th>Дата</th>
                  <th>Билеты</th>
                  <th>Выручка</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="event in organizer.events" :key="event.id">
                  <td>
                    <RouterLink :to="`/admin/concerts/${event.id}`">{{ event.title }}</RouterLink>
                    <div>{{ event.venue || 'Площадка не указана' }}</div>
                  </td>
                  <td>{{ formatDate(event.concertDate) }}</td>
                  <td>{{ event.ticketsSold }}</td>
                  <td>{{ money(event.revenueCents) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="org-event-cards">
            <RouterLink v-for="event in organizer.events" :key="event.id" class="org-event-card" :to="`/admin/concerts/${event.id}`">
              <strong>{{ event.title }}</strong>
              <span>{{ event.venue || 'Площадка не указана' }}</span>
              <span>{{ formatDate(event.concertDate) }}</span>
              <span>{{ event.ticketsSold }} билетов · {{ money(event.revenueCents) }}</span>
            </RouterLink>
          </div>
        </div>
        <div class="org-links">
          <RouterLink :to="{ path: '/admin/orders' }">Заказы</RouterLink>
          <RouterLink :to="{ path: '/admin/tickets' }">Билеты</RouterLink>
        </div>
      </section>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import { addOrganizerStaff, fetchOrganizer, updateOrganizer, updateOrganizerPaymentAccess } from '../services/api';
import type { AdminRole, OrganizerSummary } from '../types';
import { formatCardNumber } from '../utils/cardNumber';
import { startOrganizerPreview } from '../utils/organizerPreview';

const route = useRoute();
const router = useRouter();
const organizer = ref<OrganizerSummary | null>(null);
const loading = ref(false);
const error = ref('');
const editing = ref(false);
const saving = ref(false);
const editError = ref('');
const editSuccess = ref('');
const accessSaving = ref(false);
const accessError = ref('');
const staffSaving = ref(false);
const staffError = ref('');
const staffSuccess = ref('');

const editForm = reactive({
  name: '',
  username: '',
  password: '',
  contactName: '',
  phone: '',
  email: '',
  enabled: true,
  payoutCardHolder: '',
  payoutCardBank: '',
  payoutCardNumber: '',
  tipsLink: ''
});

const staffForm = reactive({
  username: '',
  password: '',
  role: 'CHECKIN' as 'ORGANIZER' | 'CHECKIN'
});

const staff = computed(() => {
  if (organizer.value?.staff?.length) return organizer.value.staff;
  if (!organizer.value?.username) return [];
  return [{
    id: 'login',
    username: organizer.value.username,
    roles: ['ORGANIZER'] as AdminRole[],
    enabled: organizer.value.enabled,
    createdAt: organizer.value.createdAt
  }];
});

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const initial = (name: string) => name.trim().charAt(0).toUpperCase() || 'О';

const formatDate = (value?: string | null) => {
  if (!value) return '—';
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
};

const roleNames = (roles: AdminRole[]) =>
  roles.map((role) => ({ ADMIN: 'Администратор', MANAGER: 'Менеджер', CHECKIN: 'Сотрудник на входе', ORGANIZER: 'Организатор' }[role] || role)).join(', ');

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось выполнить запрос';
};

const fillEdit = (item: OrganizerSummary) => {
  editForm.name = item.name;
  editForm.username = item.username || '';
  editForm.password = '';
  editForm.contactName = item.contactName || '';
  editForm.phone = item.phone || '';
  editForm.email = item.email || '';
  editForm.enabled = item.enabled;
  editForm.payoutCardHolder = item.payoutCardHolder || '';
  editForm.payoutCardBank = item.payoutCardBank || '';
  editForm.payoutCardNumber = formatCardNumber(item.payoutCardNumber);
  editForm.tipsLink = item.tipsLink || '';
};

const toggleAccess = async (key: 'payoutCardEnabled' | 'tipsLinkEnabled', event: Event) => {
  if (!organizer.value) return;
  const input = event.target as HTMLInputElement;
  accessSaving.value = true;
  accessError.value = '';
  try {
    organizer.value = await updateOrganizerPaymentAccess(organizer.value.id, { [key]: input.checked });
  } catch (err) {
    accessError.value = messageOf(err);
  } finally {
    input.checked = !!organizer.value?.[key];
    accessSaving.value = false;
  }
};

const onCardInput = (event: Event) => {
  editForm.payoutCardNumber = formatCardNumber((event.target as HTMLInputElement).value);
};

const load = async () => {
  const id = Number(route.params.id);
  if (!id) return;
  loading.value = true;
  error.value = '';
  try {
    organizer.value = await fetchOrganizer(id);
    fillEdit(organizer.value);
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const saveEdit = async () => {
  if (!organizer.value) return;
  saving.value = true;
  editError.value = '';
  editSuccess.value = '';
  try {
    organizer.value = await updateOrganizer(organizer.value.id, {
      name: editForm.name.trim(),
      username: editForm.username.trim(),
      password: editForm.password.trim() || undefined,
      contactName: editForm.contactName.trim(),
      phone: editForm.phone.trim(),
      email: editForm.email.trim(),
      enabled: editForm.enabled,
      ...(organizer.value.payoutCardEnabled ? {
        payoutCardHolder: editForm.payoutCardHolder.trim(),
        payoutCardBank: editForm.payoutCardBank.trim(),
        payoutCardNumber: editForm.payoutCardNumber.trim()
      } : {}),
      ...(organizer.value.tipsLinkEnabled ? { tipsLink: editForm.tipsLink.trim() } : {})
    });
    fillEdit(organizer.value);
    editSuccess.value = 'Данные организатора сохранены.';
  } catch (err) {
    editError.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

const addStaff = async () => {
  if (!organizer.value) return;
  staffSaving.value = true;
  staffError.value = '';
  staffSuccess.value = '';
  try {
    organizer.value = await addOrganizerStaff(organizer.value.id, { ...staffForm });
    staffSuccess.value = `Сотрудник ${staffForm.username} добавлен.`;
    staffForm.username = '';
    staffForm.password = '';
    staffForm.role = 'CHECKIN';
  } catch (err) {
    staffError.value = messageOf(err);
  } finally {
    staffSaving.value = false;
  }
};

const openCabinet = async () => {
  if (!organizer.value) return;
  startOrganizerPreview({
    id: organizer.value.id,
    name: organizer.value.name,
    eventIds: (organizer.value.events || []).map((event) => event.id)
  });
  await router.push('/admin/concerts');
};

watch(() => route.params.id, load);
onMounted(load);
</script>

<style scoped>
.org {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.org__header,
.org__title,
.org__actions,
.org-card__head,
.org-form__actions,
.org-links {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.org__header,
.org-card__head {
  align-items: flex-start;
  justify-content: space-between;
}

.org__title {
  align-items: center;
}

.org__title p {
  margin: 0;
  color: #6d716a;
  font-size: 0.8rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.org__title h1 {
  margin: 2px 0 8px;
  font-size: 1.7rem;
}

.org-avatar {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.3rem;
  font-weight: 700;
}

.org-lead {
  max-width: 760px;
  margin: 16px 0 18px;
  color: #6d716a;
}

.org-stats {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin: 0 0 18px;
}

.org-stats div,
.org-card {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.org-stats div {
  padding: 14px 16px;
}

.org-stats dt,
.org-facts dt {
  color: #74786f;
  font-size: 0.76rem;
  font-weight: 600;
}

.org-stats dd {
  margin: 4px 0 0;
  font-size: 1.2rem;
  font-weight: 700;
}

.org-pay {
  margin-bottom: 16px;
}

.org-pay__list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin-top: 14px;
}

.org-pay__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 16px;
  border-radius: 14px;
  background: #f6f7f1;
  cursor: pointer;
}

.org-pay__item span {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.org-pay__item small {
  color: #6d716a;
  font-size: 0.82rem;
  overflow-wrap: anywhere;
}

.org-pay__item input {
  appearance: none;
  position: relative;
  flex: 0 0 auto;
  width: 46px;
  height: 26px;
  margin: 0;
  border-radius: 999px;
  background: #c9ccc2;
  cursor: pointer;
  transition: background 0.15s;
}

.org-pay__item input::after {
  content: '';
  position: absolute;
  top: 3px;
  left: 3px;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: #fff;
  transition: transform 0.15s;
}

.org-pay__item input:checked {
  background: #1d6b3c;
}

.org-pay__item input:checked::after {
  transform: translateX(20px);
}

.org-pay__item input:focus-visible {
  outline: 2px solid #141414;
  outline-offset: 2px;
}

.org-pay__item input:disabled {
  opacity: 0.6;
}

.org-layout {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  gap: 16px;
  margin-bottom: 16px;
}

.org-card {
  padding: 18px 20px;
}

.org-card h2,
.org-form h3 {
  margin: 0;
  font-size: 1.05rem;
}

.org-facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  margin: 16px 0 0;
}

.org-facts dd {
  margin: 3px 0 0;
  font-weight: 600;
}

.org-form {
  display: grid;
  gap: 10px;
  margin-top: 14px;
}

.org-form label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 0.84rem;
  font-weight: 600;
}

.org-form input,
.org-form select {
  min-height: 40px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
}

.org-check {
  flex-direction: row !important;
  align-items: center;
}

.org-staff {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
}

.org-staff li {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #f6f7f1;
}

.org-staff span {
  display: block;
  color: #6d716a;
  font-size: 0.82rem;
}

.org-muted {
  margin: 12px 0 0;
  color: #6d716a;
}

.org-table-wrap {
  overflow: auto;
  margin-top: 12px;
}

.org-event-cards {
  display: none;
}

.org-table {
  width: 100%;
  border-collapse: collapse;
}

.org-table th,
.org-table td {
  padding: 10px 8px;
  border-bottom: 1px solid #eceee7;
  text-align: left;
  vertical-align: top;
}

.org-table a {
  color: #141414;
  font-weight: 700;
}

.org-table td div {
  color: #6d716a;
  font-size: 0.82rem;
}

.org-links {
  margin-top: 12px;
}

.org-links a {
  color: #141414;
  font-weight: 600;
}

.org-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.org-btn--small {
  min-height: 36px;
  padding: 0 12px;
  font-size: 0.84rem;
}

.org-btn--primary {
  background: var(--ink);
  color: #fff;
}

.org-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.org-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.org-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.org-status {
  display: inline-flex;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.org-status--on {
  background: #e3f6e9;
  color: #1d6b3c;
}

.org-status--off {
  background: #e8e9e4;
  color: #3d403a;
}

.org-alert {
  margin: 10px 0 0;
  padding: 12px 16px;
  border-radius: 14px;
}

.org-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.org-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
}

.org-empty {
  padding: 40px;
  text-align: center;
  color: #6d716a;
}

.is-spinning {
  animation: org-spin 0.8s linear infinite;
}

@keyframes org-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 980px) {
  .org-layout,
  .org-pay__list,
  .org-stats,
  .org-facts {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .org {
    padding: 18px 14px 36px;
  }

  .org-table-wrap {
    display: none;
  }

  .org-event-cards {
    display: grid;
    gap: 10px;
    margin-top: 12px;
  }

  .org-event-card {
    display: grid;
    gap: 4px;
    padding: 12px 14px;
    border: 1px solid #eceee7;
    border-radius: 14px;
    color: inherit;
    text-decoration: none;
  }

  .org-event-card strong {
    font-size: 0.95rem;
  }

  .org-event-card span {
    color: #6d716a;
    font-size: 0.82rem;
  }
}
</style>
