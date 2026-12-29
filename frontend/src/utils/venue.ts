import type { Venue } from '../types';

export const venueAddress = (venue: Pick<Venue, 'city' | 'address'>) =>
  [venue.city, venue.address].filter((value) => !!value && value.trim()).join(', ');

export const venuePlace = (venue: Pick<Venue, 'name' | 'city' | 'address'>) =>
  [venue.name, venueAddress(venue)].filter(Boolean).join(' · ');
