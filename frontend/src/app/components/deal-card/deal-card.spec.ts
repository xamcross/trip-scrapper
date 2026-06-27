import { TestBed } from '@angular/core/testing';
import { Component } from '@angular/core';
import { describe, it, expect, beforeEach } from 'vitest';
import { DealCard } from './deal-card';
import { Deal } from '../../models/deal';

const MOCK_DEAL: Deal = {
  id: 'deal-1',
  destinationId: 'paris',
  destinationName: 'Paris',
  country: 'France',
  propertyName: 'Hôtel Example',
  checkIn: '2026-07-03',
  checkOut: '2026-07-05',
  nights: 2,
  priceCents: 18900,
  originalPriceCents: 23000,
  discountPct: 18,
  currency: 'EUR',
  category: 'GETAWAY',
  stayPattern: 'WEEKEND',
  channel: 'WEB',
  bookingUrl: 'https://www.booking.com/hotel/fr/example.html',
  lastSeenAt: '2026-06-27T03:14:00Z',
};

/** Minimal host component that passes the required signal input */
@Component({
  template: `<app-deal-card [deal]="deal" />`,
  standalone: true,
  imports: [DealCard],
})
class TestHost {
  deal = MOCK_DEAL;
}

describe('DealCard', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestHost],
    }).compileComponents();
  });

  it('renders the property name', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.deal-card__property')?.textContent?.trim()).toBe(
      'Hôtel Example',
    );
  });

  it('formats the current price from cents to euros — 18900 → contains "189"', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const priceText = el.querySelector('.deal-card__price')?.textContent?.trim() ?? '';
    expect(priceText).toContain('189');
  });

  it('shows the original price with strikethrough element', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const original = el.querySelector('.deal-card__original-price');
    expect(original).toBeTruthy();
    expect(original?.querySelector('s')).toBeTruthy();
    // 23000 cents = 230 euros
    expect(original?.textContent).toContain('230');
  });

  it('renders the discount badge with correct percentage', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const badge = el.querySelector('.deal-card__badge');
    expect(badge).toBeTruthy();
    expect(badge?.textContent?.trim()).toBe('-18%');
  });

  it('renders booking link with href, target=_blank, rel=noopener noreferrer', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const link = el.querySelector<HTMLAnchorElement>('.deal-card__cta');
    expect(link).toBeTruthy();
    expect(link?.href).toContain('booking.com');
    expect(link?.getAttribute('target')).toBe('_blank');
    expect(link?.getAttribute('rel')).toBe('noopener noreferrer');
  });

  it('renders destination name and country', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const dest = el.querySelector('.deal-card__destination')?.textContent ?? '';
    expect(dest).toContain('Paris');
    expect(dest).toContain('France');
  });

  it('renders check-in and check-out dates', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const dates = el.querySelector('.deal-card__dates')?.textContent ?? '';
    expect(dates).toContain('2026-07-03');
    expect(dates).toContain('2026-07-05');
  });

  it('renders nights count', () => {
    const fixture = TestBed.createComponent(TestHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const nights = el.querySelector('.deal-card__nights')?.textContent ?? '';
    expect(nights).toContain('2');
  });

  it('does not show discount badge when discountPct is 0', async () => {
    const deal0: Deal = { ...MOCK_DEAL, discountPct: 0 };

    @Component({
      template: `<app-deal-card [deal]="deal" />`,
      standalone: true,
      imports: [DealCard],
    })
    class ZeroDiscountHost {
      deal = deal0;
    }

    await TestBed.configureTestingModule({
      imports: [ZeroDiscountHost],
    }).compileComponents();

    const fixture = TestBed.createComponent(ZeroDiscountHost);
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.deal-card__badge')).toBeNull();
  });
});
