import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { DealFilters } from '../models/deal-filters';
import { Facets } from '../models/facets';
import { PagedDeals } from '../models/paged-deals';

@Injectable({ providedIn: 'root' })
export class DealService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiBaseUrl;

  getDeals(filters: DealFilters): Observable<PagedDeals> {
    let params = new HttpParams();

    if (filters.dateFrom) {
      params = params.set('dateFrom', filters.dateFrom);
    }
    if (filters.dateTo) {
      params = params.set('dateTo', filters.dateTo);
    }
    if (filters.priceMin != null) {
      params = params.set('priceMin', String(filters.priceMin));
    }
    if (filters.priceMax != null) {
      params = params.set('priceMax', String(filters.priceMax));
    }
    if (filters.destinationIds.length > 0) {
      params = params.set('destinationId', filters.destinationIds.join(','));
    }
    if (filters.category) {
      params = params.set('category', filters.category);
    }
    if (filters.stayPattern) {
      params = params.set('stayPattern', filters.stayPattern);
    }
    if (filters.sort) {
      params = params.set('sort', filters.sort);
    }
    params = params.set('page', String(filters.page));
    params = params.set('size', String(filters.size));

    return this.http.get<PagedDeals>(`${this.base}/api/deals`, { params });
  }

  getFacets(): Observable<Facets> {
    return this.http.get<Facets>(`${this.base}/api/facets`);
  }
}
