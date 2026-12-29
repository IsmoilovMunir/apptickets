import axios from 'axios';
import { fetchAllConcerts, fetchHallSchemes, fetchVenue, fetchVenues } from './api';
import type { Concert, Venue, VenueDetail } from '../types';
import type { HallScheme } from './api';
import { venueAddress } from '../utils/venue';

const missingApi = (error: unknown) => {
  const status = axios.isAxiosError(error) ? error.response?.status : 0;
  return status === 404 || status === 405 || status === 401 || status === 403 || !status;
};

const keyOf = (name: string) => name.trim().toLocaleLowerCase('ru-RU');

const fallbackId = (name: string) => {
  let hash = 0;
  for (const char of keyOf(name)) {
    hash = (hash * 31 + char.charCodeAt(0)) | 0;
  }
  return hash === 0 ? -1 : -Math.abs(hash);
};

const buildFallback = (concerts: Concert[], schemes: HallScheme[]): VenueDetail[] => {
  const map = new Map<string, VenueDetail>();

  const ensure = (name: string) => {
    const key = keyOf(name);
    const existing = map.get(key);
    if (existing) return existing;
    const created: VenueDetail = {
      id: fallbackId(name),
      name: name.trim(),
      city: null,
      address: null,
      lat: null,
      lon: null,
      description: null,
      eventsCount: 0,
      schemesCount: 0,
      events: [],
      schemes: []
    };
    map.set(key, created);
    return created;
  };

  concerts.forEach((concert) => {
    if (!concert.venue?.trim()) return;
    const venue = ensure(concert.venue);
    if (!venue.address && concert.city) venue.address = concert.city;
    if (venue.lat == null && concert.venueLat != null) venue.lat = concert.venueLat;
    if (venue.lon == null && concert.venueLon != null) venue.lon = concert.venueLon;
    venue.events.push({
      id: concert.id,
      title: concert.title,
      concertDate: concert.concertDate,
      published: concert.published !== false
    });
  });

  schemes.forEach((scheme) => {
    if (!scheme.venue?.trim()) return;
    const venue = ensure(scheme.venue);
    if (!venue.city && scheme.city) venue.city = scheme.city;
    venue.schemes.push({
      id: scheme.id,
      name: scheme.name,
      status: scheme.status,
      seatsCount: scheme.seatsCount
    });
  });

  return [...map.values()]
    .map((venue) => ({
      ...venue,
      eventsCount: venue.events.length,
      schemesCount: venue.schemes.length
    }))
    .sort((a, b) => a.name.localeCompare(b.name, 'ru'));
};

const loadFallback = async () => {
  const [concerts, schemes] = await Promise.all([
    fetchAllConcerts().catch(() => [] as Concert[]),
    fetchHallSchemes({ status: 'ALL' }).catch(() => [] as HallScheme[])
  ]);
  return buildFallback(concerts, schemes);
};

export const loadVenueCatalog = async (): Promise<{ venues: Venue[]; live: boolean }> => {
  try {
    const venues = await fetchVenues();
    return { venues, live: true };
  } catch (error) {
    if (!missingApi(error)) throw error;
    const venues = await loadFallback();
    return {
      venues: venues.map(({ events, schemes, ...venue }) => venue),
      live: false
    };
  }
};

export const loadVenueDetail = async (id: number): Promise<{ venue: VenueDetail; live: boolean }> => {
  if (id > 0) {
    try {
      return { venue: await fetchVenue(id), live: true };
    } catch (error) {
      if (!missingApi(error)) throw error;
    }
  }
  const venues = await loadFallback();
  const venue = venues.find((item) => item.id === id);
  if (!venue) {
    throw new Error('Площадка не найдена');
  }
  return { venue, live: false };
};

export const applyVenueToPlace = (venue: Venue) => ({
  venueId: venue.id > 0 ? venue.id : null,
  venue: venue.name,
  city: venueAddress(venue) || venue.city || '',
  venueLat: venue.lat ?? null,
  venueLon: venue.lon ?? null
});
