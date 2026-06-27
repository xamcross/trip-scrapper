import { Pipe, PipeTransform } from '@angular/core';

/**
 * Transforms an integer EUR-cents value into a formatted euro string.
 * Example: 18900 → "€189.00"
 */
@Pipe({ name: 'centsToEuros', standalone: true })
export class CentsToEurosPipe implements PipeTransform {
  transform(cents: number): string {
    if (cents == null || isNaN(cents)) {
      return '€—';
    }
    const euros = cents / 100;
    return new Intl.NumberFormat('en-IE', {
      style: 'currency',
      currency: 'EUR',
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }).format(euros);
  }
}
