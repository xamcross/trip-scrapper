/** A single destination entry inside the facets response. */
export interface DestinationFacet {
  id: string;
  name: string;
  country: string;
  slug: string;
}

/** Price-range bounds — integer EUR cents. */
export interface PriceRange {
  minCents: number;
  maxCents: number;
}

/** Date-range bounds — ISO-8601 YYYY-MM-DD. */
export interface DateRange {
  from: string;
  to: string;
}

/** Response envelope from GET /api/facets. */
export interface Facets {
  destinations: DestinationFacet[];
  categories: string[];
  stayPatterns: string[];
  priceRange: PriceRange;
  dateRange: DateRange;
  /** RFC-3339 timestamp of the last successful scrape. */
  lastSuccessfulScrapeAt: string;
  currency: string;
}
