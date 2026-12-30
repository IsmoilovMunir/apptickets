<template>
  <div class="gate">
    <header class="gate__header">
      <RouterLink to="/checkin" class="gate__brand">
        <img :src="logoImg" alt="App Ticket" />
        <span>Вход на мероприятие</span>
      </RouterLink>
      <div class="gate__actions">
        <RouterLink v-if="canOpenAdmin" to="/admin" class="gate__link">Кабинет</RouterLink>
        <button v-if="isAuthenticated" type="button" class="gate__link" @click="signOut">Выйти</button>
      </div>
    </header>

    <main class="gate__main">
      <section v-if="!isAuthenticated" class="gate-login">
        <div class="gate-login__card">
          <p class="gate-login__kicker">Проверка билетов</p>
          <h1>Вход для сотрудников</h1>
          <p class="gate-login__lead">{{ loginSubtitle }}</p>

          <form v-if="loginStep === 'credentials'" class="gate-login__form" @submit.prevent="handleLogin">
            <label>
              Логин
              <input v-model="username" required autocomplete="username" autocapitalize="none" autocorrect="off" spellcheck="false" placeholder="Введите логин" />
            </label>
            <label>
              Пароль
              <input v-model="password" type="password" required autocomplete="current-password" placeholder="Введите пароль" />
            </label>
            <button class="gate-btn" :disabled="loginBusy">{{ loginBusy ? 'Проверяем…' : 'Войти' }}</button>
          </form>

          <div v-else-if="loginStep === 'telegram'" class="gate-login__form">
            <p>Откройте бота и нажмите Start. После привязки код придёт в Telegram.</p>
            <a v-if="loginChallenge?.telegramLink" class="gate-btn" :href="loginChallenge.telegramLink" target="_blank" rel="noopener">
              Открыть Telegram-бота
            </a>
            <p class="gate-login__wait">Ждём подтверждение в Telegram…</p>
            <button type="button" class="gate-btn gate-btn--ghost" @click="resetLogin">Назад</button>
          </div>

          <form v-else class="gate-login__form" @submit.prevent="handleVerifyCode">
            <p>{{ loginCodeHint }}</p>
            <label>
              Код из Telegram
              <input v-model="loginCode" required inputmode="numeric" autocomplete="one-time-code" maxlength="6" placeholder="000000" />
            </label>
            <button class="gate-btn" :disabled="loginBusy">{{ loginBusy ? 'Проверяем…' : 'Подтвердить' }}</button>
            <button type="button" class="gate-btn gate-btn--ghost" :disabled="loginBusy" @click="handleResendCode">Отправить код ещё раз</button>
          </form>

          <p v-if="loginError" class="gate-login__error">{{ loginError }}</p>
        </div>
      </section>
      <RouterView v-else />
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { RouterLink, RouterView, useRouter } from 'vue-router';
import { useAdminStore } from '../stores/adminStore';
import {
  fetchLoginChallenge,
  resendLoginCode,
  verifyLoginCode,
  type LoginChallenge
} from '../services/api';
import logoImg from '@/assets/logo.svg';

const adminStore = useAdminStore();
const router = useRouter();
const isAuthenticated = computed(() => !!adminStore.token);
const canOpenAdmin = computed(() =>
  adminStore.roles.some((role) => ['ROLE_ADMIN', 'ROLE_MANAGER', 'ROLE_ORGANIZER'].includes(role))
);

const username = ref('');
const password = ref('');
const loginStep = ref<'credentials' | 'telegram' | 'code'>('credentials');
const loginChallenge = ref<LoginChallenge | null>(null);
const loginCode = ref('');
const loginBusy = ref(false);
const loginError = ref('');
let loginPollTimer: number | null = null;

const loginSubtitle = computed(() => {
  if (loginStep.value === 'telegram') return 'Привяжите Telegram, чтобы получить код входа';
  if (loginStep.value === 'code') return 'Введите код из Telegram';
  return 'Войдите, чтобы открыть сводку и сканер';
});
const loginCodeHint = computed(() =>
  loginChallenge.value?.codeSent
    ? 'Код из 6 цифр отправлен в ваш Telegram. Он действует 5 минут.'
    : 'Telegram привязан. Если код не пришёл, отправьте его ещё раз.'
);

const loginMessage = (error: unknown, fallback: string) => {
  const data = (error as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || fallback;
};

const stopLoginPoll = () => {
  if (loginPollTimer != null) {
    window.clearInterval(loginPollTimer);
    loginPollTimer = null;
  }
};

const resetLogin = () => {
  stopLoginPoll();
  loginStep.value = 'credentials';
  loginChallenge.value = null;
  loginCode.value = '';
  loginBusy.value = false;
  loginError.value = '';
  password.value = '';
};

const applyLoginChallenge = (challenge: LoginChallenge) => {
  loginChallenge.value = challenge;
  if (challenge.telegramLinked || challenge.codeSent || challenge.status === 'CODE_REQUIRED') {
    stopLoginPoll();
    loginStep.value = 'code';
    return;
  }
  loginStep.value = 'telegram';
  stopLoginPoll();
  loginPollTimer = window.setInterval(async () => {
    if (!loginChallenge.value?.challengeId) return;
    try {
      applyLoginChallenge(await fetchLoginChallenge(loginChallenge.value.challengeId));
    } catch (error) {
      stopLoginPoll();
      loginError.value = loginMessage(error, 'Время входа истекло. Введите логин и пароль снова');
      loginStep.value = 'credentials';
    }
  }, 2000);
};

const handleLogin = async () => {
  loginBusy.value = true;
  loginError.value = '';
  try {
    const result = await adminStore.signIn(username.value, password.value);
    if (result.done) {
      resetLogin();
      return;
    }
    if (!result.challenge?.challengeId) {
      loginError.value = 'Не удалось начать вход';
      return;
    }
    applyLoginChallenge(result.challenge as LoginChallenge);
  } catch (error) {
    const status = (error as { response?: { status?: number } })?.response?.status;
    loginError.value = status === 401 || status === 403
      ? 'Неверный логин или пароль'
      : loginMessage(error, adminStore.error || 'Не удалось войти');
  } finally {
    loginBusy.value = false;
  }
};

const handleVerifyCode = async () => {
  if (!loginChallenge.value?.challengeId) return;
  loginBusy.value = true;
  loginError.value = '';
  try {
    const result = await verifyLoginCode(loginChallenge.value.challengeId, String(loginCode.value ?? '').trim());
    adminStore.completeLogin(result.accessToken);
    resetLogin();
  } catch (error) {
    loginError.value = loginMessage(error, 'Неверный код');
  } finally {
    loginBusy.value = false;
  }
};

const handleResendCode = async () => {
  if (!loginChallenge.value?.challengeId) return;
  loginBusy.value = true;
  loginError.value = '';
  try {
    applyLoginChallenge(await resendLoginCode(loginChallenge.value.challengeId));
  } catch (error) {
    loginError.value = loginMessage(error, 'Не удалось отправить код');
  } finally {
    loginBusy.value = false;
  }
};

const signOut = async () => {
  adminStore.signOut();
  await router.push('/checkin');
};

onMounted(() => {
  document.title = 'Вход на мероприятие';
  adminStore.ensureSession();
});

onUnmounted(() => {
  stopLoginPoll();
});
</script>

<style scoped>
.gate {
  min-height: 100vh;
  background:
    radial-gradient(circle at top left, rgba(219, 255, 6, 0.16), transparent 28%),
    #10110f;
  color: #f4f5ef;
}

.gate__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 18px 24px;
}

.gate__brand {
  display: flex;
  align-items: center;
  gap: 12px;
  color: inherit;
  text-decoration: none;
  font-weight: 700;
}

.gate__brand img {
  height: 36px;
}

.gate__actions {
  display: flex;
  gap: 10px;
}

.gate__link {
  border: 0;
  background: transparent;
  color: #d7d9cf;
  text-decoration: none;
  font-weight: 600;
}

.gate__main {
  padding: 8px 24px 40px;
}

.gate-login {
  display: flex;
  justify-content: center;
  padding-top: 48px;
}

.gate-login__card {
  width: min(440px, 100%);
  padding: 28px;
  border-radius: 24px;
  background: #181a16;
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.28);
}

.gate-login__kicker {
  margin: 0 0 8px;
  color: #dbff06;
  font-weight: 700;
}

.gate-login h1 {
  margin: 0 0 8px;
  font-size: 1.7rem;
}

.gate-login__lead,
.gate-login__wait,
.gate-login__form p {
  color: #b7baaf;
}

.gate-login__form {
  display: grid;
  gap: 14px;
  margin-top: 22px;
}

.gate-login__form label {
  display: grid;
  gap: 6px;
  font-weight: 600;
}

.gate-login__form input {
  min-height: 48px;
  padding: 0 14px;
  border: 1px solid #2c2f28;
  border-radius: 14px;
  background: #10110f;
  color: #fff;
}

.gate-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 48px;
  padding: 0 16px;
  border: 0;
  border-radius: 14px;
  background: #dbff06;
  color: #111;
  font-weight: 800;
  text-decoration: none;
}

.gate-btn--ghost {
  background: transparent;
  color: #f4f5ef;
  border: 1px solid #34382f;
}

.gate-login__error {
  margin: 16px 0 0;
  color: #ffb4b4;
}

@media (max-width: 767px) {
  .gate__header {
    gap: 10px;
    padding: max(12px, env(safe-area-inset-top)) 16px 12px;
  }

  .gate__brand {
    min-width: 0;
    gap: 8px;
  }

  .gate__brand img {
    height: 30px;
  }

  .gate__brand span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 0.95rem;
  }

  .gate__actions {
    flex-shrink: 0;
  }

  .gate__link {
    min-height: 44px;
    display: inline-flex;
    align-items: center;
  }

  .gate__main {
    padding: 4px 16px calc(20px + env(safe-area-inset-bottom));
  }

  .gate-login {
    padding-top: 16px;
  }

  .gate-login__card {
    padding: 20px 16px;
    border-radius: 20px;
  }

  .gate-login h1 {
    font-size: 1.4rem;
  }

  .gate-login__form input {
    font-size: 16px;
  }
}
</style>
