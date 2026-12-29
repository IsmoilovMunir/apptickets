<template>
  <AdminDashboard v-if="!adminStore.token" />
  <AdminOverviewPage v-else />
</template>

<script setup lang="ts">
import { onMounted } from 'vue';
import { useRouter } from 'vue-router';
import { useAdminStore } from '../stores/adminStore';
import AdminDashboard from './AdminDashboard.vue';
import AdminOverviewPage from './AdminOverviewPage.vue';

const adminStore = useAdminStore();
const router = useRouter();
const checkinOnly = adminStore.roles.includes('ROLE_CHECKIN')
  && !adminStore.roles.some((role) => ['ROLE_ADMIN', 'ROLE_MANAGER', 'ROLE_ORGANIZER'].includes(role));

onMounted(() => {
  if (adminStore.token && checkinOnly) {
    router.replace('/checkin');
  }
});
</script>
