interface SeatPlace {
  tableNumber: number;
  chairNumber: number;
  zoneName?: string | null;
  displayRowNumber?: number | null;
}

export const formatSeatPlace = (seat: SeatPlace) => {
  if (seat.tableNumber === 0) return `Танцпол, №${seat.chairNumber}`;
  const row = seat.displayRowNumber ?? seat.tableNumber;
  if (seat.zoneName) return `${seat.zoneName}, ряд ${row}, место ${seat.chairNumber}`;
  if (seat.displayRowNumber != null) return `Ряд ${row}, место ${seat.chairNumber}`;
  return `Стол ${seat.tableNumber}, место ${seat.chairNumber}`;
};
