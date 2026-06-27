import { Component, OnInit, signal, inject } from '@angular/core';
import { DealService } from './services/deal.service';
import { DealFilters, DEFAULT_FILTERS } from './models/deal-filters';
import { PagedDeals } from './models/paged-deals';
import { Facets } from './models/facets';
import { FilterBar } from './components/filter-bar/filter-bar';
import { DealList } from './components/deal-list/deal-list';
import { Footer } from './components/footer/footer';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [FilterBar, DealList, Footer],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App implements OnInit {
  private readonly dealService = inject(DealService);

  readonly facets = signal<Facets | null>(null);
  readonly pagedDeals = signal<PagedDeals | null>(null);
  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly filters = signal<DealFilters>({ ...DEFAULT_FILTERS });

  ngOnInit(): void {
    this.loadFacets();
    this.fetchDeals(this.filters());
  }

  private loadFacets(): void {
    this.dealService.getFacets().subscribe({
      next: (f) => this.facets.set(f),
      error: () => {},
    });
  }

  private fetchDeals(f: DealFilters): void {
    this.loading.set(true);
    this.error.set(null);
    this.dealService.getDeals(f).subscribe({
      next: (data) => {
        this.pagedDeals.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.error.set('Could not load deals. Please try again.');
        this.loading.set(false);
      },
    });
  }

  onFiltersChange(f: DealFilters): void {
    this.filters.set(f);
    this.fetchDeals(f);
  }

  onPageChange(page: number): void {
    const updated: DealFilters = { ...this.filters(), page };
    this.filters.set(updated);
    this.fetchDeals(updated);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  onRetry(): void {
    this.fetchDeals(this.filters());
  }
}
