/** Active filter state used by the filter bar and deal service. */
export interface DealFilters {
  dateFrom?: string;
  dateTo?: string;
  /** Integer EUR cents */
  priceMin?: number;
  /** Integer EUR cents */
  priceMax?: number;
  /** Selected destination IDs (sent as CSV to the API) */
  destinationIds: string[];
  category: string;
  stayPattern: string;
  sort: 'price_asc' | 'price_desc' | 'discount_desc' | 'checkin_asc';
  page: number;
  size: number;
}

export const DEFAULT_FILTERS: DealFilters = {
  destinationIds: [],
  category: 'GETAWAY',
  stayPattern: 'WEEKEND',
  sort: 'discount_desc',
  page: 0,
  size: 24,
};
