import { computed, ref } from 'vue';

const STORAGE_KEY = 'ticketing-organizer-preview';

export interface OrganizerPreview {
  id: number;
  name: string;
  eventIds: number[];
}

const readStored = (): OrganizerPreview | null => {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const data = JSON.parse(raw) as OrganizerPreview;
    if (!data || typeof data.id !== 'number' || typeof data.name !== 'string') return null;
    return {
      id: data.id,
      name: data.name,
      eventIds: Array.isArray(data.eventIds) ? data.eventIds.map(Number).filter((id) => Number.isFinite(id)) : []
    };
  } catch {
    return null;
  }
};

const preview = ref<OrganizerPreview | null>(readStored());

export const organizerPreview = computed(() => preview.value);

export const startOrganizerPreview = (next: OrganizerPreview) => {
  preview.value = next;
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next));
};

export const stopOrganizerPreview = () => {
  preview.value = null;
  sessionStorage.removeItem(STORAGE_KEY);
};

export const previewHasEvent = (eventId: number | null | undefined) => {
  if (!preview.value) return true;
  if (eventId == null) return false;
  return preview.value.eventIds.includes(eventId);
};

export const rememberPreviewEvent = (eventId: number) => {
  if (!preview.value || !Number.isFinite(eventId)) return;
  if (preview.value.eventIds.includes(eventId)) return;
  startOrganizerPreview({
    ...preview.value,
    eventIds: [...preview.value.eventIds, eventId]
  });
};
