import { Component, input, output } from '@angular/core';
import { Deal } from '../../models/deal';
import { PagedDeals } from '../../models/paged-deals';
import { Facets } from '../../models/facets';
import { DealCard } from '../deal-card/deal-card';

@Component({
  selector: 'app-deal-list',
  standalone: true,
  imports: [DealCard],
  templateUrl: './deal-list.html',
  styleUrl: './deal-list.scss',
})
export class DealList {
  readonly pagedDeals = input<PagedDeals | null>(null);
  readonly facets = input<Facets | null>(null);
  readonly loading = input(false);
  readonly error = input<string | null>(null);

  readonly pageChange = output<number>();
  readonly retry = output<void>();

  get deals(): Deal[] {
    return this.pagedDeals()?.content ?? [];
  }

  get totalPages(): number {
    return this.pagedDeals()?.totalPages ?? 0;
  }

  get currentPage(): number {
    return this.pagedDeals()?.page ?? 0;
  }

  get totalElements(): number {
    return this.pagedDeals()?.totalElements ?? 0;
  }

  get lastUpdated(): string | null {
    return this.facets()?.lastSuccessfulScrapeAt ?? null;
  }

  formatLastUpdated(ts: string): string {
    return new Intl.DateTimeFormat('en-IE', {
      dateStyle: 'medium',
      timeStyle: 'short',
      timeZone: 'Europe/Brussels',
    }).format(new Date(ts));
  }

  goToPage(page: number): void {
    if (page >= 0 && page < this.totalPages) {
      this.pageChange.emit(page);
    }
  }

  onRetry(): void {
    this.retry.emit();
  }

  get pageNumbers(): number[] {
    const total = this.totalPages;
    const current = this.currentPage;
    const delta = 2;
    const pages: number[] = [];
    for (
      let i = Math.max(0, current - delta);
      i <= Math.min(total - 1, current + delta);
      i++
    ) {
      pages.push(i);
    }
    return pages;
  }
}
