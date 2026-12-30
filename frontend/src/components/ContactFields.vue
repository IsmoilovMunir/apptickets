<template>
  <div class="contact-form-block" :class="compact ? 'mb-2' : 'mb-3'">
    <component :is="compact ? 'h4' : 'h5'" class="h6" :class="compact ? 'mb-2' : 'mb-3'">
      Контактная информация
    </component>
    <div :class="compact ? 'mb-2' : 'mb-3'">
      <label class="form-label" :class="{ 'small text-uppercase text-body-secondary mb-1': compact }">Имя *</label>
      <input
        v-model="name"
        class="form-control"
        :class="{ 'form-control-sm': compact }"
        placeholder="Имя и фамилия"
        autocomplete="name"
        maxlength="255"
        required
        @change="syncName"
      />
    </div>
    <div :class="compact ? 'mb-2' : 'mb-3'">
      <label class="form-label" :class="{ 'small text-uppercase text-body-secondary mb-1': compact }">Телефон *</label>
      <input
        :value="phone"
        class="form-control"
        :class="{ 'form-control-sm': compact, 'is-invalid': phoneInvalid }"
        type="tel"
        inputmode="tel"
        autocomplete="tel"
        placeholder="+7 (900) 123-45-67"
        maxlength="18"
        required
        @focus="onPhoneFocus"
        @input="onPhoneInput"
        @change="onPhoneInput"
        @blur="onPhoneBlur"
      />
      <small v-if="phoneInvalid" class="text-danger">Номер: +7 и ещё 10 цифр, например +7 (900) 123-45-67</small>
      <small v-else class="text-body-secondary">Российский номер, не больше 10 цифр после +7</small>
    </div>
    <div :class="compact ? 'mb-2' : 'mb-3'">
      <label class="form-label" :class="{ 'small text-uppercase text-body-secondary mb-1': compact }">Email *</label>
      <input
        v-model="email"
        class="form-control"
        :class="{ 'form-control-sm': compact, 'is-invalid': emailInvalid }"
        type="email"
        autocomplete="email"
        autocapitalize="none"
        autocorrect="off"
        spellcheck="false"
        placeholder="name@mail.ru"
        maxlength="255"
        required
        @change="syncEmail"
        @blur="emailTouched = true"
      />
      <small v-if="emailInvalid" class="text-danger">Почта в формате name@mail.ru</small>
      <small v-else class="text-body-secondary">Билеты будут отправлены на эту почту</small>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { formatRussianPhone, isCompleteRussianPhone, isEmail } from '../utils/contact';

defineProps<{
  compact?: boolean;
}>();

const name = defineModel<string>('name', { required: true });
const phone = defineModel<string>('phone', { required: true });
const email = defineModel<string>('email', { required: true });

const phoneTouched = ref(false);
const emailTouched = ref(false);
const phoneInvalid = computed(() => phoneTouched.value && !isCompleteRussianPhone(phone.value));
const emailInvalid = computed(() => emailTouched.value && !isEmail(email.value));

const onPhoneFocus = () => {
  if (!phone.value.trim()) {
    phone.value = '+7';
  }
};

const onPhoneInput = (event: Event) => {
  const target = event.target as HTMLInputElement;
  const formatted = formatRussianPhone(target.value);
  phone.value = formatted;
  target.value = formatted;
};

const onPhoneBlur = (event: Event) => {
  onPhoneInput(event);
  phoneTouched.value = true;
};

const syncName = (event: Event) => {
  name.value = (event.target as HTMLInputElement).value;
};

const syncEmail = (event: Event) => {
  email.value = (event.target as HTMLInputElement).value;
};
</script>
