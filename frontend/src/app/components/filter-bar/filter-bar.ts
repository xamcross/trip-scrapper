import {
  Component,
  input,
  output,
  signal,
  inject,
  OnInit,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, ActivatedRoute } from '@angular/router';
import { Facets } from '../../models/facets';
import { DealFilters, DEFAULT_FILTERS } from '../../models/deal-filters';

@Component({
  selector: 'app-filter-bar',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './filter-bar.html',
  styleUrl: './filter-bar.scss',
})
export class FilterBar implements OnInit {
  readonly facets = input<Facets | null>(null);

  readonly filtersChange = output<DealFilters>();

  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  // Internal mutable state — populated from URL params on init
  dateFrom = signal('');
  dateTo = signal('');
  priceMinEuros = signal('');
  priceMaxEuros = signal('');
  selectedDestIds = signal<string[]>([]);
  sort = signal<DealFilters['sort']>('discount_desc');

  readonly sortOptions: { value: DealFilters['sort']; label: string }[] = [
    { value: 'discount_desc', label: 'Best discount' },
    { value: 'price_asc', label: 'Price: low to high' },
    { value: 'price_desc', label: 'Price: high to low' },
    { value: 'checkin_asc', label: 'Check-in date' },
  ];

  ngOnInit(): void {
    const qp = this.route.snapshot.queryParamMap;
    if (qp.get('dateFrom')) this.dateFrom.set(qp.get('dateFrom')!);
    if (qp.get('dateTo')) this.dateTo.set(qp.get('dateTo')!);
    if (qp.get('priceMin')) {
      const cents = Number(qp.get('priceMin'));
      this.priceMinEuros.set(String(Math.round(cents / 100)));
    }
    if (qp.get('priceMax')) {
      const cents = Number(qp.get('priceMax'));
      this.priceMaxEuros.set(String(Math.round(cents / 100)));
    }
    if (qp.get('destinationId')) {
      this.selectedDestIds.set(qp.get('destinationId')!.split(',').filter(Boolean));
    }
    if (qp.get('sort')) {
      this.sort.set(qp.get('sort') as DealFilters['sort']);
    }
  }

  isDestSelected(id: string): boolean {
    return this.selectedDestIds().includes(id);
  }

  toggleDestination(id: string): void {
    const current = this.selectedDestIds();
    if (current.includes(id)) {
      this.selectedDestIds.set(current.filter((d) => d !== id));
    } else {
      this.selectedDestIds.set([...current, id]);
    }
  }

  applyFilters(): void {
    const priceMinCents = this.priceMinEuros()
      ? Math.round(Number(this.priceMinEuros()) * 100)
      : undefined;
    const priceMaxCents = this.priceMaxEuros()
      ? Math.round(Number(this.priceMaxEuros()) * 100)
      : undefined;

    const filters: DealFilters = {
      ...DEFAULT_FILTERS,
      dateFrom: this.dateFrom() || undefined,
      dateTo: this.dateTo() || undefined,
      priceMin: priceMinCents,
      priceMax: priceMaxCents,
      destinationIds: this.selectedDestIds(),
      sort: this.sort(),
      page: 0,
    };

    // Reflect state in URL query params (TS-408)
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        dateFrom: filters.dateFrom ?? null,
        dateTo: filters.dateTo ?? null,
        priceMin: filters.priceMin ?? null,
        priceMax: filters.priceMax ?? null,
        destinationId: filters.destinationIds.length
          ? filters.destinationIds.join(',')
          : null,
        sort: filters.sort !== 'discount_desc' ? filters.sort : null,
      },
      queryParamsHandling: 'merge',
    });

    this.filtersChange.emit(filters);
  }

  resetFilters(): void {
    this.dateFrom.set('');
    this.dateTo.set('');
    this.priceMinEuros.set('');
    this.priceMaxEuros.set('');
    this.selectedDestIds.set([]);
    this.sort.set('discount_desc');
    this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {},
    });
    this.filtersChange.emit({ ...DEFAULT_FILTERS });
  }
}
