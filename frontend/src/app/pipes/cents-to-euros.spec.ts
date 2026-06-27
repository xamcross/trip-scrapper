import { describe, it, expect } from 'vitest';
import { CentsToEurosPipe } from './cents-to-euros';

describe('CentsToEurosPipe', () => {
  const pipe = new CentsToEurosPipe();

  it('converts 18900 cents to a string containing "189"', () => {
    expect(pipe.transform(18900)).toContain('189');
  });

  it('includes the EUR currency symbol or code', () => {
    const result = pipe.transform(18900);
    expect(result.includes('€') || result.includes('EUR')).toBe(true);
  });

  it('formats zero cents', () => {
    const result = pipe.transform(0);
    expect(result).toContain('0');
  });

  it('formats 10000 cents as 100 euros', () => {
    expect(pipe.transform(10000)).toContain('100');
  });

  it('returns "€—" fallback for NaN', () => {
    expect(pipe.transform(NaN)).toBe('€—');
  });

  it('handles large value: 92000 cents contains "920"', () => {
    expect(pipe.transform(92000)).toContain('920');
  });

  it('handles 6500 cents (65 euros)', () => {
    expect(pipe.transform(6500)).toContain('65');
  });
});
