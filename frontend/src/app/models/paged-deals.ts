import { Deal } from './deal';

/** Paginated response envelope from GET /api/deals. */
export interface PagedDeals {
  content: Deal[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  sort: string;
}
