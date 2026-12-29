<template>
  <section class="users">
    <header class="users__header">
      <div>
        <h1>{{ isAdmin ? 'Пользователи и роли' : 'Мой профиль' }}</h1>
        <p v-if="isAdmin">Учётные записи платформы. Назначьте роль: администратор, менеджер, организатор или сотрудник на входе.</p>
        <p v-else>Смените пароль своей учётной записи.</p>
      </div>
      <div v-if="isAdmin" class="users__actions">
        <button type="button" class="users-btn users-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <button type="button" class="users-btn users-btn--primary" @click="showCreate = !showCreate">
          <i class="bi bi-plus-lg"></i>
          Новый пользователь
        </button>
      </div>
    </header>

    <form v-if="isAdmin && showCreate" class="users-form" @submit.prevent="createUser">
      <h2>Новый пользователь</h2>
      <div class="users-form__grid">
        <label>Логин *<input v-model="createForm.username" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" /></label>
        <label>Пароль *<input v-model="createForm.password" required minlength="8" maxlength="72" autocomplete="new-password" /></label>
        <label v-if="needsOrganizer(createForm.roles)">
          Организатор
          <select v-model="createForm.organizerId">
            <option :value="null">Выберите организатора</option>
            <option v-for="item in organizers" :key="item.id" :value="item.id">{{ item.name }}</option>
          </select>
        </label>
      </div>
      <fieldset class="users-roles">
        <legend>Роли</legend>
        <label v-for="role in roleOptions" :key="role.value">
          <input v-model="createForm.roles" type="checkbox" :value="role.value" />
          <span>
            <strong>{{ role.label }}</strong>
            <small>{{ role.hint }}</small>
          </span>
        </label>
      </fieldset>
      <div class="users-form__actions">
        <button class="users-btn users-btn--primary" :disabled="saving || createForm.roles.length === 0">Создать</button>
        <button type="button" class="users-btn users-btn--ghost" @click="showCreate = false">Отмена</button>
      </div>
      <p v-if="formError" class="users-alert users-alert--error">{{ formError }}</p>
      <p v-if="formSuccess" class="users-alert users-alert--success">{{ formSuccess }}</p>
    </form>

    <template v-if="isAdmin">
      <div class="users-toolbar">
        <div class="users-tabs" role="tablist" aria-label="Роль">
          <button
            v-for="option in filters"
            :key="option.value"
            type="button"
            role="tab"
            class="users-tabs__item"
            :class="{ 'is-active': roleFilter === option.value }"
            @click="roleFilter = option.value"
          >
            {{ option.label }}
            <span>{{ option.count }}</span>
          </button>
        </div>
        <label class="users-search">
          <i class="bi bi-search"></i>
          <input v-model="query" type="search" placeholder="Логин или организатор" aria-label="Поиск пользователей" />
        </label>
      </div>

      <p v-if="error" class="users-alert users-alert--error">{{ error }}</p>
      <div v-if="loading && users.length === 0" class="users-empty">Загружаем пользователей…</div>
      <div v-else-if="visible.length === 0" class="users-empty">
        <span class="users-empty__icon"><i class="bi bi-people"></i></span>
        <h2>{{ users.length ? 'Пользователи не найдены' : 'Пользователей пока нет' }}</h2>
        <p>Нажмите «Новый пользователь» и назначьте роль.</p>
      </div>

      <div v-else class="users-list">
        <article v-for="user in visible" :key="user.id" class="users-card">
          <div class="users-card__head">
            <span class="users-avatar">{{ user.username.charAt(0).toUpperCase() }}</span>
            <div>
              <h2>{{ user.username }}</h2>
              <p>
                <template v-if="user.organizerName">{{ user.organizerName }} · </template>
                Создан {{ formatDate(user.createdAt) }}
                · Telegram {{ user.telegramLinked ? 'привязан' : 'не привязан' }}
              </p>
            </div>
            <span class="users-status" :class="user.enabled ? 'users-status--on' : 'users-status--off'">
              {{ user.enabled ? 'Активен' : 'Отключён' }}
            </span>
          </div>
          <div class="users-card__roles">
            <span v-for="role in user.roles" :key="role">{{ roleLabel(role) }}</span>
          </div>
          <button type="button" class="users-btn users-btn--ghost users-btn--small" @click="startEdit(user)">
            {{ editingId === user.id ? 'Закрыть' : 'Роли и доступ' }}
          </button>

          <form v-if="editingId === user.id" class="users-form users-form--inline" @submit.prevent="saveUser(user)">
            <fieldset class="users-roles">
              <legend>Роли</legend>
              <label v-for="role in roleOptions" :key="role.value">
                <input v-model="editForm.roles" type="checkbox" :value="role.value" />
                <span>
                  <strong>{{ role.label }}</strong>
                  <small>{{ role.hint }}</small>
                </span>
              </label>
            </fieldset>
            <label v-if="needsOrganizer(editForm.roles)">
              Организатор
              <select v-model="editForm.organizerId">
                <option :value="null">Выберите организатора</option>
                <option v-for="item in organizers" :key="item.id" :value="item.id">{{ item.name }}</option>
              </select>
            </label>
            <label class="users-check">
              <input v-model="editForm.enabled" type="checkbox" />
              Вход разрешён
            </label>
            <label>Новый пароль<input v-model="editForm.password" maxlength="72" placeholder="Пусто — не менять" autocomplete="new-password" /></label>
            <div class="users-form__actions">
              <button class="users-btn users-btn--primary users-btn--small" :disabled="saving">Сохранить</button>
            </div>
            <p v-if="editError" class="users-alert users-alert--error">{{ editError }}</p>
            <p v-if="editSuccess" class="users-alert users-alert--success">{{ editSuccess }}</p>
          </form>
        </article>
      </div>
    </template>

    <form class="users-form users-password" @submit.prevent="savePassword">
      <h2>Смена пароля</h2>
      <p>Укажите текущий пароль и новый пароль не короче 8 символов.</p>
      <label>Текущий пароль<input v-model="passwordForm.currentPassword" type="password" required autocomplete="current-password" /></label>
      <label>Новый пароль<input v-model="passwordForm.newPassword" type="password" required minlength="8" autocomplete="new-password" /></label>
      <button class="users-btn users-btn--primary" :disabled="passwordSaving">Изменить пароль</button>
      <p v-if="passwordError" class="users-alert users-alert--error">{{ passwordError }}</p>
      <p v-if="passwordSuccess" class="users-alert users-alert--success">{{ passwordSuccess }}</p>
    </form>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  changePassword,
  createAdminUser,
  fetchAdminUsers,
  fetchOrganizers,
  updateAdminUser
} from '../services/api';
import { useAdminStore } from '../stores/adminStore';
import type { AdminRole, AdminUser, OrganizerSummary } from '../types';

const adminStore = useAdminStore();
const isAdmin = computed(() => adminStore.roles.includes('ROLE_ADMIN'));

const users = ref<AdminUser[]>([]);
const organizers = ref<OrganizerSummary[]>([]);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const query = ref('');
const roleFilter = ref<'ALL' | AdminRole>('ALL');
const showCreate = ref(false);
const formError = ref('');
const formSuccess = ref('');
const editingId = ref<string | null>(null);
const editError = ref('');
const editSuccess = ref('');
const passwordSaving = ref(false);
const passwordError = ref('');
const passwordSuccess = ref('');

const roleOptions: Array<{ value: AdminRole; label: string; hint: string }> = [
  { value: 'ADMIN', label: 'Администратор', hint: 'Все разделы платформы' },
  { value: 'MANAGER', label: 'Менеджер', hint: 'Мероприятия, заказы и схемы' },
  { value: 'ORGANIZER', label: 'Организатор', hint: 'Только свои мероприятия и продажи' },
  { value: 'CHECKIN', label: 'Сотрудник на входе', hint: 'Проверка билетов' }
];

const createForm = reactive({
  username: '',
  password: '',
  roles: ['MANAGER'] as AdminRole[],
  organizerId: null as number | null
});

const editForm = reactive({
  roles: [] as AdminRole[],
  enabled: true,
  organizerId: null as number | null,
  password: ''
});

const passwordForm = reactive({
  currentPassword: '',
  newPassword: ''
});

const filters = computed(() => [
  { value: 'ALL' as const, label: 'Все', count: users.value.length },
  ...roleOptions.map((role) => ({
    value: role.value,
    label: role.label,
    count: users.value.filter((user) => user.roles.includes(role.value)).length
  }))
]);

const visible = computed(() => {
  const value = query.value.trim().toLocaleLowerCase('ru-RU');
  return users.value.filter((user) => {
    if (roleFilter.value !== 'ALL' && !user.roles.includes(roleFilter.value)) return false;
    if (!value) return true;
    return [user.username, user.organizerName].filter(Boolean).some((part) => String(part).toLocaleLowerCase('ru-RU').includes(value));
  });
});

const roleLabel = (role: string) => roleOptions.find((item) => item.value === role)?.label || role;
const needsOrganizer = (roles: AdminRole[]) => roles.includes('ORGANIZER') || (roles.includes('CHECKIN') && !roles.includes('ADMIN') && !roles.includes('MANAGER'));

const formatDate = (value: string) =>
  new Date(value).toLocaleString('ru-RU', { day: '2-digit', month: '2-digit', year: 'numeric' });

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось выполнить запрос';
};

const load = async () => {
  if (!isAdmin.value) return;
  loading.value = true;
  error.value = '';
  try {
    const [userList, organizerList] = await Promise.all([fetchAdminUsers(), fetchOrganizers()]);
    users.value = userList;
    organizers.value = organizerList;
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const createUser = async () => {
  saving.value = true;
  formError.value = '';
  formSuccess.value = '';
  try {
    await createAdminUser({
      username: createForm.username.trim(),
      password: createForm.password,
      roles: createForm.roles,
      organizerId: needsOrganizer(createForm.roles) ? createForm.organizerId : null
    });
    formSuccess.value = `Пользователь ${createForm.username} создан.`;
    createForm.username = '';
    createForm.password = '';
    createForm.roles = ['MANAGER'];
    createForm.organizerId = null;
    await load();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

const startEdit = (user: AdminUser) => {
  editError.value = '';
  editSuccess.value = '';
  if (editingId.value === user.id) {
    editingId.value = null;
    return;
  }
  editingId.value = user.id;
  editForm.roles = [...user.roles];
  editForm.enabled = user.enabled;
  editForm.organizerId = user.organizerId || null;
  editForm.password = '';
};

const saveUser = async (user: AdminUser) => {
  saving.value = true;
  editError.value = '';
  editSuccess.value = '';
  try {
    const saved = await updateAdminUser(user.id, {
      roles: editForm.roles,
      enabled: editForm.enabled,
      organizerId: needsOrganizer(editForm.roles) ? editForm.organizerId : null,
      password: editForm.password.trim() || undefined
    });
    users.value = users.value.map((item) => (item.id === saved.id ? saved : item));
    editForm.password = '';
    editSuccess.value = 'Роли и доступ сохранены.';
  } catch (err) {
    editError.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

const savePassword = async () => {
  passwordSaving.value = true;
  passwordError.value = '';
  passwordSuccess.value = '';
  try {
    await changePassword({ ...passwordForm });
    passwordSuccess.value = 'Пароль изменён.';
    passwordForm.currentPassword = '';
    passwordForm.newPassword = '';
  } catch (err) {
    passwordError.value = messageOf(err);
  } finally {
    passwordSaving.value = false;
  }
};

onMounted(load);
</script>

<style scoped>
.users {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.users__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}

.users__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
}

.users__header p {
  max-width: 680px;
  margin: 0;
  color: #6d716a;
}

.users__actions,
.users-form__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.users-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  width: fit-content;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  color: #141414;
  font-weight: 600;
  cursor: pointer;
}

.users-btn--small {
  min-height: 36px;
  padding: 0 12px;
}

.users-btn--primary {
  background: var(--ink);
  color: #fff;
}

.users-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.users-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.users-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.users-form,
.users-card,
.users-empty {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.users-form {
  display: grid;
  gap: 12px;
  margin-bottom: 18px;
  padding: 20px 22px;
}

.users-form h2 {
  margin: 0;
  font-size: 1.1rem;
}

.users-form__grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.users-form label,
.users-search {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 0.84rem;
  font-weight: 600;
}

.users-form input,
.users-form select,
.users-search input {
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
}

.users-roles {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  margin: 0;
  padding: 0;
  border: 0;
}

.users-roles legend {
  margin-bottom: 8px;
  font-weight: 700;
}

.users-roles label {
  flex-direction: row;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 12px;
  border: 1px solid #e5e6e0;
  border-radius: 12px;
}

.users-roles small {
  display: block;
  color: #6d716a;
  font-weight: 400;
}

.users-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  justify-content: space-between;
  margin-bottom: 16px;
}

.users-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #fff;
}

.users-tabs__item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 36px;
  padding: 0 12px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  font-weight: 600;
}

.users-tabs__item span {
  min-width: 22px;
  padding: 0 6px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.76rem;
}

.users-tabs__item.is-active {
  background: #0b0b0b;
  color: #fff;
}

.users-tabs__item.is-active span {
  background: #dbff06;
  color: #000;
}

.users-search {
  position: relative;
  min-width: 240px;
}

.users-search i {
  position: absolute;
  left: 12px;
  bottom: 12px;
  color: #8a8e85;
}

.users-search input {
  padding-left: 34px;
}

.users-list {
  display: grid;
  gap: 12px;
}

.users-card {
  display: grid;
  gap: 12px;
  padding: 16px 18px;
}

.users-card__head {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 12px;
  align-items: center;
}

.users-card h2 {
  margin: 0;
  font-size: 1.05rem;
}

.users-card p {
  margin: 2px 0 0;
  color: #6d716a;
  font-size: 0.84rem;
}

.users-avatar {
  width: 42px;
  height: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: #0b0b0b;
  color: #dbff06;
  font-weight: 700;
}

.users-card__roles {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.users-card__roles span {
  padding: 4px 10px;
  border-radius: 999px;
  background: #f6f7f1;
  font-size: 0.8rem;
  font-weight: 600;
}

.users-status {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.users-status--on {
  background: #e3f6e9;
  color: #1d6b3c;
}

.users-status--off {
  background: #e8e9e4;
}

.users-check {
  flex-direction: row !important;
  align-items: center;
}

.users-password {
  margin-top: 22px;
  max-width: 520px;
}

.users-password p {
  margin: 0;
  color: #6d716a;
}

.users-alert {
  margin: 0;
  padding: 12px 16px;
  border-radius: 14px;
}

.users-alert--error {
  background: #fff4f3;
  color: #9f231b;
}

.users-alert--success {
  background: #f7fbd9;
}

.users-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px 20px;
  text-align: center;
}

.users-empty__icon {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: #0b0b0b;
  color: #dbff06;
}

.is-spinning {
  animation: users-spin 0.8s linear infinite;
}

@keyframes users-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 800px) {
  .users-form__grid,
  .users-roles {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .users {
    padding: 18px 14px 36px;
  }
}
</style>
