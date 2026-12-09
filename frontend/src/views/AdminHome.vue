<template>
  <OrganizersPage v-if="adminStore.isPlatformAdmin" />
  <AdminDashboard v-else />
</template>

<script setup lang="ts">
import { useAdminStore } from '../stores/adminStore';
import AdminDashboard from './AdminDashboard.vue';
import OrganizersPage from './OrganizersPage.vue';

const adminStore = useAdminStore();
</script>
