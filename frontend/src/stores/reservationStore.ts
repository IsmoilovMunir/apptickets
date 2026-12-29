import { defineStore } from 'pinia';
import type { ReservationResponse, Seat } from '../types';
import { createReservation } from '../services/api';
import { useSeatStore } from './seatStore';
import { useSelectionHoldStore } from './selectionHoldStore';
import { isCompleteRussianPhone, isEmail, normalizeRussianPhone } from '../utils/contact';

export const useReservationStore = defineStore('reservations', {
  state: () => ({
    lastReservation: null as ReservationResponse | null,
    loading: false,
    error: '' as string | null,
    successMessage: null as string | null,
    contact: {
      name: '',
      phone: '',
      email: ''
    },
    consentToProcessing: false,
    promoCode: ''
  }),
  getters: {
    contactReady(state): boolean {
      return state.contact.name.trim().length > 0
        && isCompleteRussianPhone(state.contact.phone)
        && isEmail(state.contact.email);
    }
  },
  actions: {
    async submitReservation(concertId: number, consentToProcessing: boolean = false) {
      const seatStore = useSeatStore();
      const selectionHoldStore = useSelectionHoldStore();
      this.error = null;
      this.successMessage = null;
      if (seatStore.selected.size === 0 && seatStore.danceFloorQuantity === 0) {
        this.error = 'Выберите места';
        return;
      }
      if (!this.contact.name.trim()) {
        this.error = 'Укажите имя';
        return;
      }
      if (!isCompleteRussianPhone(this.contact.phone)) {
        this.error = 'Телефон должен быть российским: +7 и 10 цифр';
        return;
      }
      if (!isEmail(this.contact.email)) {
        this.error = 'Укажите почту в формате name@mail.ru';
        return;
      }
      if (!consentToProcessing) {
        this.error = 'Необходимо дать согласие на обработку персональных данных';
        return;
      }

      this.loading = true;
      try {
        await selectionHoldStore.waitForSync();
        // Получаем все выбранные seatIds плюс места танцпола
        let allSeatIds = Array.from(seatStore.selected.values());

        // Автоматически резервируем места танцпола
        if (seatStore.danceFloorQuantity > 0) {
          const heldDanceFloorIds = selectionHoldStore.danceFloorSeatIds;
          if (heldDanceFloorIds.length >= seatStore.danceFloorQuantity) {
            allSeatIds = allSeatIds.concat(heldDanceFloorIds.slice(0, seatStore.danceFloorQuantity));
          } else {
            const availableDanceFloorSeats = seatStore.seats.filter((seat: Seat) => seat.tableNumber === 0 && seat.status === 'AVAILABLE');
            const danceFloorSeatsToReserve = availableDanceFloorSeats.slice(0, seatStore.danceFloorQuantity);
            allSeatIds = allSeatIds.concat(danceFloorSeatsToReserve.map((seat: Seat) => seat.id));
          }
        }

        if (selectionHoldStore.expiredMessage && selectionHoldStore.seatIds.length + selectionHoldStore.danceFloorSeatIds.length === 0) {
          this.error = selectionHoldStore.expiredMessage;
          return;
        }

        this.lastReservation = await createReservation({
          concertId,
          sessionId: seatStore.sessionId,
          seatIds: allSeatIds,
          buyerName: this.contact.name.trim(),
          buyerPhone: normalizeRussianPhone(this.contact.phone),
          buyerEmail: this.contact.email.trim(),
          holdToken: selectionHoldStore.holdToken,
          promoCode: this.promoCode.trim() || null
        });
        selectionHoldStore.forgetAfterReservation(concertId);
        seatStore.applyReservationHold(this.lastReservation);
        seatStore.clearSelection();
        // Очищаем выбор танцпола после успешного бронирования
        seatStore.setDanceFloorQuantity(0);
        this.successMessage = 'ok';
      } catch (error: unknown) {
        const axiosError = error as { response?: { data?: { message?: string }; status?: number } };
        const apiMessage = axiosError.response?.data?.message;
        if (apiMessage) {
          this.error = apiMessage.startsWith('Seat already sold') || apiMessage.startsWith('Seats already held')
            ? 'Выбранные места уже заняты. Обновите схему и выберите другие.'
            : apiMessage.startsWith('Not enough available seats')
              ? 'Недостаточно свободных мест в выбранной категории. Обновите схему.'
              : apiMessage;
        } else {
          this.error = 'Не удалось создать бронь';
        }
        this.successMessage = null;
        if (axiosError.response?.status === 409) {
          seatStore.loadSeats();
        }
        throw error;
      } finally {
        this.loading = false;
      }
    }
  }
});

