import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient, withFetch } from '@angular/common/http';
import { describe, it, expect, beforeEach, afterEach } from 'vitest';

import { DealService } from './deal.service';
import { DEFAULT_FILTERS, DealFilters } from '../models/deal-filters';
import { PagedDeals } from '../models/paged-deals';
import { Facets } from '../models/facets';

describe('DealService', () => {
  let service: DealService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [DealService, provideHttpClient(withFetch()), provideHttpClientTesting()],
    });
    service = TestBed.inject(DealService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpMock.verify());

  it('calls GET /api/facets and returns parsed Facets', () => {
    const mockFacets: Facets = {
      destinations: [{ id: 'paris', name: 'Paris', country: 'France', slug: 'paris' }],
      categories: ['GETAWAY'],
      stayPatterns: ['WEEKEND'],
      priceRange: { minCents: 5000, maxCents: 90000 },
      dateRange: { from: '2026-07-03', to: '2026-08-30' },
      lastSuccessfulScrapeAt: '2026-06-27T03:21:00Z',
      currency: 'EUR',
    };
    let result: Facets | undefined;
    service.getFacets().subscribe((f) => (result = f));
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/facets'));
    expect(req.request.method).toBe('GET');
    req.flush(mockFacets);
    expect(result).toEqual(mockFacets);
  });

  it('calls GET /api/deals with default params', () => {
    service.getDeals(DEFAULT_FILTERS).subscribe();
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/deals'));
    expect(req.request.method).toBe('GET');
    const params = req.request.params;
    expect(params.get('page')).toBe('0');
    expect(params.get('size')).toBe('24');
    expect(params.get('sort')).toBe('discount_desc');
    expect(params.get('category')).toBe('GETAWAY');
    expect(params.get('stayPattern')).toBe('WEEKEND');
    expect(params.has('dateFrom')).toBe(false);
    expect(params.has('priceMin')).toBe(false);
    req.flush({ content: [], page: 0, size: 24, totalElements: 0, totalPages: 0, sort: 'discount_desc' });
  });

  it('sends all filter params when provided', () => {
    const filters: DealFilters = {
      dateFrom: '2026-07-03', dateTo: '2026-07-10', priceMin: 5000, priceMax: 30000,
      destinationIds: ['paris', 'rome'], category: 'GETAWAY', stayPattern: 'WEEKEND',
      sort: 'price_asc', page: 1, size: 12,
    };
    service.getDeals(filters).subscribe();
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/deals'));
    const params = req.request.params;
    expect(params.get('dateFrom')).toBe('2026-07-03');
    expect(params.get('priceMin')).toBe('5000');
    expect(params.get('destinationId')).toBe('paris,rome');
    expect(params.get('sort')).toBe('price_asc');
    expect(params.get('page')).toBe('1');
    expect(params.get('size')).toBe('12');
    req.flush({ content: [], page: 1, size: 12, totalElements: 0, totalPages: 0, sort: 'price_asc' });
  });

  it('parses priceCents as integers', () => {
    let result: PagedDeals | undefined;
    service.getDeals(DEFAULT_FILTERS).subscribe((r) => (result = r));
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/deals'));
    req.flush({
      content: [{ id: 'd1', destinationId: 'paris', destinationName: 'Paris', country: 'France',
        propertyName: 'Hotel', checkIn: '2026-07-03', checkOut: '2026-07-05', nights: 2,
        priceCents: 18900, originalPriceCents: 23000, discountPct: 18, currency: 'EUR',
        category: 'GETAWAY', stayPattern: 'WEEKEND', channel: 'WEB',
        bookingUrl: 'https://www.booking.com/x.html', lastSeenAt: '2026-06-27T03:14:00Z' }],
      page: 0, size: 24, totalElements: 1, totalPages: 1, sort: 'discount_desc',
    });
    expect(result!.content[0].priceCents).toBe(18900);
    expect(typeof result!.content[0].priceCents).toBe('number');
  });

  it('sends a single destinationId without trailing comma', () => {
    service.getDeals({ ...DEFAULT_FILTERS, destinationIds: ['rome'] }).subscribe();
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/deals'));
    expect(req.request.params.get('destinationId')).toBe('rome');
    req.flush({ content: [], page: 0, size: 24, totalElements: 0, totalPages: 0, sort: 'discount_desc' });
  });

  it('omits destinationId when empty', () => {
    service.getDeals({ ...DEFAULT_FILTERS, destinationIds: [] }).subscribe();
    const req = httpMock.expectOne((r) => r.url.endsWith('/api/deals'));
    expect(req.request.params.has('destinationId')).toBe(false);
    req.flush({ content: [], page: 0, size: 24, totalElements: 0, totalPages: 0, sort: 'discount_desc' });
  });
});
