/** A single discounted deal returned by GET /api/deals. */
export interface Deal {
  id: string;
  destinationId: string;
  destinationName: string;
  country: string;
  propertyName: string;
  /** ISO-8601 date: YYYY-MM-DD */
  checkIn: string;
  /** ISO-8601 date: YYYY-MM-DD */
  checkOut: string;
  nights: number;
  /** Current price — integer EUR cents */
  priceCents: number;
  /** Original (pre-discount) price — integer EUR cents */
  originalPriceCents: number;
  /** Integer percentage, e.g. 18 means 18 % off */
  discountPct: number;
  currency: 'EUR';
  category: string;
  stayPattern: string;
  channel: string;
  bookingUrl: string;
  /** RFC-3339 timestamp */
  lastSeenAt: string;
}
