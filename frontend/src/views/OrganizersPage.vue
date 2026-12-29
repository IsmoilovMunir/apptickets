<template>
  <section class="people">
    <header class="people__header">
      <div>
        <h1>Организаторы</h1>
        <p>Регистрация организаторов, контакты, доступ в кабинет, мероприятия и продажи. Мероприятия организатор создаёт сам после входа.</p>
      </div>
      <div class="people__actions">
        <button type="button" class="people-btn people-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <button type="button" class="people-btn people-btn--primary" @click="showCreate = !showCreate">
          <i class="bi bi-plus-lg"></i>
          Новый организатор
        </button>
      </div>
    </header>

    <form v-if="showCreate" class="people-form" @submit.prevent="submit">
      <h2>Новый организатор</h2>
      <div class="people-form__grid">
        <label>
          Название *
          <input v-model="form.name" required maxlength="255" placeholder="Ресторан «Асаки»" />
        </label>
        <label>
          Логин *
          <input v-model="form.username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" autocomplete="off" />
        </label>
        <label>
          Пароль *
          <input v-model="form.password" type="text" required minlength="8" maxlength="72" autocomplete="new-password" />
        </label>
        <label>
          Контакт
          <input v-model="form.contactName" maxlength="255" />
        </label>
        <label>
          Телефон
          <input v-model="form.phone" maxlength="64" />
        </label>
        <label>
          Email
          <input v-model="form.email" type="email" maxlength="255" />
        </label>
      </div>
      <p class="people-form__hint">Передайте логин и пароль организатору. Он входит на эту же страницу /admin.</p>
      <div class="people-form__actions">
        <button class="people-btn people-btn--primary" :disabled="saving">
          <span v-if="saving" class="spinner-border spinner-border-sm"></span>
          Зарегистрировать
        </button>
        <button type="button" class="people-btn people-btn--ghost" @click="showCreate = false">Отмена</button>
      </div>
      <p v-if="formError" class="people-alert people-alert--error">{{ formError }}</p>
      <p v-if="formSuccess" class="people-alert people-alert--success">{{ formSuccess }}</p>
    </form>

    <div class="people-toolbar">
      <div class="people-tabs" role="tablist" aria-label="Доступ организатора">
        <button
          v-for="option in filters"
          :key="option.value"
          type="button"
          role="tab"
          class="people-tabs__item"
          :class="{ 'is-active': accessFilter === option.value }"
          :aria-selected="accessFilter === option.value"
          @click="accessFilter = option.value"
        >
          {{ option.label }}
          <span>{{ option.count }}</span>
        </button>
      </div>
      <label class="people-search">
        <i class="bi bi-search"></i>
        <input v-model="query" type="search" placeholder="Название, логин, телефон или email" aria-label="Поиск организаторов" />
        <button v-if="query" type="button" aria-label="Очистить поиск" @click="query = ''">
          <i class="bi bi-x"></i>
        </button>
      </label>
    </div>

    <div v-if="error" class="people-alert people-alert--error">{{ error }}</div>

    <div v-if="loading && organizers.length === 0" class="people-empty">Загружаем организаторов…</div>
    <div v-else-if="visible.length === 0" class="people-empty">
      <span class="people-empty__icon"><i class="bi bi-buildings"></i></span>
      <h2>{{ organizers.length ? 'Организаторы не найдены' : 'Организаторов пока нет' }}</h2>
      <p v-if="organizers.length">Измените поиск или фильтр доступа.</p>
      <p v-else>Нажмите «Новый организатор», укажите название, логин и пароль и передайте доступ организатору.</p>
    </div>

    <div v-else class="people-grid">
      <article v-for="item in visible" :key="item.id" class="people-card">
        <div class="people-card__head">
          <span class="people-avatar">{{ initial(item.name) }}</span>
          <div>
            <h2>
              <RouterLink :to="`/admin/organizers/${item.id}`">{{ item.name }}</RouterLink>
            </h2>
            <p>{{ item.username || 'Логин не создан' }}</p>
          </div>
          <span class="people-status" :class="item.enabled ? 'people-status--on' : 'people-status--off'">
            {{ item.enabled ? 'Вход разрешён' : 'Вход отключён' }}
          </span>
        </div>
        <p class="people-card__contacts">
          <span v-if="item.contactName">{{ item.contactName }}</span>
          <span v-if="item.phone">{{ item.phone }}</span>
          <span v-if="item.email">{{ item.email }}</span>
          <span v-if="!item.contactName && !item.phone && !item.email">Контакты не указаны</span>
        </p>
        <dl class="people-stats">
          <div>
            <dt>Мероприятия</dt>
            <dd>{{ item.eventsCount }}</dd>
          </div>
          <div>
            <dt>Билеты</dt>
            <dd>{{ item.ticketsSold }}</dd>
          </div>
          <div>
            <dt>Выручка</dt>
            <dd>{{ money(item.revenueCents) }}</dd>
          </div>
        </dl>
        <p class="people-card__staff">Сотрудников: {{ item.staff?.length || (item.username ? 1 : 0) }}</p>
        <div class="people-card__actions">
          <RouterLink class="people-btn people-btn--primary people-btn--small" :to="`/admin/organizers/${item.id}`">
            Открыть карточку
          </RouterLink>
          <button type="button" class="people-btn people-btn--ghost people-btn--small" @click="openCabinet(item)">
            Кабинет организатора
          </button>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import { createOrganizer, fetchOrganizer, fetchOrganizers } from '../services/api';
import type { OrganizerSummary } from '../types';
import { startOrganizerPreview } from '../utils/organizerPreview';

const router = useRouter();
const organizers = ref<OrganizerSummary[]>([]);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const formError = ref('');
const formSuccess = ref('');
const showCreate = ref(false);
const query = ref('');
const accessFilter = ref<'all' | 'on' | 'off'>('all');

const form = reactive({
  name: '',
  username: '',
  password: '',
  contactName: '',
  phone: '',
  email: ''
});

const filters = computed(() => [
  { value: 'all' as const, label: 'Все', count: organizers.value.length },
  { value: 'on' as const, label: 'Вход разрешён', count: organizers.value.filter((item) => item.enabled).length },
  { value: 'off' as const, label: 'Вход отключён', count: organizers.value.filter((item) => !item.enabled).length }
]);

const visible = computed(() => {
  const value = query.value.trim().toLocaleLowerCase('ru-RU');
  return organizers.value.filter((item) => {
    if (accessFilter.value === 'on' && !item.enabled) return false;
    if (accessFilter.value === 'off' && item.enabled) return false;
    if (!value) return true;
    return [item.name, item.username, item.contactName, item.phone, item.email]
      .filter(Boolean)
      .some((part) => String(part).toLocaleLowerCase('ru-RU').includes(value));
  });
});

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const initial = (name: string) => name.trim().charAt(0).toUpperCase() || 'О';

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось выполнить запрос';
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    organizers.value = await fetchOrganizers();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const submit = async () => {
  saving.value = true;
  formError.value = '';
  formSuccess.value = '';
  try {
    const created = await createOrganizer({ ...form });
    formSuccess.value = `Организатор «${created.name}» создан. Логин: ${form.username}`;
    form.name = '';
    form.username = '';
    form.password = '';
    form.contactName = '';
    form.phone = '';
    form.email = '';
    await load();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

const openCabinet = async (item: OrganizerSummary) => {
  try {
    const detail = item.events?.length ? item : await fetchOrganizer(item.id);
    startOrganizerPreview({
      id: item.id,
      name: item.name,
      eventIds: (detail.events || []).map((event) => event.id)
    });
    await router.push('/admin/concerts');
  } catch (err) {
    error.value = messageOf(err);
  }
};

onMounted(load);
</script>

<style scoped>
.people {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.people__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}

.people__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
  font-weight: 700;
}

.people__header p {
  max-width: 680px;
  margin: 0;
  color: #6d716a;
}

.people__actions,
.people-form__actions,
.people-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.people-btn {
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

.people-btn--small {
  min-height: 36px;
  padding: 0 12px;
  font-size: 0.84rem;
}

.people-btn--primary {
  background: var(--ink);
  color: #fff;
}

.people-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.people-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.people-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.people-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.people-form {
  margin-bottom: 18px;
  padding: 20px 22px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.people-form h2 {
  margin: 0 0 14px;
  font-size: 1.1rem;
}

.people-form__grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.people-form label,
.people-search {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 0.84rem;
  font-weight: 600;
}

.people-form input,
.people-search input {
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
  outline: none;
}

.people-form input:focus,
.people-search input:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.people-form__hint {
  margin: 12px 0;
  color: #6d716a;
  font-size: 0.86rem;
}

.people-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.people-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #fff;
}

.people-tabs__item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 36px;
  padding: 0 13px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #555952;
  font-weight: 600;
}

.people-tabs__item span {
  min-width: 22px;
  padding: 0 6px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.76rem;
}

.people-tabs__item.is-active {
  background: var(--ink);
  color: #fff;
}

.people-tabs__item.is-active span {
  background: var(--lime);
  color: #000;
}

.people-search {
  position: relative;
  flex: 1 1 260px;
  max-width: 380px;
  margin-left: auto;
}

.people-search > i {
  position: absolute;
  left: 13px;
  bottom: 12px;
  color: #8a8e85;
}

.people-search input {
  width: 100%;
  padding-left: 36px;
  padding-right: 36px;
}

.people-search input::-webkit-search-cancel-button {
  display: none;
}

.people-search button {
  position: absolute;
  right: 8px;
  bottom: 8px;
  border: 0;
  background: transparent;
  font-size: 1.1rem;
}

.people-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
}

.people-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.people-card__head {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 12px;
  align-items: start;
}

.people-card h2 {
  margin: 0;
  font-size: 1.08rem;
}

.people-card h2 a {
  color: inherit;
  text-decoration: none;
}

.people-card__head p,
.people-card__contacts,
.people-card__staff {
  margin: 0;
  color: #6d716a;
  font-size: 0.86rem;
}

.people-card__contacts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
}

.people-avatar {
  width: 44px;
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: var(--ink);
  color: var(--lime);
  font-weight: 700;
}

.people-status {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
  white-space: nowrap;
}

.people-status--on {
  background: #e3f6e9;
  color: #1d6b3c;
}

.people-status--off {
  background: #e8e9e4;
  color: #3d403a;
}

.people-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin: 0;
}

.people-stats div {
  padding: 8px 10px;
  border-radius: 12px;
  background: #f6f7f1;
}

.people-stats dt {
  color: #74786f;
  font-size: 0.72rem;
  font-weight: 600;
}

.people-stats dd {
  margin: 2px 0 0;
  font-weight: 700;
}

.people-alert {
  margin: 0 0 14px;
  padding: 12px 16px;
  border-radius: 14px;
}

.people-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.people-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.people-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 48px 20px;
  border: 1px dashed #d8dad2;
  border-radius: 18px;
  background: #fff;
  text-align: center;
}

.people-empty__icon {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.4rem;
}

.people-empty h2 {
  margin: 6px 0 0;
  font-size: 1.15rem;
}

.people-empty p {
  max-width: 460px;
  margin: 0;
  color: #6d716a;
}

.is-spinning {
  animation: people-spin 0.8s linear infinite;
}

@keyframes people-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 900px) {
  .people-form__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .people {
    padding: 18px 14px 36px;
  }

  .people__header {
    flex-direction: column;
    align-items: flex-start;
  }

  .people-search {
    max-width: none;
  }

  .people-card__head {
    grid-template-columns: auto 1fr;
  }

  .people-status {
    grid-column: 1 / -1;
    width: fit-content;
  }
}
</style>
